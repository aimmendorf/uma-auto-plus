package com.steve1316.uma_android_automation

import com.steve1316.uma_android_automation.bot.CareerEndKey
import com.steve1316.uma_android_automation.bot.MAX_INCONCLUSIVE_SCENARIO_CHECKS
import com.steve1316.uma_android_automation.bot.RaceDayScenarioDecision
import com.steve1316.uma_android_automation.bot.ReEnteredScenarioDecision
import com.steve1316.uma_android_automation.bot.SCENARIO_HEADER_CLEAR_MAX_TRIES
import com.steve1316.uma_android_automation.bot.SCENARIO_HEADER_CLEAR_WAIT_SECONDS
import com.steve1316.uma_android_automation.bot.STEADY_SCENARIO_BUTTONS
import com.steve1316.uma_android_automation.bot.ScenarioCheckStep
import com.steve1316.uma_android_automation.bot.ScenarioScreenRead
import com.steve1316.uma_android_automation.bot.awaitScenarioHeaderClear
import com.steve1316.uma_android_automation.bot.careerEndAlreadyRecorded
import com.steve1316.uma_android_automation.bot.evaluateRaceDayCareerScenario
import com.steve1316.uma_android_automation.bot.evaluateReEnteredCareerScenario
import com.steve1316.uma_android_automation.bot.needsSecondMainScenarioLook
import com.steve1316.uma_android_automation.bot.needsSecondRaceDayScenarioLook
import com.steve1316.uma_android_automation.bot.pickedScenarioMatchesRun
import com.steve1316.uma_android_automation.bot.scenarioButtonConfidence
import com.steve1316.uma_android_automation.bot.scenarioCheckStep
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * A career the run did not start (a resume, a retry, a Start on a career in progress) is played by the campaign its settings name, so its
 * screen is checked first. Another scenario's button on two fresh captures stops it, and so does a Grand Concert career screen without
 * its Races button, the one button that shows on every turn. Any other miss or ambiguous read plays on.
 */
@DisplayName("Scenario check on a career the run did not start")
class ResumedCareerScenarioTest {
    private val gc = "Grand Concert"
    private val gm = "Grandmasters"
    private val tb = "Trackblazer"
    private val uc = "Unity Cup"
    private val ura = "URA Finale"

    @Nested
    @DisplayName("decision")
    inner class Decision {
        private fun clearRead(scenarios: Set<String>) =
            ScenarioScreenRead(
                scenarios,
                grandConcertMarkersMatched = false,
                headerClear = true,
                grandConcertHeaderMatched = gc in scenarios,
            )

        @Test
        fun `another scenario's button on both captures stops, for every configured scenario`() {
            for (configured in listOf(gc, gm, tb, uc, ura)) {
                for (seen in listOf(gc, gm, tb, uc).filter { it != configured }) {
                    val read = clearRead(setOf(seen))
                    assertEquals(
                        ReEnteredScenarioDecision.StopForeign(seen),
                        evaluateReEnteredCareerScenario(configured, read, read, { true }, inconclusiveBefore = 0),
                        "$configured career showing $seen",
                    )
                }
            }
        }

        @Test
        fun `the configured scenario's own button plays on`() {
            for (configured in listOf(gc, gm, tb, uc)) {
                assertEquals(
                    ReEnteredScenarioDecision.Play(confirmed = true),
                    evaluateReEnteredCareerScenario(configured, clearRead(setOf(configured)), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
                )
            }
        }

        @Test
        fun `a foreign button on one capture only plays on when the screen holds`() {
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, clearRead(setOf(gc)), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, clearRead(emptySet()), clearRead(setOf(gc)), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, clearRead(setOf(gc)), clearRead(setOf(tb)), { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `no scenario button proves no other known scenario`() {
            for (configured in listOf(tb, uc, ura)) {
                assertEquals(
                    ReEnteredScenarioDecision.Play(confirmed = false),
                    evaluateReEnteredCareerScenario(configured, clearRead(emptySet()), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
                )
            }
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, clearRead(emptySet()), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `conflicting simultaneous scenario markers fail closed instead of proving either scenario`() {
            val both = clearRead(setOf(gc, tb))
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, both, both, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, clearRead(setOf(tb)), both, { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `two foreign buttons at once are ambiguous and do not stop URA as foreign`() {
            val both = clearRead(setOf(gc, tb))
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, both, both, { true }, inconclusiveBefore = 0),
            )
        }
    }

    @Nested
    @DisplayName("unproven career")
    inner class Unproven {
        private fun clearRead(scenarios: Set<String>) =
            ScenarioScreenRead(
                scenarios,
                grandConcertMarkersMatched = false,
                headerClear = true,
                grandConcertHeaderMatched = gc in scenarios,
            )

        @Test
        fun `a Grand Concert career screen without any scenario button on both captures is unproven`() {
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, clearRead(emptySet()), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `its Races button on either capture proves it when the top header is clear`() {
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, clearRead(setOf(gc)), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, clearRead(emptySet()), clearRead(setOf(gc)), { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `scenarios without a button on every turn still play on with no button`() {
            for (configured in listOf(tb, uc, ura)) {
                assertEquals(
                    ReEnteredScenarioDecision.Play(confirmed = false),
                    evaluateReEnteredCareerScenario(configured, clearRead(emptySet()), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
                    configured,
                )
            }
        }

        @Test
        fun `another scenario's button on both captures stops as foreign and on one capture stays unproven for steady scenarios`() {
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, clearRead(setOf(tb)), clearRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, clearRead(emptySet()), clearRead(setOf(uc)), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(tb),
                evaluateReEnteredCareerScenario(gc, clearRead(setOf(tb)), clearRead(setOf(tb)), { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `only Grand Concert and Grandmasters count as showing a button on every turn`() {
            // Unity Cup's race button is a race-turn button, URA Finale has none, and no Trackblazer career-screen fixture proves its Shop button.
            assertEquals(setOf(gc, gm), STEADY_SCENARIO_BUTTONS.keys)
            assertTrue(STEADY_SCENARIO_BUTTONS.getValue(gm).contains("top header"))
            assertTrue(STEADY_SCENARIO_BUTTONS.getValue(gc).contains("top markers"))
            val queueUnproven =
                queueReportText(
                    org.json.JSONObject()
                        .put("kind", "STOPPED_BY_BOT")
                        .put("queueEnabled", true)
                        .put("totalRuns", 3)
                        .put("completedRuns", 1)
                        .put("reasonKey", "CAREER_SCENARIO_UNPROVEN"),
                )
            val singleUnproven =
                queueReportText(
                    org.json.JSONObject()
                        .put("kind", "SINGLE_RUN_ENDED")
                        .put("totalRuns", 1)
                        .put("reasonKey", "CAREER_SCENARIO_UNPROVEN"),
                )
            assertFalse(queueUnproven.reason.contains("always shows"))
            assertFalse(singleUnproven.reason.contains("always shows"))
            assertTrue(queueUnproven.reason.contains("markers its scenario expects"))
            assertTrue(singleUnproven.reason.contains("markers its scenario expects"))
            val raceDayLog =
                source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
                    .let { it.substring(it.indexOf("private fun checkRaceDayCareerScenario()"), it.indexOf("private fun stopOnForeignCareerScenario(")) }
            assertFalse(raceDayLog.contains("shows the \${game.scenario} button"))
            assertTrue(raceDayLog.contains("matched \${game.scenario}"))
        }
    }

    @Nested
    @DisplayName("inconclusive recheck")
    inner class Inconclusive {
        /** The steps a run of passes takes, counting as the campaign does: a retry adds one, every other step resets to zero. */
        private fun run(passes: List<Pair<Boolean, Boolean>>): List<ScenarioCheckStep> {
            var count = 0
            return passes.map { (unproven, held) ->
                scenarioCheckStep(unproven, held, count).also { count = if (it == ScenarioCheckStep.RETRY) count + 1 else 0 }
            }
        }

        private val lost = true to false
        private val held = true to true
        private val proven = false to false

        @Test
        fun `an unproven pass whose career screen holds stops at once`() {
            assertEquals(ScenarioCheckStep.STOP, scenarioCheckStep(unproven = true, screenHeld = true, inconclusiveBefore = 0))
        }

        @Test
        fun `a lost career screen retries, and the third in a row fails closed`() {
            assertEquals(3, MAX_INCONCLUSIVE_SCENARIO_CHECKS)
            assertEquals(listOf(ScenarioCheckStep.RETRY, ScenarioCheckStep.RETRY, ScenarioCheckStep.STOP), run(listOf(lost, lost, lost)))
        }

        @Test
        fun `a held screen after one or two lost ones stops`() {
            assertEquals(listOf(ScenarioCheckStep.RETRY, ScenarioCheckStep.STOP), run(listOf(lost, held)))
            assertEquals(listOf(ScenarioCheckStep.RETRY, ScenarioCheckStep.RETRY, ScenarioCheckStep.STOP), run(listOf(lost, lost, held)))
        }

        @Test
        fun `a proven pass after one or two lost ones plays and resets the count`() {
            assertEquals(listOf(ScenarioCheckStep.RETRY, ScenarioCheckStep.PLAY), run(listOf(lost, proven)))
            assertEquals(
                listOf(ScenarioCheckStep.RETRY, ScenarioCheckStep.RETRY, ScenarioCheckStep.PLAY, ScenarioCheckStep.RETRY, ScenarioCheckStep.RETRY, ScenarioCheckStep.STOP),
                run(listOf(lost, lost, proven, lost, lost, lost)),
            )
        }

        @Test
        fun `a proven pass never stops, whatever came before`() {
            for (before in 0..5) assertEquals(ScenarioCheckStep.PLAY, scenarioCheckStep(unproven = false, screenHeld = false, inconclusiveBefore = before))
        }
    }

    @Nested
    @DisplayName("match bar")
    inner class MatchBar {
        // What the Grand Concert Races template scores on the stock Races button of every other scenario's career screen.
        private val gcTemplateOnStockRaces = 0.704

        @Test
        fun `a lowered template confidence never lets the stock Races button read as Grand Concert`() {
            for (player in listOf(0.5, 0.6, 0.7, 0.704, 0.75)) {
                assertTrue(gcTemplateOnStockRaces < scenarioButtonConfidence(player), "slider at $player")
            }
        }

        @Test
        fun `the bar stays fixed at 0_8 regardless of lower or stricter player settings`() {
            assertEquals(0.8, scenarioButtonConfidence(0.5))
            assertEquals(0.8, scenarioButtonConfidence(0.8))
            assertEquals(0.8, scenarioButtonConfidence(0.9))
            assertEquals(0.8, scenarioButtonConfidence(0.95))
        }

        @Test
        fun `every scenario button is checked against that bar`() {
            val main = "android/app/src/main/java/com/steve1316/uma_android_automation"
            val body = source("$main/bot/Campaign.kt").let { it.substring(it.indexOf("private fun readScenarioScreen("), it.indexOf("private fun checkReEnteredCareerScenario()")) }
            assertTrue(body.contains("val confidence = scenarioButtonConfidence(game.imageUtils.confidence)"))
            assertTrue(body.contains("it.check(game.imageUtils, sourceBitmap = bitmap, confidence = confidence)"))
            assertTrue(body.contains("button.check(game.imageUtils, sourceBitmap = bitmap, confidence = confidence)"))
        }
    }

    /**
     * Only a launch that picked the run's scenario at Scenario Select skips the check. A launch begun past Scenario Select (the bot started
     * on Trainee Select or a later setup screen) never read the game's preselected scenario, and a resume's in-career Skip pill latches the
     * launch with no pick at all; both used to skip both checks.
     */
    @Nested
    @DisplayName("picked scenario")
    inner class PickedScenario {
        private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"
        private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }
        private val campaign by lazy { source("$main/bot/Campaign.kt") }
        private val game by lazy { source("$main/bot/Game.kt") }
        private val startModule by lazy { source("$main/StartModule.kt") }

        @Test
        fun `a launch that advanced Scenario Select and then latched proves its scenario`() {
            assertTrue(launchPickedScenario(careerLaunchInitiated = true, scenarioSelectAdvanced = true))
        }

        @Test
        fun `a latched launch with no Scenario Select advance does not, whether begun past it or a resume's Skip pill`() {
            assertFalse(launchPickedScenario(careerLaunchInitiated = true, scenarioSelectAdvanced = false))
        }

        @Test
        fun `a Scenario Select pass with no launch after it does not`() {
            assertFalse(launchPickedScenario(careerLaunchInitiated = false, scenarioSelectAdvanced = true))
            assertFalse(launchPickedScenario(careerLaunchInitiated = false, scenarioSelectAdvanced = false))
        }

        @Test
        fun `only the Scenario Select advance on the run's scenario marks the pick`() {
            assertEquals(2, Regex("scenarioSelectAdvanced = ").findAll(navigator).count(), "the reset and the advance only")
            assertEquals(2, Regex("scenarioSelectPickedName = ").findAll(navigator).count(), "the reset and the advance only")
            val handler = navigator.substring(navigator.indexOf("private fun handleScenarioSelect(): TransitionResult {"), navigator.indexOf("private fun awaitScenarioSelectLeft()"))
            val advance = handler.indexOf("if (step == ScenarioCarouselStep.ADVANCE) {")
            val mark = handler.indexOf("scenarioSelectAdvanced = true")
            val markName = handler.indexOf("scenarioSelectPickedName = GrandConcertScenario.normalizeScenarioKey(target)")
            assertTrue(advance > 0 && mark > advance, "inside the branch reached only with the target logo matched")
            assertTrue(markName > mark && markName < handler.indexOf("if (ButtonNext.click(iu)) {"), "recorded with the advance before either Next tap")
            assertTrue(handler.indexOf("val onTarget = header && targetLogo.check(iu, sourceBitmap = bitmap)") in 0 until advance)
        }

        @Test
        fun `pickedScenarioMatchesRun accepts matching canonical names and rejects blank or mismatched scenarios`() {
            assertTrue(pickedScenarioMatchesRun(gc, gc))
            assertTrue(pickedScenarioMatchesRun("Grand Live", gc))
            assertTrue(pickedScenarioMatchesRun(tb, tb))
            assertFalse(pickedScenarioMatchesRun(gc, ura))
            assertFalse(pickedScenarioMatchesRun(uc, ura))
            assertFalse(pickedScenarioMatchesRun("", gc))
            assertFalse(pickedScenarioMatchesRun("   ", gc))
        }

        @Test
        fun `launchPickedScenarioName exports canonical scenario only when Scenario Select advanced and launch latched`() {
            assertEquals(gc, launchPickedScenarioName(careerLaunchInitiated = true, scenarioSelectAdvanced = true, pickedScenario = "Grand Live"))
            assertEquals(uc, launchPickedScenarioName(careerLaunchInitiated = true, scenarioSelectAdvanced = true, pickedScenario = uc))
            assertEquals("", launchPickedScenarioName(careerLaunchInitiated = true, scenarioSelectAdvanced = false, pickedScenario = uc))
            assertEquals("", launchPickedScenarioName(careerLaunchInitiated = false, scenarioSelectAdvanced = true, pickedScenario = uc))
            assertEquals("", launchPickedScenarioName(careerLaunchInitiated = true, scenarioSelectAdvanced = true, pickedScenario = ""))
        }

        @Test
        fun `every navigation starts unpicked, a start over from the title screen included`() {
            val reset = navigator.indexOf("        careerLaunchInitiated = false\n        newCareerLaunched = false\n        scenarioSelectAdvanced = false\n        scenarioSelectPickedName = \"\"\n        careerLaunchScreenSeen = false\n")
            assertTrue(reset > 0, "reset with the latch")
            val restartBranch = navigator.indexOf("if (restartingLaunch) {\n            restartingLaunch = false\n        } else {")
            assertTrue(restartBranch in 0 until reset, "after the branch a start over skips")
            assertTrue(navigator.indexOf("pendingBetweenRunDialog = null", restartBranch) < reset, "among the resets every pass runs")
        }

        @Test
        fun `the navigation exports the pick and the run's scenario checks read it`() {
            assertTrue(
                navigator.contains("is TransitionResult.Success -> {\n                    return buildTransitionSuccessResult(currentState.name)") &&
                    navigator.contains(
                        "careerLaunched = exportsCareerLaunched(careerLaunchInitiated, careerLaunchScreenSeen),\n" +
                            "            scenarioPicked = launchPickedScenario(careerLaunchInitiated, scenarioSelectAdvanced),\n" +
                            "            pickedScenario = launchPickedScenarioName(careerLaunchInitiated, scenarioSelectAdvanced, scenarioSelectPickedName),\n",
                    ),
            )
            assertEquals(1, Regex("scenarioPicked = ").findAll(navigator).count(), "no other result claims a pick")
            assertEquals(1, Regex("pickedScenario = ").findAll(navigator).count(), "no other result exports a picked scenario name")
            assertTrue(game.contains("if (navResult.scenarioPicked && pickedScenarioMatchesRun(navResult.pickedScenario, scenario)) careerScenarioPicked = true"), "the run's own launch verifies the picked scenario matches")
            assertTrue(startModule.contains("nextRunScenarioPicked = navResult.scenarioPicked"), "the cold-start launch")
            assertTrue(startModule.contains("nextRunPickedScenario = navResult.pickedScenario"), "the cold-start picked scenario name")
            assertTrue(startModule.contains("nextRunScenarioPicked = navResult.success && navResult.scenarioPicked"), "the launch between runs")
            assertTrue(startModule.contains("nextRunPickedScenario = if (navResult.success) navResult.pickedScenario else \"\""), "the between-run picked scenario name")
            assertTrue(
                startModule.contains("val scenarioPicked = nextRunScenarioPicked.also { nextRunScenarioPicked = false } && pickedScenarioMatchesRun(pickedScenario, runScenario)"),
                "one run consumes it only when it matches the run's scenario",
            )
            assertFalse(campaign.contains("|| game.careerLaunched)") || campaign.contains("!game.careerLaunched &&"), "no scenario check reads the launch alone")
            assertEquals(3, Regex("game\\.careerScenarioPicked").findAll(campaign).count(), "the main-screen, race-day, and foreign race-prep checks")
        }
    }

    @Nested
    @DisplayName("wiring")
    inner class Wiring {
        private val main = "android/app/src/main/java/com/steve1316/uma_android_automation"
        private val campaign by lazy { source("$main/bot/Campaign.kt") }
        private val game by lazy { source("$main/bot/Game.kt") }
        private val startModule by lazy { source("$main/StartModule.kt") }
        private val navigator by lazy { source("$main/CareerLaunchNavigator.kt") }

        @Test
        fun `the check runs once, at the first career screen, before any scenario hook and only for a career whose scenario no navigation picked`() {
            val body = campaign.substring(campaign.indexOf("open fun handleMainScreen(): Boolean {"))
            val check = body.indexOf("if (!game.careerScenarioPicked && !checkReEnteredCareerScenario()) {")
            assertTrue(check > body.indexOf("if (!checkMainScreen()) {"), "on the career screen")
            assertTrue(check < body.indexOf("onBeforeMainScreenUpdate()"), "before the scenario's own hook can act")
            assertTrue(body.substring(0, check).contains("if (!bCareerScenarioChecked) {\n            bCareerScenarioChecked = true"), "once per run")
        }

        @Test
        fun `an inconclusive check plays no turn and runs again on the next main-screen pass`() {
            val body = campaign.substring(campaign.indexOf("open fun handleMainScreen(): Boolean {"))
            val check = body.indexOf("if (!game.careerScenarioPicked && !checkReEnteredCareerScenario()) {")
            assertTrue(
                body.substring(check).startsWith(
                    "if (!game.careerScenarioPicked && !checkReEnteredCareerScenario()) {\n                bCareerScenarioChecked = false\n                return false\n            }",
                ),
                "the flag is cleared and the pass returns before anything else",
            )
            assertTrue(body.indexOf("return false", check) < body.indexOf("onBeforeMainScreenUpdate()"), "before any turn work")
        }

        @Test
        fun `the inconclusive count rises only on a retry and resets on every other outcome`() {
            val body = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun stopOnSlotScenarioMismatch("))
            val eval = body.indexOf("val decision =\n            evaluateReEnteredCareerScenario(")
            val apply = body.indexOf("reEnteredScenarioGate.applyDecision(")
            assertTrue(eval in 0 until apply, "decided once per pass before applying to reEnteredScenarioGate")
            val gateBody = campaign.substring(campaign.indexOf("internal class ReEnteredScenarioTickGate {"), campaign.indexOf("internal fun needsSecondMainScenarioLook("))
            val retry = gateBody.indexOf("if (decision == ReEnteredScenarioDecision.Retry || decision == ReEnteredScenarioDecision.RetryHeaderCovered) {\n            inconclusiveChecks++")
            val retryReturn = gateBody.indexOf("return false", retry)
            val reset = gateBody.indexOf("inconclusiveChecks = 0")
            assertTrue(retry >= 0 && retryReturn in retry until reset, "a retry leaves before the reset")
            assertEquals(1, Regex("inconclusiveChecks\\+\\+").findAll(campaign).count(), "counted in one place")
            assertTrue(body.contains("StartModule.queueStopKey = \"CAREER_SCENARIO_HEADER_COVERED\""), "covered top band stops with its own key")
            assertTrue("CAREER_SCENARIO_HEADER_COVERED" in REPORT_REASON_KEYS, "the covered-header stop has its own words for the player")
        }

        @Test
        fun `a proven mismatch stops the queue with its own key, before any tap`() {
            val body = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun stopOnSlotScenarioMismatch("))
            assertTrue(body.contains("StartModule.queueStopKey = \"CAREER_SCENARIO_MISMATCH\""))
            assertTrue(body.contains("StartModule.queueStopRequested = true"))
            assertTrue(body.contains("throw InterruptedException(reason)"))
            assertFalse(Regex("\\.tap|click\\(", RegexOption.IGNORE_CASE).containsMatchIn(body), "no tap or click")
            assertTrue("CAREER_SCENARIO_MISMATCH" in REPORT_REASON_KEYS, "the stop has its own words for the player")
        }

        @Test
        fun `an unproven career stops with its own key on a second look at a career screen that still shows, before any tap`() {
            val body = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun stopOnSlotScenarioMismatch("))
            assertTrue(
                body.contains("val first = readScenarioScreen(captureClearScenarioBitmap())"),
                "waits for a clear top band before look 1",
            )
            assertTrue(
                body.contains("if (!needsSecondMainScenarioLook(game.scenario, first))"),
                "decides second look via needsSecondMainScenarioLook",
            )
            val unproven = body.indexOf("ReEnteredScenarioDecision.StopUnproven -> {")
            assertTrue(body.indexOf("evaluateReEnteredCareerScenario(") > body.indexOf("scenariosOnScreen()\n            }"), "after both looks")
            assertTrue(unproven < body.indexOf("is ReEnteredScenarioDecision.StopForeign ->"), "before the foreign and play-on paths")
            val stop = body.substring(unproven, body.indexOf("is ReEnteredScenarioDecision.StopForeign ->"))
            assertTrue(stop.contains("StartModule.queueStopKey = \"CAREER_SCENARIO_UNPROVEN\""))
            assertTrue(stop.contains("StartModule.queueStopRequested = true"))
            assertTrue(stop.contains("throw InterruptedException(reason)"))
            assertFalse(Regex("\\.tap|click\\(", RegexOption.IGNORE_CASE).containsMatchIn(body), "no tap or click")
            assertTrue("CAREER_SCENARIO_UNPROVEN" in REPORT_REASON_KEYS, "the stop has its own words for the player")
        }

        @Test
        fun `a career re-entered on a race day is checked before it races`() {
            val process = campaign.substring(campaign.indexOf("override fun process(): TaskResult? {"))
            val branch = process.indexOf("} else if (checkMandatoryRacePrepScreen()) {\n                checkRaceDayCareerScenario()")
            assertTrue(branch > 0, "first thing on the race-prep branch")
            assertTrue(branch < process.indexOf("handleRaceEvents()"), "before the race")
        }

        @Test
        fun `the race-day check acts only on a proof and stays active until the scenario is positively confirmed`() {
            val body = campaign.substring(campaign.indexOf("private fun checkRaceDayCareerScenario() {"), campaign.indexOf("private fun stopOnForeignCareerScenario("))
            assertTrue(body.contains("if (bCareerScenarioConfirmed || game.careerScenarioPicked) return"), "active until own button confirmed or picked")
            assertTrue(body.contains("val first = readScenarioScreen(captureClearScenarioBitmap())"), "waits for clear top band before look 1")
            assertTrue(body.contains("if (!needsSecondRaceDayScenarioLook(game.scenario, first))"), "decides second look via needsSecondRaceDayScenarioLook")
            val own = body.indexOf("RaceDayScenarioDecision.Confirm -> {\n                bCareerScenarioChecked = true\n                bCareerScenarioConfirmed = true")
            assertTrue(own > 0, "its own proof confirms and ends the check")
            assertTrue(body.indexOf("is RaceDayScenarioDecision.StopForeign -> stopOnForeignCareerScenario(decision.foreign)") > own, "another scenario stops")
            assertEquals(1, Regex("bCareerScenarioChecked = true").findAll(body).count(), "nothing else marks it checked")
            assertEquals(1, Regex("bCareerScenarioConfirmed = true").findAll(body).count(), "nothing else marks it confirmed")
            assertFalse(body.contains("reEnteredScenarioGate") || body.contains("inconclusiveChecks"), "a miss here is not an inconclusive main-screen pass")
            assertFalse(body.contains("checkMainScreen()"), "a race day never shows the main screen")
            assertFalse(body.contains("CAREER_SCENARIO_UNPROVEN"), "an unproven career is judged on the main screen only")
            assertFalse(Regex("\\.tap|click\\(", RegexOption.IGNORE_CASE).containsMatchIn(body), "no tap or click")
            val mainCheck = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun checkRaceDayCareerScenario() {"))
            assertTrue(mainCheck.contains("if (decision.confirmed) bCareerScenarioConfirmed = true"), "main screen confirms only when proven")
            val racePrep = campaign.substring(campaign.indexOf("open fun checkMandatoryRacePrepScreen(): Boolean {"), campaign.indexOf("open fun checkRacingScreen(): Boolean {"))
            assertTrue(racePrep.contains("ButtonUnityCupRaceFinal.check(") && racePrep.contains("checkRaceDayCareerScenario()"), "non-Unity-Cup unconfirmed runs catch Unity Cup showdown and finals buttons")
            assertTrue(racePrep.indexOf("checkRaceDayCareerScenario()") < racePrep.indexOf("IconGoalRibbon.check("), "ahead of IconGoalRibbon so active-goal career screens do not shadow it")
        }

        @Test
        fun `both checks stop a foreign career the same way`() {
            val stop = campaign.substring(campaign.indexOf("private fun stopOnForeignCareerScenario(foreign: String): Nothing {"), campaign.indexOf("private fun stopOnSlotScenarioMismatch("))
            assertTrue(stop.contains("StartModule.queueStopKey = \"CAREER_SCENARIO_MISMATCH\""))
            assertTrue(stop.contains("StartModule.queueStopRequested = true"))
            assertTrue(stop.contains("throw InterruptedException(reason)"))
            val main = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun checkRaceDayCareerScenario() {"))
            assertTrue(main.contains("stopOnForeignCareerScenario(decision.foreign)"))
            assertEquals(1, Regex("queueStopKey = \"CAREER_SCENARIO_MISMATCH\"").findAll(campaign).count(), "one stop path")
        }

        @Test
        fun `URA Finale has no button, so only the four others can be proven including Unity Cup Finals`() {
            val map = campaign.substring(campaign.indexOf("private val scenarioButtons"), campaign.indexOf("private fun captureClearScenarioBitmap()"))
            assertTrue(map.contains("GrandConcertScenario.KEY to ButtonRacesGrandConcert"))
            assertTrue(map.contains("GrandmastersScenario.KEY to ButtonTreeGrandmasters"))
            assertTrue(map.contains("\"Trackblazer\" to ButtonShopTrackblazer"))
            assertTrue(map.contains("\"Unity Cup\" to ButtonUnityCupRace"))
            assertTrue(map.contains("\"Unity Cup\" to ButtonUnityCupRaceFinal"))
            assertFalse(map.contains("URA"))
        }

        @Test
        fun `scenario check logs say the run did not pick the career scenario`() {
            val checks = campaign.substring(campaign.indexOf("private fun checkReEnteredCareerScenario(): Boolean {"), campaign.indexOf("private fun stopOnForeignCareerScenario("))
            assertFalse(checks.contains("did not start"), "covers launches begun past Scenario Select too")
            assertTrue(checks.contains("whose scenario this run did not pick"))
        }

        @Test
        fun `only a navigation that started a career marks the run's career as launched`() {
            assertFalse(exportsCareerLaunched(careerLaunchInitiated = true, launchScreenSeen = false), "bare Skip-pill TAP_TO_CONTINUE latch on resume must not export careerLaunched")
            assertFalse(exportsCareerLaunched(careerLaunchInitiated = false, launchScreenSeen = true))
            assertTrue(exportsCareerLaunched(careerLaunchInitiated = true, launchScreenSeen = true))
            val saved = CareerEndKey(trainee = "Oguri Cap", scenario = gc, fans = 250_000, atMs = 1_000L)
            assertTrue(
                careerEndAlreadyRecorded(
                    saved = saved,
                    trainee = "Oguri Cap",
                    scenario = gc,
                    fans = 250_000,
                    careerLaunched = exportsCareerLaunched(careerLaunchInitiated = true, launchScreenSeen = false),
                    completed = true,
                    nowMs = 2_000L,
                ),
                "a Skip-pill resume preserves career-end dedupe",
            )
            assertTrue(
                navigator.contains("careerLaunchScreenSeen = current.careerLaunchScreenSeen || isRealCareerLaunchScreen(detectedState, finalizeToHomeMode, launchFlowEntered),"),
                "only real career launches (PRE_RUN_CONFIRMATION, or post-Home non-TAP_TO_CONTINUE) mark careerLaunchScreenSeen",
            )
            val tapOnly =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.TAP_TO_CONTINUE,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(tapOnly.careerLaunchInitiated)
            assertFalse(tapOnly.careerLaunchScreenSeen, "TAP_TO_CONTINUE must not mark careerLaunchScreenSeen")

            // Direct start or mid-career retry landing on an existing career's ButtonSkip / CINEMATIC_INTRO
            // or QUICK_MODE_PROMPT without visiting Home or PRE_RUN_CONFIRMATION must NOT export careerLaunched,
            // so Game.start never wipes careerEndKey, activeRaceAttempt, stallRestartBudget, or GM special-race state.
            val existingCareerCinematic =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(existingCareerCinematic.careerLaunchInitiated)
            assertFalse(
                existingCareerCinematic.careerStartTapped,
                "landing directly on an existing career's CINEMATIC_INTRO without Home or PRE_RUN_CONFIRMATION must not latch careerStartTapped",
            )
            assertFalse(existingCareerCinematic.newCareerLaunched)
            assertFalse(
                existingCareerCinematic.careerLaunchScreenSeen,
                "landing directly on an existing career's CINEMATIC_INTRO without Home or PRE_RUN_CONFIRMATION must not mark careerLaunchScreenSeen",
            )
            assertFalse(exportsCareerLaunched(existingCareerCinematic.careerLaunchInitiated, existingCareerCinematic.careerLaunchScreenSeen))

            val existingCareerQuickMode =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.QUICK_MODE_PROMPT,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(),
                )
            assertFalse(existingCareerQuickMode.careerLaunchScreenSeen, "QUICK_MODE_PROMPT without Home or PRE_RUN_CONFIRMATION must not export careerLaunched")

            // Post-Home CINEMATIC_INTRO / QUICK_MODE_PROMPT and any non-finalize PRE_RUN_CONFIRMATION DO export careerLaunched.
            val postHomeCinematic =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(postHomeCinematic.careerLaunchScreenSeen)
            assertTrue(exportsCareerLaunched(postHomeCinematic.careerLaunchInitiated, postHomeCinematic.careerLaunchScreenSeen))

            val preRunDirect =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = false,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(preRunDirect.careerLaunchScreenSeen, "PRE_RUN_CONFIRMATION starts a real career even when started directly on Final Confirmation")
            assertTrue(exportsCareerLaunched(preRunDirect.careerLaunchInitiated, preRunDirect.careerLaunchScreenSeen))

            val preRun =
                applyLaunchStateLatch(
                    detectedState = CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = LaunchLatchUpdate(),
                )
            assertTrue(preRun.careerLaunchScreenSeen, "launch screen must mark careerLaunchScreenSeen")
            assertEquals(1, Regex(Regex.escape("careerLaunchScreenSeen = false")).findAll(navigator).count(), "reset once per navigation")
            assertEquals(1, Regex(Regex.escape("careerLaunchScreenSeen = updatedLatch.careerLaunchScreenSeen")).findAll(navigator).count(), "updated only from applyLaunchStateLatch")
            assertTrue(
                navigator.contains("is TransitionResult.Success -> {\n                    return buildTransitionSuccessResult(currentState.name)") &&
                    navigator.contains(
                        "lastDetectedState = lastDetectedState,\n" +
                            "            careerResumed = careerResumed,\n" +
                            "            careerLaunched = exportsCareerLaunched(careerLaunchInitiated, careerLaunchScreenSeen),\n",
                    ),
            )
            assertTrue(
                navigator.contains("return NavigationResult(success = true, lastDetectedState = detectedState.name, careerResumed = true)"),
                "a resume never claims a launch",
            )
            assertTrue(startModule.contains("nextRunCareerLaunched = navResult.careerLaunched"), "the cold-start launch")
            assertTrue(startModule.contains("nextRunCareerLaunched = navResult.success && navResult.careerLaunched"), "the launch between runs")
            assertTrue(startModule.contains("val careerLaunched = nextRunCareerLaunched.also { nextRunCareerLaunched = false }"), "one run consumes it")
            assertTrue(startModule.contains("Game(context, selection, careerInFlight, careerLaunched, scenarioPicked)"))
            assertTrue(
                game.contains("if (navResult.careerLaunched) {\n                    careerLaunched = true"),
                "the run's own launch",
            )
        }

        @Test
        fun `a retry and a new session never inherit a launch`() {
            val retryStart = startModule.indexOf("if (retried) {")
            val retry = startModule.substring(retryStart, startModule.indexOf("if (isOverlayStop(", retryStart))
            assertFalse(retry.contains("nextRunCareerLaunched"), "the retry's second Game finds the flag already consumed")
            assertFalse(retry.contains("nextRunScenarioPicked"), "the same for the picked scenario")
            assertFalse(retry.contains("nextRunPickedScenario"), "the same for the picked scenario name")
            val reset = startModule.substring(startModule.indexOf("rotationResyncPrevIndex = -1\n                queueCurrentRun = 1"))
            assertTrue(reset.substring(0, 200).contains("nextRunCareerLaunched = false"))
            assertTrue(reset.substring(0, 240).contains("nextRunScenarioPicked = false"))
            assertTrue(reset.substring(0, 280).contains("nextRunPickedScenario = \"\""))
        }
    }

    @Nested
    @DisplayName("Grand Concert occluded Races button and halted resume career-end guard")
    inner class GrandConcertResumeRobustness {
        private fun loadPng(resourcePath: String): com.steve1316.uma_android_automation.utils.FixturePng {
            val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourcePath)) { "missing fixture $resourcePath" }
            return stream.use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
        }

        @Test
        fun `Grand Concert top-band markers prove GC on both real chibi-occluded summer halt frames and tallphone`() {
            val positives =
                listOf(
                    "fixtures/resumedscenario/gc_summer_chibi_races_1.png" to 0,
                    "fixtures/resumedscenario/gc_summer_chibi_races_2.png" to 0,
                    "fixtures/grandconcert/career_after_training.png" to 0,
                    "fixtures/grandconcert/career_scheduled.png" to 0,
                    "fixtures/tallphone/career_scheduled.png" to 94,
                )
            val savedInset = com.steve1316.uma_android_automation.utils.screenTopInset
            try {
                for ((path, inset) in positives) {
                    com.steve1316.uma_android_automation.utils.screenTopInset = inset
                    val img = loadPng(path)
                    val rawSampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> img.getRGB(x, y) }
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.grandConcertCareerScreenMarkersPresent(rawSampler, img.width, img.height),
                        "$path must prove Grand Concert via Performance Points panel + Hype Level gauge",
                    )
                    // Occluding the entire bottom-right Races button region cannot defeat the top-band markers.
                    val occluded =
                        com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                            if (x >= 720 && y >= 1500) 0xFF886644.toInt() else img.getRGB(x, y)
                        }
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.grandConcertCareerScreenMarkersPresent(occluded, img.width, img.height),
                        "$path with Races button occluded must still prove Grand Concert",
                    )
                }

                // Tall 1080x2316 Grand Concert capture with Races button obscured and a wrong stored top inset
                // (0, 40, 71, 150) must still prove Grand Concert through readScenarioScreenFromProbes.
                val tallImg = loadPng("fixtures/tallphone/career_scheduled.png")
                val tallOccluded =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        if (x >= 720 && y >= 1500) 0xFF886644.toInt() else tallImg.getRGB(x, y)
                    }
                for (wrongInset in listOf(0, 40, 71, 150)) {
                    com.steve1316.uma_android_automation.utils.screenTopInset = wrongInset
                    val read =
                        com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                            matchedButtons = emptySet(),
                            sampler = tallOccluded,
                            width = tallImg.width,
                            height = tallImg.height,
                        )
                    assertTrue(read.grandConcertMarkersMatched, "tallphone GC markers must recover at wrong inset $wrongInset")
                    assertEquals(setOf(gc), read.scenarios, "tallphone GC read must resolve to Grand Concert at wrong inset $wrongInset")
                    assertEquals(
                        ReEnteredScenarioDecision.Play(confirmed = true),
                        evaluateReEnteredCareerScenario(gc, read, read, { true }, inconclusiveBefore = 0),
                    )
                    for (other in listOf(gm, ura, uc, tb)) {
                        assertEquals(
                            ReEnteredScenarioDecision.StopForeign(gc),
                            evaluateReEnteredCareerScenario(other, read, read, { true }, inconclusiveBefore = 0),
                        )
                    }
                }
            } finally {
                com.steve1316.uma_android_automation.utils.screenTopInset = savedInset
            }
        }

        @Test
        fun `real Trackblazer pre-debut frame and every non-GC portrait fixture stay negative`() {
            val tbImg = loadPng("fixtures/resumedscenario/trackblazer_predebut_negative.png")
            val tbSampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> tbImg.getRGB(x, y) }
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandConcertCareerScreenMarkersPresent(tbSampler, tbImg.width, tbImg.height),
                "real Trackblazer Junior Pre-Debut frame (with pink stat row) must never match Grand Concert",
            )

            // Sweep every full portrait PNG fixture in src/test/resources/fixtures except the known
            // unlocked Grand Concert main-screen captures.
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var fixturesRoot: File? = null
            repeat(8) {
                val candidate = File(dir, "android/app/src/test/resources/fixtures")
                val alt = File(dir, "src/test/resources/fixtures")
                if (candidate.isDirectory) fixturesRoot = candidate
                else if (alt.isDirectory) fixturesRoot = alt
                dir = dir?.parentFile
            }
            val root = requireNotNull(fixturesRoot) { "fixtures directory not found" }
            val expectedPositives =
                setOf(
                    "resumedscenario/gc_summer_chibi_races_1.png",
                    "resumedscenario/gc_summer_chibi_races_2.png",
                    "grandconcert/career_after_training.png",
                    "grandconcert/career_scheduled.png",
                    "tallphone/career_scheduled.png",
                )
            var checkedNegatives = 0
            root.walkTopDown()
                .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                .sortedBy { it.path }
                .forEach { file ->
                    val rel = file.relativeTo(root).path.replace('\\', '/')
                    if (rel in expectedPositives) return@forEach
                    val img = file.inputStream().use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
                    if (img.width < 500 || img.height < img.width) return@forEach
                    val sampler =
                        com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                            img.getRGB(x.coerceIn(0, img.width - 1), y.coerceIn(0, img.height - 1))
                        }
                    assertFalse(
                        com.steve1316.uma_android_automation.utils.grandConcertCareerScreenMarkersPresent(sampler, img.width, img.height),
                        "non-GC-main fixture $rel must not match Grand Concert markers",
                    )
                    checkedNegatives++
                }
            assertTrue(checkedNegatives >= 100, "expected full-screen negative fixture sweep to cover >= 100 captures, got $checkedNegatives")
        }

        @Test
        fun `halted resume stops do not record a career end`() {
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "CAREER_SCENARIO_UNPROVEN",
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "CAREER_SCENARIO_MISMATCH",
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "SCENARIO_MISMATCH",
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "TRAINEE_MISMATCH",
                ),
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    null,
                ),
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_COMPLETE,
                    "CAREER_SCENARIO_UNPROVEN",
                ),
            )

            val taskSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Task.kt")
            assertTrue(taskSrc.contains("if (shouldRecordCareerEnd(result.code, StartModule.queueStopKey)) {\n            careerEndLedgerLine(result)?.let { MessageLog.i(TAG, it) }\n        }"))
            val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val onScreen = campaignSrc.substring(campaignSrc.indexOf("private fun readScenarioScreen("), campaignSrc.indexOf("private fun checkReEnteredCareerScenario()"))
            assertTrue(
                onScreen.contains("readScenarioScreenFromProbes("),
                "readScenarioScreen must delegate to readScenarioScreenFromProbes",
            )
            val chibiFrame = loadPng("fixtures/resumedscenario/gc_summer_chibi_races_1.png")
            val chibiRead =
                com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                    matchedButtons = emptySet(),
                    sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> chibiFrame.getRGB(x, y) },
                    width = chibiFrame.width,
                    height = chibiFrame.height,
                )
            assertEquals(setOf(gc), chibiRead.scenarios, "readScenarioScreenFromProbes must prove Grand Concert via top-band markers when Races is occluded")
            assertTrue(chibiRead.grandConcertMarkersMatched)
            assertFalse(campaignSrc.contains("grandConcertMainScreenThemePresent"), "unsafe pink stat-row probe must be removed")
        }
    }

    @Nested
    @DisplayName("Grandmasters turn-1 locked Tree slot and top-band scenario proof")
    inner class GrandmastersTurnOneProof {
        private fun loadPng(resourcePath: String): com.steve1316.uma_android_automation.utils.FixturePng {
            val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resourcePath)) { "missing fixture $resourcePath" }
            return stream.use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
        }

        private fun assetPng(relativePath: String): com.steve1316.uma_android_automation.utils.FixturePng {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            repeat(8) {
                for (candidate in listOf(File(dir, "android/app/src/main/assets/images/$relativePath"), File(dir, "src/main/assets/images/$relativePath"))) {
                    if (candidate.isFile) return candidate.inputStream().use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
                }
                dir = dir?.parentFile
            }
            throw AssertionError("missing asset $relativePath")
        }

        private fun bestGrayNcc(
            haystack: com.steve1316.uma_android_automation.utils.FixturePng,
            needle: com.steve1316.uma_android_automation.utils.FixturePng,
            step: Int = 2,
        ): Double {
            fun luma(argb: Int): Double {
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                return 0.299 * r + 0.587 * g + 0.114 * b
            }
            val nw = needle.width
            val nh = needle.height
            val n = nw * nh
            val tmpl = DoubleArray(n)
            var tMean = 0.0
            for (y in 0 until nh) {
                for (x in 0 until nw) {
                    val v = luma(needle.getRGB(x, y))
                    tmpl[y * nw + x] = v
                    tMean += v
                }
            }
            tMean /= n
            var tVar = 0.0
            for (i in 0 until n) {
                val d = tmpl[i] - tMean
                tmpl[i] = d
                tVar += d * d
            }
            var best = -1.0
            for (oy in 0..(haystack.height - nh) step step) {
                for (ox in 0..(haystack.width - nw) step step) {
                    var sMean = 0.0
                    for (y in 0 until nh) {
                        for (x in 0 until nw) {
                            sMean += luma(haystack.getRGB(ox + x, oy + y))
                        }
                    }
                    sMean /= n
                    var num = 0.0
                    var sVar = 0.0
                    for (y in 0 until nh) {
                        for (x in 0 until nw) {
                            val sd = luma(haystack.getRGB(ox + x, oy + y)) - sMean
                            num += sd * tmpl[y * nw + x]
                            sVar += sd * sd
                        }
                    }
                    val denom = kotlin.math.sqrt(sVar * tVar)
                    if (denom > 1e-6) {
                        val score = num / denom
                        if (score > best) best = score
                    }
                }
            }
            return best
        }

        @Test
        fun `Grandmasters turn 1 proves Grandmasters from top-band chrome while Tree is still a padlocked question mark`() {
            val turn1Bottom = loadPng("fixtures/grandmasters/main_turn1_bottom_row.png")
            val treeTemplate = assetPng("components/button/tree_grandmasters.png")
            val gcRacesTemplate = assetPng("components/button/races_grandconcert.png")
            val treeScore = bestGrayNcc(turn1Bottom, treeTemplate)
            val gcRacesScore = bestGrayNcc(turn1Bottom, gcRacesTemplate)
            val bar = scenarioButtonConfidence(0.8)
            assertTrue(treeScore < bar, "turn-1 padlocked '?' slot does not match ButtonTreeGrandmasters ($treeScore < $bar)")
            assertTrue(gcRacesScore >= bar, "turn-1 padlocked 4-button Races slot cross-matches ButtonRacesGrandConcert ($gcRacesScore >= $bar) at 1080p")

            // Without the top-band Grandmasters marker, turn 1 either trips StopUnproven
            // (when Races misses on a phone) or stops as foreign Grand Concert via the shared narrow Races slot.
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gm, ScenarioScreenRead(emptySet()), ScenarioScreenRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
            val gcLavenderRead = ScenarioScreenRead(setOf(gc), headerClear = true, grandConcertHeaderMatched = true)
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gc),
                evaluateReEnteredCareerScenario(gm, gcLavenderRead, gcLavenderRead, { true }, inconclusiveBefore = 0),
            )
            // Default ScenarioScreenRead(setOf(gc)) must NOT assume lavender header chrome without an explicit signal.
            assertFalse(ScenarioScreenRead(setOf(gc)).grandConcertHeaderMatched)
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gc, ScenarioScreenRead(setOf(gc))))

            val positives =
                listOf(
                    "fixtures/grandmasters/main_turn1_top.png",
                    "fixtures/grandmasters/main_turn_predebut.png",
                    "fixtures/grandmasters/main_wisdom_ready_8slots.png",
                    "fixtures/grandmasters/main_x2_badges.png",
                    "fixtures/grandmasters/main_raceday_wisdom_ready.png",
                    "fixtures/grandmasters/main_gm_phase_5turns.png",
                    "fixtures/grandmasters/main_gm_finale_race_day.png",
                )
            for (path in positives) {
                val img = loadPng(path)
                val sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(sampler, img.width, img.height),
                    "$path must prove Grandmasters via top-band coral-red header and sub-calendar box",
                )
            }

            // Tall-phone top cutout (1080x2316 with inset 94): passes both when screenTopInset is set and when fallback offset scan runs.
            val turn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val tallSampler =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    val shifted = y - 94
                    if (shifted in 0 until turn1Top.height) turn1Top.getRGB(x.coerceIn(0, turn1Top.width - 1), shifted) else 0xFF000000.toInt()
                }
            val savedInset = com.steve1316.uma_android_automation.utils.screenTopInset
            try {
                com.steve1316.uma_android_automation.utils.screenTopInset = 94
                assertTrue(com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(tallSampler, 1080, 2316))
                com.steve1316.uma_android_automation.utils.screenTopInset = 0
                assertTrue(com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(tallSampler, 1080, 2316))
            } finally {
                com.steve1316.uma_android_automation.utils.screenTopInset = savedInset
            }

            val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val onScreen = campaignSrc.substring(campaignSrc.indexOf("private fun readScenarioScreen("), campaignSrc.indexOf("private fun checkReEnteredCareerScenario()"))
            assertTrue(
                onScreen.contains("readScenarioScreenFromProbes("),
                "readScenarioScreen must delegate to readScenarioScreenFromProbes",
            )
            val turn1Sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> turn1Top.getRGB(x, y) }
            val gmHeaderOnTurn1 = com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(turn1Sampler, turn1Top.width, turn1Top.height)
            assertTrue(gmHeaderOnTurn1)
            for (rawTemplates in listOf(emptySet(), setOf(gc))) {
                val detectedOnTurn1 =
                    com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                        buttonMatches = rawTemplates,
                        grandConcertMarkersMatched = false,
                        grandmastersHeaderMatched = gmHeaderOnTurn1,
                    )
                assertEquals(setOf(gm), detectedOnTurn1)
                val turn1Read = ScenarioScreenRead(detectedOnTurn1, grandConcertMarkersMatched = false, headerClear = true)
                assertEquals(
                    ReEnteredScenarioDecision.Play(confirmed = true),
                    evaluateReEnteredCareerScenario(gm, turn1Read, ScenarioScreenRead(emptySet()), { true }, inconclusiveBefore = 0),
                )
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(gm),
                    evaluateReEnteredCareerScenario(ura, turn1Read, turn1Read, { true }, inconclusiveBefore = 0),
                )
            }
        }

        @Test
        fun `Grandmasters header fallback is refused when another scenario's own exclusive marker matched`() {
            // Grand Concert's own Performance Points/Hype markers win over a conflicting GM header hit
            // and are never stripped by the shared-Races suppression rule.
            assertEquals(
                setOf(gc),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(gc),
                    grandConcertMarkersMatched = true,
                    grandmastersHeaderMatched = true,
                ),
            )
            assertEquals(
                setOf(gc),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = emptySet(),
                    grandConcertMarkersMatched = true,
                    grandmastersHeaderMatched = true,
                ),
            )
            // Unity Cup or Trackblazer button matches refuse a conflicting GM header hit.
            assertEquals(
                setOf(uc),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(uc),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = true,
                ),
            )
            assertEquals(
                setOf(tb),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(tb),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = true,
                ),
            )
            // Shared narrow Races button alone (no GC top-band markers) still allows GM header proof
            // on a real locked-Tree Grandmasters turn-1/2 frame and suppresses the shared-Races hit.
            assertEquals(
                setOf(gm),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(gc),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = true,
                ),
            )
            assertEquals(
                setOf(gm),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(gm, gc),
                    grandConcertMarkersMatched = false,
                    grandmastersHeaderMatched = false,
                ),
            )
            // Tree button plus Grand Concert's own top-band markers keeps Grand Concert (never suppressed).
            assertEquals(
                setOf(gm, gc),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(gm),
                    grandConcertMarkersMatched = true,
                    grandmastersHeaderMatched = false,
                ),
            )
            assertEquals(
                setOf(gm, gc),
                com.steve1316.uma_android_automation.bot.resolveDetectedCareerScenarios(
                    buttonMatches = setOf(gm, gc),
                    grandConcertMarkersMatched = true,
                    grandmastersHeaderMatched = false,
                ),
            )
        }

        private fun readFromTurn1Top(
            sampler: com.steve1316.uma_android_automation.utils.SparkPixelSampler,
            width: Int,
            height: Int,
            buttonMatches: Set<String>,
        ): ScenarioScreenRead =
            com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                matchedButtons = buttonMatches,
                sampler = sampler,
                width = width,
                height = height,
            )

        private fun fullScreenTopBandSampler(
            topCrop: com.steve1316.uma_android_automation.utils.FixturePng,
            cover: (Int, Int) -> Boolean = { _, _ -> false },
        ): com.steve1316.uma_android_automation.utils.SparkPixelSampler =
            com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                when {
                    cover(x, y) -> 0xFF1F2329.toInt()
                    y in 0 until topCrop.height -> topCrop.getRGB(x.coerceIn(0, topCrop.width - 1), y)
                    else -> 0xFF000000.toInt()
                }
            }

        @Test
        fun `top-band cover on early captures clears before look 1 and recognizes turn-1 Grandmasters`() {
            assertEquals(6, SCENARIO_HEADER_CLEAR_MAX_TRIES)
            assertEquals(1.5, SCENARIO_HEADER_CLEAR_WAIT_SECONDS)
            val turn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val coveredSampler = fullScreenTopBandSampler(turn1Top) { _, y -> y < 240 }
            val clearSampler = fullScreenTopBandSampler(turn1Top)
            val frames = listOf(coveredSampler, coveredSampler, clearSampler)
            var index = 0
            var waits = 0
            val settled =
                awaitScenarioHeaderClear(
                    capture = { frames[index++] },
                    isHeaderClear = { s -> com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(s, 1080, 1920) },
                    waitSettle = { waits++ },
                )
            assertEquals(2, waits)
            assertEquals(3, index)

            val first = readFromTurn1Top(settled, 1080, 1920, buttonMatches = setOf(gc))
            assertTrue(first.headerClear)
            assertEquals(setOf(gm), first.scenarios)
            assertFalse(needsSecondMainScenarioLook(gm, first))
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gm, first, ScenarioScreenRead(emptySet()), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.Confirm,
                evaluateRaceDayCareerScenario(gm, first, ScenarioScreenRead(emptySet())),
            )
            assertTrue(needsSecondMainScenarioLook(gc, first))
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gm),
                evaluateReEnteredCareerScenario(gc, first, first, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.StopForeign(gm),
                evaluateRaceDayCareerScenario(gc, first, first),
            )
        }

        @Test
        fun `covered top band on every capture never confirms Grand Concert on main screen or race day`() {
            val turn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val coveredSampler = fullScreenTopBandSampler(turn1Top) { _, y -> y < 240 }
            var captures = 0
            var waits = 0
            val settled =
                awaitScenarioHeaderClear(
                    capture = {
                        captures++
                        coveredSampler
                    },
                    isHeaderClear = { s -> com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(s, 1080, 1920) },
                    waitSettle = { waits++ },
                )
            assertEquals(SCENARIO_HEADER_CLEAR_MAX_TRIES, captures)
            assertEquals(SCENARIO_HEADER_CLEAR_MAX_TRIES - 1, waits)

            val first = readFromTurn1Top(settled, 1080, 1920, buttonMatches = setOf(gc))
            val second = readFromTurn1Top(coveredSampler, 1080, 1920, buttonMatches = setOf(gc))
            assertFalse(first.headerClear)
            assertFalse(first.grandConcertMarkersMatched)
            assertEquals(setOf(gc), first.scenarios)
            assertTrue(needsSecondMainScenarioLook(gc, first))
            assertTrue(needsSecondRaceDayScenarioLook(gc, first))
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, first, second, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.RetryHeaderCovered,
                evaluateReEnteredCareerScenario(gc, first, second, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, first, second, { false }, inconclusiveBefore = MAX_INCONCLUSIVE_SCENARIO_CHECKS - 1),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, first, second),
            )

            // Stop text, Retry log line, and saved report explain the covered top band truthfully (never blaming a missing Races button).
            val stopLine = com.steve1316.uma_android_automation.bot.reEnteredScenarioHeaderCoveredStopMessage()
            assertTrue(stopLine.contains("top of the screen stayed covered") && stopLine.contains("Grand Concert could not be told from Grandmasters"))
            assertTrue(stopLine.contains("career is kept"))
            assertFalse(stopLine.contains("did not show"))
            val retryLine = com.steve1316.uma_android_automation.bot.reEnteredScenarioRetryLogMessage(headerCovered = true, attempt = 1)
            assertTrue(retryLine.contains("Top of the screen stayed covered") && retryLine.contains("Grand Concert could not be told from Grandmasters"))
            assertFalse(retryLine.contains("No scenario button on two looks"))
            assertTrue(com.steve1316.uma_android_automation.bot.reEnteredScenarioRetryLogMessage(headerCovered = false, attempt = 1).contains("No scenario button on two looks"))
            // Foreign-then-empty under a steady scenario reports the conflicting scenario truthfully instead of claiming no button showed.
            val conflictingRetry = com.steve1316.uma_android_automation.bot.reEnteredScenarioRetryLogMessage(headerCovered = false, attempt = 1, seenOther = setOf(tb))
            assertTrue(conflictingRetry.contains("disagreed across two looks") && conflictingRetry.contains(tb))
            assertFalse(conflictingRetry.contains("No scenario button on two looks"))
            val conflictingStop = com.steve1316.uma_android_automation.bot.reEnteredScenarioUnprovenStopMessage(gm, seenOther = setOf(tb))
            assertTrue(conflictingStop.contains("showed $tb on one look") && conflictingStop.contains("never confirmed $gm") && conflictingStop.contains("career is kept"))
            assertFalse(conflictingStop.contains("did not show the"))
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldRecordCareerEnd(
                    com.steve1316.uma_android_automation.bot.TaskResultCode.TASK_RESULT_MANUALLY_STOPPED,
                    "CAREER_SCENARIO_HEADER_COVERED",
                ),
            )
            val queueReport =
                queueReportText(
                    org.json.JSONObject()
                        .put("kind", SessionEnd.STOPPED_BY_BOT.name)
                        .put("queueEnabled", true)
                        .put("totalRuns", 3)
                        .put("completedRuns", 1)
                        .put("resumable", true)
                        .put("reasonKey", "CAREER_SCENARIO_HEADER_COVERED"),
                )
            assertTrue(queueReport.reason.contains("the top of the screen stayed covered, so Grand Concert could not be told from Grandmasters. The career is kept."))
            assertFalse(queueReport.reason.contains("did not show"))
            assertTrue(queueReport.nextAction.orEmpty().contains("to continue the queue"))
        }

        @Test
        fun `header-clear wait logs one INFO line only when it retried or timed out`() {
            val logged = mutableListOf<String>()

            // Try 1 clear: silent (no log line).
            awaitScenarioHeaderClear(
                capture = { true },
                isHeaderClear = { it },
                waitSettle = {},
                onFinished = { tries, cleared ->
                    com.steve1316.uma_android_automation.bot.scenarioHeaderWaitLogMessage(tries, cleared)?.let(logged::add)
                },
            )
            assertEquals(emptyList<String>(), logged)

            // Cleared on try 3 (2 waits = 3.0s): one INFO line naming tries and seconds.
            var idx = 0
            val threeTries = listOf(false, false, true)
            awaitScenarioHeaderClear(
                capture = { threeTries[idx++] },
                isHeaderClear = { it },
                waitSettle = {},
                onFinished = { tries, cleared ->
                    com.steve1316.uma_android_automation.bot.scenarioHeaderWaitLogMessage(tries, cleared)?.let(logged::add)
                },
            )
            assertEquals(listOf("[CONFIG_DRIFT] Top header cleared after 3 tries (3.0s wait)."), logged)

            // Cleared on final 6th try (5 waits = 7.5s): still reports cleared, not covered.
            logged.clear()
            idx = 0
            val sixthClears = listOf(false, false, false, false, false, true)
            awaitScenarioHeaderClear(
                capture = { sixthClears[idx++] },
                isHeaderClear = { it },
                waitSettle = {},
                onFinished = { tries, cleared ->
                    com.steve1316.uma_android_automation.bot.scenarioHeaderWaitLogMessage(tries, cleared)?.let(logged::add)
                },
            )
            assertEquals(listOf("[CONFIG_DRIFT] Top header cleared after 6 tries (7.5s wait)."), logged)

            // Timed out after 6 tries (5 waits = 7.5s): one INFO line naming tries, seconds, and covered state.
            logged.clear()
            awaitScenarioHeaderClear(
                capture = { false },
                isHeaderClear = { it },
                waitSettle = {},
                onFinished = { tries, cleared ->
                    com.steve1316.uma_android_automation.bot.scenarioHeaderWaitLogMessage(tries, cleared)?.let(logged::add)
                },
            )
            assertEquals(
                listOf("[CONFIG_DRIFT] Top header stayed covered after 6 tries (7.5s wait); continuing scenario check."),
                logged,
            )

            // Production captureClearScenarioBitmap wires onFinished into MessageLog.i.
            val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val captureBody = campaignSrc.substring(campaignSrc.indexOf("private fun captureClearScenarioBitmap("), campaignSrc.indexOf("private fun readScenarioScreen("))
            assertTrue(
                captureBody.contains("onFinished = { tries, cleared ->") &&
                    captureBody.contains("scenarioHeaderWaitLogMessage(tries, cleared)?.let { MessageLog.i(TAG, it) }"),
                "captureClearScenarioBitmap must log one INFO line via scenarioHeaderWaitLogMessage",
            )
        }

        @Test
        fun `Grand Concert configured never skips look 2 and treats Grandmasters on either look as foreign`() {
            // Real Grand Concert turn 1 (Performance Points/Hype not unlocked yet, top Goal card white)
            // and mid-career Grand Concert (both top Goal card white and GC markers present) both confirm after look 2.
            val gcTurn1 = loadPng("fixtures/grandconcert/career_main_turn1.png")
            val gcTurn1Sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> gcTurn1.getRGB(x, y) }
            val realGcTurn1 = readFromTurn1Top(gcTurn1Sampler, gcTurn1.width, gcTurn1.height, buttonMatches = setOf(gc))
            assertTrue(realGcTurn1.headerClear)
            assertTrue(needsSecondMainScenarioLook(gc, realGcTurn1))
            assertTrue(needsSecondRaceDayScenarioLook(gc, realGcTurn1))
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, realGcTurn1, realGcTurn1, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.Confirm,
                evaluateRaceDayCareerScenario(gc, realGcTurn1, realGcTurn1),
            )

            val gcMid = loadPng("fixtures/grandconcert/career_scheduled.png")
            val gcMidSampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> gcMid.getRGB(x, y) }
            val realGcMid = readFromTurn1Top(gcMidSampler, gcMid.width, gcMid.height, buttonMatches = emptySet())
            assertTrue(realGcMid.grandConcertMarkersMatched)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, realGcMid, realGcMid, { true }, inconclusiveBefore = 0),
            )

            // A partial left cover over the coral bar also covers the left calendar card, so
            // headerClear stays false: persistent partial cover or partial-then-empty never confirms
            // Grand Concert on a locked-Tree Grandmasters screen, while a clear look 2 stops as foreign.
            val gmTurn1 = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val partialCover = fullScreenTopBandSampler(gmTurn1) { x, y -> x < 400 && y < 240 }
            val clearGm = fullScreenTopBandSampler(gmTurn1)
            val look1 = readFromTurn1Top(partialCover, 1080, 1920, buttonMatches = setOf(gc))
            val look2 = readFromTurn1Top(clearGm, 1080, 1920, buttonMatches = setOf(gc))
            assertFalse(look1.headerClear, "left partial cover over coral header must not read headerClear")
            assertEquals(setOf(gc), look1.scenarios)
            assertEquals(setOf(gm), look2.scenarios)
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, look1, look1, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, look1, ScenarioScreenRead(emptySet(), headerClear = false), { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, look1, look1),
            )
            assertTrue(needsSecondMainScenarioLook(gc, look1))
            assertTrue(needsSecondRaceDayScenarioLook(gc, look1))
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gm),
                evaluateReEnteredCareerScenario(gc, look1, look2, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.StopForeign(gm),
                evaluateRaceDayCareerScenario(gc, look1, look2),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gm),
                evaluateReEnteredCareerScenario(gc, look2, look1, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.StopForeign(gm),
                evaluateRaceDayCareerScenario(gc, look2, look1),
            )
        }

        @Test
        fun `steady scenarios never play on after a non-matching first read and an empty second read`() {
            val gcOnly = ScenarioScreenRead(setOf(gc), grandConcertMarkersMatched = false, headerClear = false)
            val empty = ScenarioScreenRead(emptySet(), grandConcertMarkersMatched = false, headerClear = false)
            assertEquals(
                ReEnteredScenarioDecision.RetryHeaderCovered,
                evaluateReEnteredCareerScenario(gm, gcOnly, empty, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gm, gcOnly, empty, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gm, gcOnly, empty, { false }, inconclusiveBefore = MAX_INCONCLUSIVE_SCENARIO_CHECKS - 1),
            )
            val tbOnly = ScenarioScreenRead(setOf(tb), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.Retry,
                evaluateReEnteredCareerScenario(gm, tbOnly, empty, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gm, tbOnly, empty, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Retry,
                evaluateReEnteredCareerScenario(gc, tbOnly, empty, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, tbOnly, empty, { true }, inconclusiveBefore = 0),
            )
            // Scenarios without a steady button on every turn still play on when one look saw a foreign button and the next was empty and the screen held.
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, gcOnly, empty, { true }, inconclusiveBefore = 0),
            )
            // When the screen did NOT hold (e.g. a dialog covered look 2), URA retries instead of locking in Play(false).
            val gmClear = ScenarioScreenRead(setOf(gm), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.Retry,
                evaluateReEnteredCareerScenario(ura, gmClear, empty, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, gmClear, empty, { false }, inconclusiveBefore = MAX_INCONCLUSIVE_SCENARIO_CHECKS - 1),
            )
            // Grandmasters configured with two covered-header shared-Races reads stops as StopHeaderCovered, never false StopForeign(Grand Concert).
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gm, gcOnly, gcOnly, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.RetryHeaderCovered,
                evaluateReEnteredCareerScenario(gm, gcOnly, gcOnly, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gm, gcOnly, gcOnly),
            )
            // Clear header WITHOUT Grand Concert's lavender header or top-band markers does NOT prove Grand Concert.
            val gcNonLavenderClear = ScenarioScreenRead(setOf(gc), grandConcertMarkersMatched = false, headerClear = true, grandConcertHeaderMatched = false)
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gc, gcNonLavenderClear))
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gcNonLavenderClear, gcNonLavenderClear, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gm, gcNonLavenderClear, gcNonLavenderClear, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gm, gcNonLavenderClear, gcNonLavenderClear),
            )
            // Genuine uncovered Grand Concert reads (lavender header matched) still stop Grandmasters as StopForeign(Grand Concert).
            val gcClear = ScenarioScreenRead(setOf(gc), grandConcertMarkersMatched = false, headerClear = true, grandConcertHeaderMatched = true)
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gc),
                evaluateReEnteredCareerScenario(gm, gcClear, gcClear, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.StopForeign(gc),
                evaluateRaceDayCareerScenario(gm, gcClear, gcClear),
            )
            // Contradictory positive captures under Grand Concert (for example genuine GC markers on one look and GM or TB on the other)
            // must never confirm Grand Concert, while positive-plus-empty continues to confirm Grand Concert.
            val gcWithMarkers = ScenarioScreenRead(setOf(gc), grandConcertMarkersMatched = true, headerClear = true, grandConcertHeaderMatched = true)
            val emptyLook = ScenarioScreenRead(emptySet(), grandConcertMarkersMatched = false, headerClear = false, grandConcertHeaderMatched = false)
            val gmLook = ScenarioScreenRead(setOf(gm), grandConcertMarkersMatched = false, headerClear = true, grandConcertHeaderMatched = false)
            val tbLook = ScenarioScreenRead(setOf(tb), grandConcertMarkersMatched = false, headerClear = true, grandConcertHeaderMatched = false)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, gcWithMarkers, emptyLook, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, emptyLook, gcWithMarkers, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.Confirm,
                evaluateRaceDayCareerScenario(gc, gcWithMarkers, emptyLook),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gcWithMarkers, gmLook, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gmLook, gcWithMarkers, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.Retry,
                evaluateReEnteredCareerScenario(gc, gcWithMarkers, gmLook, { false }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, gcWithMarkers, gmLook),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gcWithMarkers, tbLook, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, gcWithMarkers, tbLook),
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.reEnteredScenarioUnprovenStopMessage(gc, setOf(gm), seenOnBothLooks = false)
                    .contains("on one look"),
            )
            assertTrue(
                com.steve1316.uma_android_automation.bot.reEnteredScenarioUnprovenStopMessage(gc, setOf(gm, tb), seenOnBothLooks = true)
                    .contains("across two looks"),
            )
            // Ambiguous simultaneous markers (Tree + GC markers, or Tree + Trackblazer) never confirm either scenario or falsely claim foreign.
            val gmAndGcMarkers = ScenarioScreenRead(setOf(gm, gc), grandConcertMarkersMatched = true, headerClear = true)
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gm, gmAndGcMarkers))
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gc, gmAndGcMarkers))
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gm, gmAndGcMarkers, gmAndGcMarkers, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gmAndGcMarkers, gmAndGcMarkers, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, gmAndGcMarkers, gmAndGcMarkers),
            )
            val gmAndTb = ScenarioScreenRead(setOf(gm, tb), grandConcertMarkersMatched = false, headerClear = true)
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gm, gmAndTb))
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(tb, gmAndTb))
            // A deferred Retry in checkReEnteredCareerScenario exits process() immediately instead of falling through into events, races, or misc actions.
            val gate = com.steve1316.uma_android_automation.bot.ReEnteredScenarioTickGate()
            var turnActionRan = false
            var retryLogs = 0
            gate.beginTick()
            val retryAllowed =
                gate.applyDecision(
                    decision = ReEnteredScenarioDecision.Retry,
                    onRetry = { _, _ -> retryLogs++ },
                    onTerminal = { error("Retry must not enter terminal branch") },
                )
            if (retryAllowed) turnActionRan = true
            assertFalse(retryAllowed)
            assertTrue(gate.consumeDeferredTick(), "Retry must defer the tick so process() returns before any fallback branch")
            assertFalse(gate.consumeDeferredTick(), "consuming the deferral clears it")
            assertFalse(turnActionRan, "Retry must defer the tick before any turn action runs")
            assertEquals(1, gate.inconclusiveChecks)
            assertEquals(1, retryLogs)

            gate.beginTick()
            val coveredAllowed =
                gate.applyDecision(
                    decision = ReEnteredScenarioDecision.RetryHeaderCovered,
                    onRetry = { headerCovered, attempt ->
                        assertTrue(headerCovered)
                        assertEquals(2, attempt)
                        retryLogs++
                    },
                    onTerminal = { error("RetryHeaderCovered must not enter terminal branch") },
                )
            assertFalse(coveredAllowed)
            assertTrue(gate.consumeDeferredTick(), "RetryHeaderCovered must defer the tick so process() returns early")
            assertEquals(2, gate.inconclusiveChecks)
            assertEquals(2, retryLogs)

            // A non-main-screen tick clears any unconsumed deferral so fallback branches still run normally.
            gate.applyDecision(ReEnteredScenarioDecision.Retry, { _, _ -> }, { false })
            gate.beginTick()
            assertFalse(gate.consumeDeferredTick(), "beginTick() must clear prior deferral on a fresh tick")

            // Once the scenario confirms, the gate clears inconclusiveChecks and allows the turn to run.
            gate.beginTick()
            val playAllowed =
                gate.applyDecision(
                    decision = ReEnteredScenarioDecision.Play(confirmed = true),
                    onRetry = { _, _ -> error("Play must not call onRetry") },
                    onTerminal = { true },
                )
            if (playAllowed) turnActionRan = true
            assertTrue(playAllowed)
            assertFalse(gate.consumeDeferredTick())
            assertTrue(turnActionRan)
            assertEquals(0, gate.inconclusiveChecks)

            val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            val processSrc = campaignSrc.substring(campaignSrc.indexOf("override fun process(): TaskResult? {"), campaignSrc.indexOf("if (checkTrainingEventScreen())"))
            val beginIdx = processSrc.indexOf("reEnteredScenarioGate.beginTick()")
            val mainIdx = processSrc.indexOf("if (handleMainScreen()) {")
            val deferIdx = processSrc.indexOf("if (reEnteredScenarioGate.consumeDeferredTick()) {")
            assertTrue(
                beginIdx in 0 until mainIdx &&
                    deferIdx > mainIdx &&
                    processSrc.substring(deferIdx).contains("return null"),
                "process() must reset reEnteredScenarioGate before handleMainScreen and return immediately on consumeDeferredTick()",
            )
        }

        @Test
        fun `non-Grandmasters non-Grand Concert settings stop on mixed or covered-header Grandmasters and Grand Concert reads`() {
            val gmTurn1 = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val gcTurn1 = loadPng("fixtures/grandconcert/career_main_turn1.png")
            val realBannerTop = loadPng("fixtures/resumedscenario/gm_turn1_banner_cover_top.png")
            val gmRead = readFromTurn1Top(fullScreenTopBandSampler(gmTurn1), 1080, 1920, buttonMatches = setOf(gc))
            val gmBannerCovered = readFromTurn1Top(fullScreenTopBandSampler(realBannerTop), 1080, 1920, buttonMatches = setOf(gc))
            val gcBannerCovered = readFromTurn1Top(fullScreenTopBandSampler(gcTurn1) { _, y -> y < 240 }, gcTurn1.width, gcTurn1.height, buttonMatches = setOf(gc))
            val gcClear = ScenarioScreenRead(setOf(gc), grandConcertMarkersMatched = false, headerClear = true, grandConcertHeaderMatched = true)

            assertEquals(setOf(gm), gmRead.scenarios)
            assertEquals(setOf(gc), gmBannerCovered.scenarios)
            assertFalse(gmBannerCovered.headerClear)
            assertFalse(gmBannerCovered.grandConcertMarkersMatched)
            assertEquals(setOf(gc), gcBannerCovered.scenarios)
            assertFalse(gcBannerCovered.headerClear)
            assertFalse(gcBannerCovered.grandConcertMarkersMatched)

            for (configured in listOf(ura, uc, tb)) {
                // Split Grandmasters / Grand Concert looks in either order stop as foreign Grandmasters.
                for (gcLook in listOf(gmBannerCovered, gcClear)) {
                    assertEquals(
                        ReEnteredScenarioDecision.StopForeign(gm),
                        evaluateReEnteredCareerScenario(configured, gmRead, gcLook, { true }, inconclusiveBefore = 0),
                        "$configured with (GM, GC) must stop as foreign Grandmasters",
                    )
                    assertEquals(
                        ReEnteredScenarioDecision.StopForeign(gm),
                        evaluateReEnteredCareerScenario(configured, gcLook, gmRead, { true }, inconclusiveBefore = 0),
                        "$configured with (GC, GM) must stop as foreign Grandmasters",
                    )
                    assertEquals(
                        RaceDayScenarioDecision.StopForeign(gm),
                        evaluateRaceDayCareerScenario(configured, gmRead, gcLook),
                        "$configured race day with (GM, GC) must stop as foreign Grandmasters",
                    )
                    assertEquals(
                        RaceDayScenarioDecision.StopForeign(gm),
                        evaluateRaceDayCareerScenario(configured, gcLook, gmRead),
                        "$configured race day with (GC, GM) must stop as foreign Grandmasters",
                    )
                }

                // Two banner-covered shared-Races reads under a third scenario cannot tell Grandmasters from
                // Grand Concert and must word the foreign stop as "Grandmasters or Grand Concert" instead of naming one.
                val ambiguousPair = com.steve1316.uma_android_automation.bot.AMBIGUOUS_NARROW_FOREIGN_SCENARIO
                for (covered in listOf(gmBannerCovered, gcBannerCovered)) {
                    assertEquals(
                        ReEnteredScenarioDecision.StopForeign(ambiguousPair),
                        evaluateReEnteredCareerScenario(configured, covered, covered, { true }, inconclusiveBefore = 0),
                        "$configured with two banner-covered shared-Races reads must stop as foreign '$ambiguousPair'",
                    )
                    assertEquals(
                        RaceDayScenarioDecision.StopForeign(ambiguousPair),
                        evaluateRaceDayCareerScenario(configured, covered, covered),
                        "$configured race day with two banner-covered shared-Races reads must stop as foreign '$ambiguousPair'",
                    )
                }
                assertTrue(
                    com.steve1316.uma_android_automation.bot.foreignScenarioMismatchMessage(ambiguousPair, configured)
                        .contains("is a Grandmasters or Grand Concert career, but this run loaded $configured settings"),
                )
            }

            // Grandmasters and Grand Concert still report covered header instead of false StopForeign.
            for (configured in listOf(gm, gc)) {
                assertEquals(
                    ReEnteredScenarioDecision.StopHeaderCovered,
                    evaluateReEnteredCareerScenario(configured, gmBannerCovered, gmBannerCovered, { true }, inconclusiveBefore = 0),
                )
                assertEquals(
                    RaceDayScenarioDecision.LeaveUnconfirmed,
                    evaluateRaceDayCareerScenario(configured, gmBannerCovered, gmBannerCovered),
                )
            }

            // Foreign-then-empty under URA and repeated mutually-exclusive multi-scenario looks stay unconfirmed Play(false).
            val empty = ScenarioScreenRead(emptySet(), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, gmRead, empty, { true }, inconclusiveBefore = 0),
            )
            val gcAndTb = ScenarioScreenRead(setOf(gc, tb), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(ura, gcAndTb, gcAndTb, { true }, inconclusiveBefore = 0),
            )
            // Under URA Finale, Unity Cup, or Trackblazer settings, a look that mixes a foreign scenario
            // with another non-configured scenario's button and agrees on a singleton on the second look
            // must stop as foreign instead of retrying into Play(false), matching 1.10.0.
            val gmAndTb = ScenarioScreenRead(setOf(gm, tb), grandConcertMarkersMatched = false, headerClear = true)
            val tbRead = ScenarioScreenRead(setOf(tb), grandConcertMarkersMatched = false, headerClear = true)
            val tbAndUc = ScenarioScreenRead(setOf(tb, uc), grandConcertMarkersMatched = false, headerClear = true)
            for (configured in listOf(ura, uc)) {
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(gm),
                    evaluateReEnteredCareerScenario(configured, gmAndTb, gmRead, { false }, inconclusiveBefore = 0),
                    "$configured with ({GM, TB}, {GM}) must stop as foreign Grandmasters instead of retrying into unconfirmed play",
                )
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(gm),
                    evaluateReEnteredCareerScenario(configured, gmRead, gmAndTb, { true }, inconclusiveBefore = 0),
                )
                assertEquals(
                    RaceDayScenarioDecision.StopForeign(gm),
                    evaluateRaceDayCareerScenario(configured, gmAndTb, gmRead),
                )
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(gc),
                    evaluateReEnteredCareerScenario(configured, gcAndTb, gcClear, { false }, inconclusiveBefore = 0),
                )
                assertEquals(
                    RaceDayScenarioDecision.StopForeign(gc),
                    evaluateRaceDayCareerScenario(configured, gcAndTb, gcClear),
                )
            }
            // Non-narrow singleton intersections ({GM, TB} + {TB} and {TB, UC} + {TB} under URA) stop as Trackblazer.
            for (mixed in listOf(gmAndTb, tbAndUc)) {
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(tb),
                    evaluateReEnteredCareerScenario(ura, mixed, tbRead, { false }, inconclusiveBefore = 0),
                )
                assertEquals(
                    RaceDayScenarioDecision.StopForeign(tb),
                    evaluateRaceDayCareerScenario(ura, mixed, tbRead),
                )
            }
            val gmAndUc = ScenarioScreenRead(setOf(gm, uc), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.StopForeign(gm),
                evaluateReEnteredCareerScenario(tb, gmAndUc, gmRead, { false }, inconclusiveBefore = 0),
            )
            // Configured-seen guard: when Trackblazer itself matched on look 1 ({GM, TB} then {GM} under TB),
            // do not immediately halt as foreign on a single noisy look.
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = false),
                evaluateReEnteredCareerScenario(tb, gmAndTb, gmRead, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(tb, gmAndTb, gmRead),
            )
            assertEquals(
                RaceDayScenarioDecision.StopForeign(gm),
                evaluateRaceDayCareerScenario(tb, gmAndUc, gmRead),
            )
            val tbClear = ScenarioScreenRead(setOf(tb), grandConcertMarkersMatched = false, headerClear = true)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(tb, tbClear, gmBannerCovered, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.Confirm,
                evaluateRaceDayCareerScenario(tb, tbClear, gmBannerCovered),
            )
            // Upper status toast covering (880, 115) while leaving the coral header and lower-right Goal margin (860, 182) exposed
            // keeps Grandmasters header identification intact via its dedicated white sample point.
            val upperToastTop = loadPng("fixtures/resumedscenario/gm_turn1_upper_toast_cover_top.png")
            val upperToastSampler = fullScreenTopBandSampler(upperToastTop)
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(upperToastSampler, 1080, 1920),
                "upper toast covering (880, 115) must read headerClear=false",
            )
            assertTrue(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(upperToastSampler, 1080, 1920),
                "Grandmasters header probe must still identify Grandmasters via its own (860, 182) sample when (880, 115) is covered",
            )
            val upperToastRead = readFromTurn1Top(upperToastSampler, 1080, 1920, buttonMatches = setOf(gc))
            assertEquals(setOf(gm), upperToastRead.scenarios)
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gm, upperToastRead, upperToastRead, { true }, inconclusiveBefore = 0),
            )
            for (other in listOf(gc, ura, uc, tb)) {
                assertEquals(
                    ReEnteredScenarioDecision.StopForeign(gm),
                    evaluateReEnteredCareerScenario(other, upperToastRead, upperToastRead, { true }, inconclusiveBefore = 0),
                )
            }
        }

        @Test
        fun `heads-up card covering the Goal badge never reads header-clear or confirms Grand Concert`() {
            val headsupTop = loadPng("fixtures/resumedscenario/gm_turn1_headsup_cover_top.png")
            val headsupSampler = fullScreenTopBandSampler(headsupTop)
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(headsupSampler, 1080, 1920),
                "heads-up card covering the Goal badge must not pass scenarioTopBandGoalCardWhite even when the lower Goal margin is white",
            )
            val look = readFromTurn1Top(headsupSampler, 1080, 1920, buttonMatches = setOf(gc))
            assertFalse(look.headerClear)
            assertEquals(setOf(gc), look.scenarios)
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, look, look, { true }, inconclusiveBefore = 0),
                "Grand Concert settings must never Play(true) on a turn-1 Grandmasters frame whose Goal badge is covered by a heads-up card",
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, look, look),
            )

            // A light-mode heads-up card (white over the badge) also fails the chromatic Goal-badge guard.
            val gmTurn1 = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val lightCardOverBadge =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (x in 220..360 && y in 110..175) 0xFFF5F5F5.toInt() else fullScreenTopBandSampler(gmTurn1).argb(x, y)
                }
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(lightCardOverBadge, 1080, 1920),
                "achromatic light heads-up card over the Goal badge must not pass scenarioTopBandGoalCardWhite",
            )

            // A chromatic card over the Goal badge (such as the warm salmon card RGB(223, 160, 149))
            // with both white samples exposed must also fail the Goal-badge guard and never confirm Grand Concert.
            val salmonCard = 0xFFDFA095.toInt()
            val salmonCardOverBadge =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (x in 220..360 && y in 110..175) salmonCard else fullScreenTopBandSampler(gmTurn1).argb(x, y)
                }
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(salmonCardOverBadge, 1080, 1920),
            )
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(salmonCardOverBadge, 1080, 1920),
                "salmon card RGB(223, 160, 149) over the Goal badge must not pass scenarioTopBandGoalCardWhite",
            )
            val salmonLook = readFromTurn1Top(salmonCardOverBadge, 1080, 1920, buttonMatches = setOf(gc))
            assertFalse(salmonLook.headerClear)
            assertEquals(
                ReEnteredScenarioDecision.StopHeaderCovered,
                evaluateReEnteredCareerScenario(gc, salmonLook, salmonLook, { true }, inconclusiveBefore = 0),
                "salmon card over a locked-Tree Grandmasters Goal badge must never Play(true) under Grand Concert settings",
            )

            // Saturated primary-colour covers over the Goal badge (pure blue, red, yellow, green, magenta)
            // must fail BOTH scenarioTopBandGoalCardWhite AND grandmastersCareerScreenMarkersPresent so a
            // pure-red overlay never proves Grandmasters and a non-badge overlay never confirms Grand Concert.
            for ((label, rgb) in listOf(
                "pure blue" to 0xFF0000FF.toInt(),
                "pure red" to 0xFFFF0000.toInt(),
                "pure yellow" to 0xFFFFFF00.toInt(),
                "pure green" to 0xFF00FF00.toInt(),
                "pure magenta" to 0xFFFF00FF.toInt(),
            )) {
                val covered =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        if (x in 220..360 && y in 110..175) rgb else fullScreenTopBandSampler(gmTurn1).argb(x, y)
                    }
                assertFalse(
                    com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(covered, 1080, 1920),
                    "$label cover over Goal badge must not pass scenarioTopBandGoalCardWhite",
                )
                assertFalse(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(covered, 1080, 1920),
                    "$label cover over Goal badge must not pass grandmastersCareerScreenMarkersPresent",
                )
                val fullRead = readFromTurn1Top(covered, 1080, 1920, buttonMatches = setOf(gc))
                assertEquals(setOf(gc), fullRead.scenarios, "$label cover over Goal badge must not prove Grandmasters")
                assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gm, fullRead))
                assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gc, fullRead))
            }
            // A pure-red cover over all three GM coral/warm points with a white (860, 182) Goal margin
            // must also never falsely prove Grandmasters on a non-GM frame.
            val pureRedTopOverlay =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (x in 760..920 && y in 165..200) 0xFFFFFFFF.toInt() else 0xFFFF0000.toInt()
                }
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(pureRedTopOverlay, 1080, 1920),
                "pure-red top overlay must never match grandmastersCareerScreenMarkersPresent",
            )

            // Stock-skin URA trainee Goal badges (green and pink) keep header-clear true on try 1.
            for ((label, rgb) in listOf(
                "stock-skin URA green" to 0xFF50C85F.toInt(),
                "stock-skin URA pink" to 0xFFF573B4.toInt(),
            )) {
                val stockBadge =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        if (x in 220..360 && y in 110..175) rgb else fullScreenTopBandSampler(gmTurn1).argb(x, y)
                    }
                assertTrue(
                    com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(stockBadge, 1080, 1920),
                    "$label Goal badge must pass scenarioTopBandGoalCardWhite without header-wait stalls",
                )
            }
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, salmonLook, salmonLook),
            )
        }

        @Test
        fun `Trackblazer Result Pts MAX gauge at the lower-right Goal margin still reads header-clear on try 1`() {
            val tbMaxTop = loadPng("fixtures/resumedscenario/tb_result_pts_max_top.png")
            val sampler = fullScreenTopBandSampler(tbMaxTop)
            // Confirm this fixture really carries the yellow Result Pts MAX gauge at the old (860, 182) spot.
            val oldRgb = tbMaxTop.getRGB(860, 182)
            assertTrue(((oldRgb ushr 16) and 0xFF) >= 240 && ((oldRgb ushr 8) and 0xFF) >= 220 && (oldRgb and 0xFF) <= 150)

            var tries = 0
            var waits = 0
            awaitScenarioHeaderClear(
                capture = {
                    tries++
                    sampler
                },
                isHeaderClear = { s -> com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(s, 1080, 1920) },
                waitSettle = { waits++ },
            )
            assertEquals(1, tries, "Trackblazer MAX gauge must read header-clear on try 1 without waiting 7.5s")
            assertEquals(0, waits)
            assertFalse(com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(sampler, 1080, 1920))
        }

        @Test
        fun `tall-phone Grandmasters top-band probe recovers from wrong nonzero stored inset without false positives`() {
            val turn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val shiftedTall =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    val shifted = y - 94
                    if (shifted in 0 until turn1Top.height) turn1Top.getRGB(x.coerceIn(0, turn1Top.width - 1), shifted) else 0xFF000000.toInt()
                }
            val unshiftedTall = fullScreenTopBandSampler(turn1Top)
            val gcTurn1 = loadPng("fixtures/grandconcert/career_main_turn1.png")
            val shiftedGcTall =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    val shifted = y - 94
                    if (shifted in 0 until gcTurn1.height) gcTurn1.getRGB(x.coerceIn(0, gcTurn1.width - 1), shifted) else 0xFF000000.toInt()
                }
            val tbNeg = loadPng("fixtures/resumedscenario/trackblazer_predebut_negative.png")
            val shiftedTbTall =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    val shifted = y - 94
                    if (shifted in 0 until tbNeg.height) tbNeg.getRGB(x.coerceIn(0, tbNeg.width - 1), shifted) else 0xFF000000.toInt()
                }
            val savedInset = com.steve1316.uma_android_automation.utils.screenTopInset
            try {
                for (wrongInset in listOf(0, 40, 150)) {
                    com.steve1316.uma_android_automation.utils.screenTopInset = wrongInset
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(shiftedTall, 1080, 2316),
                        "shifted tall GM capture must recover when stored inset is wrong ($wrongInset)",
                    )
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(shiftedTall, 1080, 2316),
                        "shifted tall GM Goal-card header clear must recover when stored inset is wrong ($wrongInset)",
                    )
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(shiftedGcTall, 1080, 2316),
                        "shifted tall GC Goal-card header clear must recover when stored inset is wrong ($wrongInset)",
                    )
                    assertFalse(
                        com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(shiftedGcTall, 1080, 2316),
                        "shifted tall GC capture must stay negative when stored inset is $wrongInset",
                    )
                    assertFalse(
                        com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(shiftedTbTall, 1080, 2316),
                        "shifted tall Trackblazer capture must stay negative when stored inset is $wrongInset",
                    )
                }
                // Larger tall-screen displacement (196 px, past the old 176 px scan cap) also recovers,
                // while a covered top band (y < 240) on the shifted capture stays non-clear.
                val deepShiftedTall =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        val shifted = y - 196
                        if (shifted in 0 until turn1Top.height) turn1Top.getRGB(x.coerceIn(0, turn1Top.width - 1), shifted) else 0xFF000000.toInt()
                    }
                val coveredShiftedTall =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        if (y < 240) 0xFF1F2329.toInt() else shiftedTall.argb(x, y)
                    }
                com.steve1316.uma_android_automation.utils.screenTopInset = 0
                assertTrue(com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(deepShiftedTall, 1080, 2316))
                assertTrue(com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(deepShiftedTall, 1080, 2316))
                assertFalse(com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(coveredShiftedTall, 1080, 2316))
                com.steve1316.uma_android_automation.utils.screenTopInset = 94
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(unshiftedTall, 1080, 2316),
                    "inset-0 tall GM capture must recover when stored inset is wrong (94)",
                )
            } finally {
                com.steve1316.uma_android_automation.utils.screenTopInset = savedInset
            }
        }

        @Test
        fun `every Grandmasters top-band colour sample is load-bearing and scales across 720p, 1080p, and 1440p`() {
            val turn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val baseline = fullScreenTopBandSampler(turn1Top)
            assertTrue(com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(baseline, 1080, 1920))

            fun withPatch(cx: Int, cy: Int, argb: Int): com.steve1316.uma_android_automation.utils.SparkPixelSampler =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (kotlin.math.abs(x - cx) <= 12 && kotlin.math.abs(y - cy) <= 12) argb else baseline.argb(x, y)
                }

            val neutralGrey = 0xFF787878.toInt()
            val salmonCard = 0xFFDFA095.toInt() // RGB(223, 160, 149): non-white event card over the Goal-card sample
            val modalDimmed = 0xFF969696.toInt()

            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(withPatch(115, 78, neutralGrey), 1080, 1920),
                "dropping the coral calendar bar check at (115, 78) must fail",
            )
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(withPatch(295, 165, neutralGrey), 1080, 1920),
                "dropping the coral Goal badge check at (295, 165) must fail",
            )
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(withPatch(42, 230, neutralGrey), 1080, 1920),
                "dropping the warm sub-calendar check at (42, 230) must fail",
            )
            val gmHeaderWhiteX = com.steve1316.uma_android_automation.utils.GM_HEADER_GOAL_WHITE_X
            val gmHeaderWhiteY = com.steve1316.uma_android_automation.utils.GM_HEADER_GOAL_WHITE_Y
            val whiteX = com.steve1316.uma_android_automation.utils.GM_GOAL_CARD_WHITE_X
            val whiteY = com.steve1316.uma_android_automation.utils.GM_GOAL_CARD_WHITE_Y
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(withPatch(gmHeaderWhiteX, gmHeaderWhiteY, salmonCard), 1080, 1920),
                "dropping the Grandmasters header white Goal-card check at ($gmHeaderWhiteX, $gmHeaderWhiteY) must fail on a warm event card",
            )
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(withPatch(gmHeaderWhiteX, gmHeaderWhiteY, modalDimmed), 1080, 1920),
                "dropping the Grandmasters header white Goal-card check at ($gmHeaderWhiteX, $gmHeaderWhiteY) must fail on a dimmed modal",
            )
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(withPatch(whiteX, whiteY, salmonCard), 1080, 1920),
                "scenarioTopBandGoalCardWhite must reject a non-white card at ($whiteX, $whiteY)",
            )
            val calX = com.steve1316.uma_android_automation.utils.GM_CALENDAR_CARD_WHITE_X
            val calY = com.steve1316.uma_android_automation.utils.GM_CALENDAR_CARD_WHITE_Y
            assertFalse(
                com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(withPatch(calX, calY, salmonCard), 1080, 1920),
                "scenarioTopBandGoalCardWhite must reject a covered left calendar card at ($calX, $calY)",
            )

            // Verify 720p and 1440p scaling on both positive Grandmasters turn 1 and negative Grand Concert turn 1.
            val gcTurn1 = loadPng("fixtures/grandconcert/career_main_turn1.png")
            for ((w, h) in listOf(720 to 1280, 1080 to 1920, 1440 to 2560)) {
                val scaledGm =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        val sx = (x * 1080.0 / w).toInt().coerceIn(0, 1079)
                        val sy = (y * 1920.0 / h).toInt().coerceIn(0, 1919)
                        baseline.argb(sx, sy)
                    }
                val scaledGc =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        val sx = (x * gcTurn1.width.toDouble() / w).toInt().coerceIn(0, gcTurn1.width - 1)
                        val sy = (y * gcTurn1.height.toDouble() / h).toInt().coerceIn(0, gcTurn1.height - 1)
                        gcTurn1.getRGB(sx, sy)
                    }
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(scaledGm, w, h),
                    "Grandmasters turn-1 header must match at ${w}x$h",
                )
                assertTrue(
                    com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(scaledGm, w, h),
                    "white Goal card must match at ${w}x$h",
                )
                assertFalse(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(scaledGc, w, h),
                    "Grand Concert turn-1 must stay negative at ${w}x$h",
                )
            }
        }

        @Test
        fun `long goal text on Grandmasters, Grand Concert, and Trackblazer top bands stays clear on try 1 without misreading scenarios`() {
            val gmLongGoals =
                (1..5).map { idx -> "fixtures/grandmasters/main_turn3_long_goal_${idx}_top.png" }
            for (path in gmLongGoals) {
                val img = loadPng(path)
                val full = fullScreenTopBandSampler(img)
                var tries = 0
                var waits = 0
                awaitScenarioHeaderClear(
                    capture = {
                        tries++
                        full
                    },
                    isHeaderClear = { s -> com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(s, 1080, 1920) },
                    waitSettle = { waits++ },
                )
                assertEquals(1, tries, "$path with long goal text must clear header on try 1")
                assertEquals(0, waits, "$path with long goal text must not wait for header clear")
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(full, 1080, 1920),
                    "$path with long goal text must prove Grandmasters via top-band chrome",
                )
            }

            for (path in listOf("fixtures/resumedscenario/gc_long_goal_top.png", "fixtures/resumedscenario/tb_long_goal_top.png")) {
                val img = loadPng(path)
                val w = img.width
                val h = (w * 1920L / 1080L).toInt()
                val full =
                    com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                        if (y in 0 until img.height) img.getRGB(x.coerceIn(0, img.width - 1), y) else 0xFF000000.toInt()
                    }
                var tries = 0
                var waits = 0
                awaitScenarioHeaderClear(
                    capture = {
                        tries++
                        full
                    },
                    isHeaderClear = { s -> com.steve1316.uma_android_automation.utils.scenarioTopBandGoalCardWhite(s, w, h) },
                    waitSettle = { waits++ },
                )
                assertEquals(1, tries, "$path with long goal text must clear header on try 1")
                assertEquals(0, waits, "$path with long goal text must not wait for header clear")
                assertFalse(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(full, w, h),
                    "$path must never match Grandmasters top-band markers",
                )
            }
        }

        @Test
        fun `URA Finale, Unity Cup, Trackblazer, and Grand Concert turn-1 and portrait fixtures never match Grandmasters markers`() {
            val namedNegatives =
                listOf(
                    "fixtures/trainingselection/career_menu_after_back.png",
                    "fixtures/resumedscenario/trackblazer_predebut_negative.png",
                    "fixtures/grandconcert/career_main_turn1.png",
                    "fixtures/grandconcert/career_scheduled.png",
                )
            for (path in namedNegatives) {
                val img = loadPng(path)
                val sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertFalse(
                    com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(sampler, img.width, img.height),
                    "non-Grandmasters career screen $path must not match Grandmasters markers",
                )
            }

            // Unity Cup's green scenario theme (measured on components/icon/unitycup_tutorial_header.png) must never match.
            val ucHeader = assetPng("components/icon/unitycup_tutorial_header.png")
            val ucGreen = ucHeader.getRGB(ucHeader.width - 10, ucHeader.height / 2)
            val syntheticUnityCupTop =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (x in 780..890 && y in 110..195) 0xFFFFFFFF.toInt() else ucGreen
                }
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(syntheticUnityCupTop, 1080, 1920),
                "Unity Cup lime-green top-band theme must never match Grandmasters markers",
            )

            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var fixturesRoot: File? = null
            repeat(8) {
                val candidate = File(dir, "android/app/src/test/resources/fixtures")
                val alt = File(dir, "src/test/resources/fixtures")
                if (candidate.isDirectory) fixturesRoot = candidate
                else if (alt.isDirectory) fixturesRoot = alt
                dir = dir?.parentFile
            }
            val root = requireNotNull(fixturesRoot) { "fixtures directory not found" }
            var checkedNegatives = 0
            root.walkTopDown()
                .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
                .sortedBy { it.path }
                .forEach { file ->
                    val rel = file.relativeTo(root).path.replace('\\', '/')
                    if (rel.startsWith("grandmasters/")) return@forEach
                    val img = file.inputStream().use { com.steve1316.uma_android_automation.utils.FixturePng.read(it) }
                    if (img.width < 500 || img.height < img.width) return@forEach
                    val sampler =
                        com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                            img.getRGB(x.coerceIn(0, img.width - 1), y.coerceIn(0, img.height - 1))
                        }
                    assertFalse(
                        com.steve1316.uma_android_automation.utils.grandmastersCareerScreenMarkersPresent(sampler, img.width, img.height),
                        "non-Grandmasters fixture $rel must not match Grandmasters markers",
                    )
                    assertFalse(
                        com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(sampler, img.width, img.height),
                        "non-Grandmasters fixture $rel must not match Grandmasters Tree button probe",
                    )
                    checkedNegatives++
                }
            assertTrue(checkedNegatives >= 100, "expected full-screen negative fixture sweep to cover >= 100 captures, got $checkedNegatives")
        }

        private fun fullScreenBottomBandSampler(
            bottomCrop: com.steve1316.uma_android_automation.utils.FixturePng,
            cropStartY: Int,
            extraBottomY: Int = 0,
        ): com.steve1316.uma_android_automation.utils.SparkPixelSampler =
            com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                val srcY = y - extraBottomY - cropStartY
                if (srcY in 0 until bottomCrop.height) bottomCrop.getRGB(x.coerceIn(0, bottomCrop.width - 1), srcY) else 0xFF000000.toInt()
            }

        @Test
        fun `Grandmasters Tree button with Wisdom Ready badge proves Grandmasters across resolutions and rejects locked turn-1`() {
            val treeTemplate = assetPng("components/button/tree_grandmasters.png")
            val bar = scenarioButtonConfidence(0.8)
            for (idx in 1..5) {
                val path = "fixtures/grandmasters/main_turn3_wisdom_ready_${idx}_bottom.png"
                val crop = loadPng(path)
                val templateScore = bestGrayNcc(crop, treeTemplate)
                assertTrue(
                    templateScore < bar,
                    "$path with Wisdom Ready badge misses ButtonTreeGrandmasters template ($templateScore < $bar)",
                )
                val full = fullScreenBottomBandSampler(crop, cropStartY = 1560)
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(full, 1080, 1920),
                    "$path must prove Grandmasters via grandmastersTreeButtonPresent even with top band dark",
                )
                val tallFull = fullScreenBottomBandSampler(crop, cropStartY = 1560, extraBottomY = 396)
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(tallFull, 1080, 2316),
                    "$path must prove Grandmasters on tall 1080x2316 screens",
                )
                for ((w, h) in listOf(720 to 1280, 1440 to 2560)) {
                    val scaled =
                        com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                            val sx = (x * 1080.0 / w).toInt().coerceIn(0, 1079)
                            val sy = (y * 1920.0 / h).toInt().coerceIn(0, 1919)
                            full.argb(sx, sy)
                        }
                    assertTrue(
                        com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(scaled, w, h),
                        "$path must prove Grandmasters at ${w}x$h",
                    )
                }
            }

            // All existing full-screen Grandmasters main screens (normal turns and race days) match.
            val fullGmPositives =
                listOf(
                    "fixtures/grandmasters/main_turn_predebut.png",
                    "fixtures/grandmasters/main_wisdom_ready_8slots.png",
                    "fixtures/grandmasters/main_x2_badges.png",
                    "fixtures/grandmasters/main_raceday_wisdom_ready.png",
                    "fixtures/grandmasters/main_gm_phase_5turns.png",
                    "fixtures/grandmasters/main_gm_finale_race_day.png",
                )
            for (path in fullGmPositives) {
                val img = loadPng(path)
                val sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> img.getRGB(x, y) }
                assertTrue(
                    com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(sampler, img.width, img.height),
                    "$path must match grandmastersTreeButtonPresent",
                )
            }

            // Turn-1 padlocked '?' bottom row stays negative so turn 1 continues to rely on the top-band check.
            val turn1Bottom = loadPng("fixtures/grandmasters/main_turn1_bottom_row.png")
            val turn1Full = fullScreenBottomBandSampler(turn1Bottom, cropStartY = 1600)
            assertFalse(
                com.steve1316.uma_android_automation.utils.grandmastersTreeButtonPresent(turn1Full, 1080, 1920),
                "turn-1 padlocked '?' bottom row must not match grandmastersTreeButtonPresent",
            )

            // Production readScenarioScreenFromProbes detects the Wisdom Ready Tree button even with a dark top band.
            val sampleWisdomBottom = fullScreenBottomBandSampler(loadPng("fixtures/grandmasters/main_turn3_wisdom_ready_1_bottom.png"), cropStartY = 1560)
            val probeRead =
                com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                    matchedButtons = setOf(gc),
                    sampler = sampleWisdomBottom,
                    width = 1080,
                    height = 1920,
                )
            assertEquals(setOf(gm), probeRead.scenarios, "readScenarioScreenFromProbes must prove GM via Tree slot even when top band is dark")

            // Real Grandmasters turn-1 capture with only the sub-calendar warm pill (42, 230) covered:
            // headerClear stays true (coral Goal badge and white corners are exposed), GM header fallback fails,
            // and Grand Concert's lavender header probe rejects the coral header so Grand Concert never plays it.
            val gmTurn1Top = loadPng("fixtures/grandmasters/main_turn1_top.png")
            val gmSubCalCovered =
                com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y ->
                    if (x in 10..90 && y in 210..255) {
                        0xFF303030.toInt()
                    } else if (y in 0 until gmTurn1Top.height) {
                        gmTurn1Top.getRGB(x.coerceIn(0, gmTurn1Top.width - 1), y)
                    } else {
                        0xFF000000.toInt()
                    }
                }
            val gmSubCalCoveredRead =
                com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                    matchedButtons = setOf(gc),
                    sampler = gmSubCalCovered,
                    width = 1080,
                    height = 1920,
                )
            assertTrue(gmSubCalCoveredRead.headerClear)
            assertFalse(gmSubCalCoveredRead.grandConcertHeaderMatched)
            assertFalse(com.steve1316.uma_android_automation.bot.provesScenario(gc, gmSubCalCoveredRead))
            assertEquals(
                ReEnteredScenarioDecision.StopUnproven,
                evaluateReEnteredCareerScenario(gc, gmSubCalCoveredRead, gmSubCalCoveredRead, { true }, inconclusiveBefore = 0),
            )
            assertEquals(
                RaceDayScenarioDecision.LeaveUnconfirmed,
                evaluateRaceDayCareerScenario(gc, gmSubCalCoveredRead, gmSubCalCoveredRead),
            )

            // Real Grand Concert turn-1 capture (before Performance Points panel / Hype gauge unlock) matches
            // grandConcertTopHeaderPresent and proves Grand Concert via readScenarioScreenFromProbes.
            val gcTurn1 = loadPng("fixtures/grandconcert/career_main_turn1.png")
            val gcTurn1Sampler = com.steve1316.uma_android_automation.utils.SparkPixelSampler { x, y -> gcTurn1.getRGB(x, y) }
            val gcTurn1Read =
                com.steve1316.uma_android_automation.bot.readScenarioScreenFromProbes(
                    matchedButtons = setOf(gc),
                    sampler = gcTurn1Sampler,
                    width = gcTurn1.width,
                    height = gcTurn1.height,
                )
            assertTrue(gcTurn1Read.grandConcertHeaderMatched)
            assertTrue(com.steve1316.uma_android_automation.bot.provesScenario(gc, gcTurn1Read))
            assertEquals(
                ReEnteredScenarioDecision.Play(confirmed = true),
                evaluateReEnteredCareerScenario(gc, gcTurn1Read, gcTurn1Read, { true }, inconclusiveBefore = 0),
            )
        }

        @Test
        fun `unconfirmed play after a foreign scenario hit stays unlatched so later turns recheck`() {
            val mixed = ScenarioScreenRead(setOf(gm, tb))
            val gmOnly = ScenarioScreenRead(setOf(gm))
            val tbDecision = evaluateReEnteredCareerScenario(tb, mixed, gmOnly, { true }, inconclusiveBefore = 0)
            assertEquals(ReEnteredScenarioDecision.Play(confirmed = false), tbDecision)
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldLatchCareerScenarioChecked(tbDecision, tb, mixed, gmOnly),
                "unconfirmed play with a foreign hit must not latch bCareerScenarioChecked",
            )

            val twoForeign = ScenarioScreenRead(setOf(gc, tb))
            val uraAmbiguous = evaluateReEnteredCareerScenario(ura, twoForeign, twoForeign, { true }, inconclusiveBefore = 0)
            assertEquals(ReEnteredScenarioDecision.Play(confirmed = false), uraAmbiguous)
            assertFalse(
                com.steve1316.uma_android_automation.bot.shouldLatchCareerScenarioChecked(uraAmbiguous, ura, twoForeign, twoForeign),
                "ambiguous two-foreign URA pass must recheck on the next turn",
            )

            val cleanUra = ScenarioScreenRead(emptySet())
            val uraClean = evaluateReEnteredCareerScenario(ura, cleanUra, cleanUra, { true }, inconclusiveBefore = 0)
            assertEquals(ReEnteredScenarioDecision.Play(confirmed = false), uraClean)
            assertTrue(
                com.steve1316.uma_android_automation.bot.shouldLatchCareerScenarioChecked(uraClean, ura, cleanUra, cleanUra),
                "clean URA pass with no foreign hit latches checked",
            )

            val confirmedTb = ScenarioScreenRead(setOf(tb))
            assertTrue(
                com.steve1316.uma_android_automation.bot.shouldLatchCareerScenarioChecked(
                    ReEnteredScenarioDecision.Play(confirmed = true),
                    tb,
                    confirmedTb,
                    ScenarioScreenRead(emptySet()),
                ),
            )

            val campaignSrc = source("android/app/src/main/java/com/steve1316/uma_android_automation/bot/Campaign.kt")
            assertTrue(campaignSrc.contains("bCareerScenarioChecked = shouldLatchCareerScenarioChecked(decision, game.scenario, first, second)"))
            val probeFn = campaignSrc.substringAfter("internal fun readScenarioScreenFromProbes(").substringBefore("internal fun needsSecondMainScenarioLook(")
            val gmFallback = probeFn.substringAfter("val grandmastersHeader =").substringBefore("val scenarios =")
            assertTrue(
                gmFallback.contains("!grandConcertHeader &&") && gmFallback.contains("grandmastersCareerScreenMarkersPresent("),
                "readScenarioScreenFromProbes must gate grandmastersCareerScreenMarkersPresent on !grandConcertHeader",
            )
        }
    }

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            if (File(dir, relative).isFile) return File(dir, relative).readText().replace("\r\n", "\n")
            dir = dir?.parentFile
        }
        throw AssertionError("$relative not found from the test working directory")
    }
}
