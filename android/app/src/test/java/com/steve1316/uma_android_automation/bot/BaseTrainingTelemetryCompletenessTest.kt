package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.types.StatName
import com.steve1316.uma_android_automation.utils.CustomImageUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Base-training telemetry completeness.
 *
 * The canonical five-facility contest (P01/P02) already records the picked training's failure chance and stat gains.
 * Four rare forced/fallback TRAIN paths did not: P03 FORCED_DEFAULT and P04 UNFORCED_DEFAULT recorded the facility but
 * no evidence, P05 pre-summer forced Wit recorded no TrainingSelection at all, and P06 forced Finale Wit recorded
 * selected=null then trained Wit. All four now attach same-turn analysis evidence through one pure helper, with no
 * schema change and no runtime behavior change. The pure helper is exercised behaviorally; the forced/fallback wiring
 * (which needs a live Game to run) is pinned with source guards.
 */
@DisplayName("Base-training telemetry completeness")
class BaseTrainingTelemetryCompletenessTest {
    private fun option(name: StatName, fail: Int, gains: Map<StatName, Int>): Training.TrainingOption =
        Training.TrainingOption(name = name, statGains = gains, failureChance = fail, relationshipBars = arrayListOf(), numRainbow = 0)

    @Nested
    @DisplayName("selectedTrainingEvidence helper")
    inner class HelperBehavior {
        @Test
        fun `trainingMap takes precedence over skippedTrainingMap`() {
            val primary = mapOf(StatName.WIT to option(StatName.WIT, 3, mapOf(StatName.WIT to 12)))
            val skipped = mapOf(StatName.WIT to option(StatName.WIT, 40, mapOf(StatName.WIT to 99)))
            val ev = Training.selectedTrainingEvidence(primary, skipped, StatName.WIT)
            assertEquals(3, ev.pickedFailureChance)
            assertEquals(mapOf(StatName.WIT to 12), ev.pickedStatGains)
        }

        @Test
        fun `skippedTrainingMap is used when the primary map lacks the facility`() {
            val skipped = mapOf(StatName.WIT to option(StatName.WIT, 25, mapOf(StatName.WIT to 8)))
            val ev = Training.selectedTrainingEvidence(emptyMap(), skipped, StatName.WIT)
            assertEquals(25, ev.pickedFailureChance)
            assertEquals(mapOf(StatName.WIT to 8), ev.pickedStatGains)
        }

        @Test
        fun `a negative failure chance maps to null (OCR did not measure it)`() {
            val primary = mapOf(StatName.SPEED to option(StatName.SPEED, -1, mapOf(StatName.SPEED to 15)))
            val ev = Training.selectedTrainingEvidence(primary, emptyMap(), StatName.SPEED)
            assertNull(ev.pickedFailureChance)
            assertEquals(mapOf(StatName.SPEED to 15), ev.pickedStatGains, "gains stay even when the failure chance is unmeasured")
        }

        @Test
        fun `a nonnegative failure chance is preserved, including zero`() {
            val primary = mapOf(StatName.GUTS to option(StatName.GUTS, 0, mapOf(StatName.GUTS to 5)))
            assertEquals(0, Training.selectedTrainingEvidence(primary, emptyMap(), StatName.GUTS).pickedFailureChance)
        }

        @Test
        fun `stat gains are preserved exactly`() {
            val gains = mapOf(StatName.POWER to 10, StatName.STAMINA to 4)
            val primary = mapOf(StatName.POWER to option(StatName.POWER, 7, gains))
            assertEquals(gains, Training.selectedTrainingEvidence(primary, emptyMap(), StatName.POWER).pickedStatGains)
        }

        @Test
        fun `a missing facility returns null gains and null failChance`() {
            val ev = Training.selectedTrainingEvidence(emptyMap(), emptyMap(), StatName.WIT)
            assertNull(ev.pickedFailureChance)
            assertNull(ev.pickedStatGains)
        }

        @Test
        fun `a null stat returns null gains and null failChance`() {
            val primary = mapOf(StatName.WIT to option(StatName.WIT, 3, mapOf(StatName.WIT to 12)))
            val ev = Training.selectedTrainingEvidence(primary, emptyMap(), null)
            assertNull(ev.pickedFailureChance)
            assertNull(ev.pickedStatGains)
        }

        @Test
        fun `the helper mutates neither input map`() {
            val primary = mapOf(StatName.WIT to option(StatName.WIT, 3, mapOf(StatName.WIT to 12)))
            val skipped = mapOf(StatName.SPEED to option(StatName.SPEED, 20, mapOf(StatName.SPEED to 9)))
            Training.selectedTrainingEvidence(primary, skipped, StatName.WIT)
            assertEquals(setOf(StatName.WIT), primary.keys)
            assertEquals(setOf(StatName.SPEED), skipped.keys)
        }
    }

    @Nested
    @DisplayName("forced/fallback wiring (source guard)")
    inner class ForcedFallbackWiring {
        private val training by lazy { sourceFile("bot/Training.kt").readText().replace("\r\n", "\n") }

        private fun window(fromAnchor: String, toAnchor: String): String {
            val start = training.indexOf(fromAnchor)
            require(start >= 0) { "missing anchor: $fromAnchor" }
            val end = training.indexOf(toAnchor, start)
            require(end > start) { "missing anchor: $toAnchor" }
            return training.substring(start, end)
        }

        // Body of handleTrainingWithOutcome only, so the P05 windows and indices below cannot be satisfied by the
        // identically named trainingMap.isEmpty() check that lives in another function earlier in the file.
        private val handleBody by lazy {
            val start = training.indexOf("fun handleTrainingWithOutcome(")
            require(start >= 0) { "missing handleTrainingWithOutcome" }
            val end = training.indexOf("fun executeTraining(trainingSelected: StatName?)", start)
            require(end > start) { "missing executeTraining declaration after handleTrainingWithOutcome" }
            training.substring(start, end)
        }

        @Test
        fun `P03 FORCED_DEFAULT attaches same-turn evidence without altering source or reason`() {
            assertTrue(training.contains("val defaultEvidence = selectedTrainingEvidence(trainingMap, skippedTrainingMap, defaulted)"))
            val call = window("val defaultEvidence = selectedTrainingEvidence", "return defaulted")
            assertTrue(call.contains("source = SelectionSource.FORCED_DEFAULT"), "source preserved")
            assertTrue(call.contains("reason = \"analysis produced no scored entries; forced first non-blacklisted training\""), "reason preserved")
            assertTrue(call.contains("runnerUps = buildTracerRunnerUps("), "existing runner-up semantics preserved (a contest ran)")
            assertTrue(call.contains("pickedFailureChance = defaultEvidence.pickedFailureChance"), "picked failChance now attached")
            assertTrue(call.contains("pickedStatGains = defaultEvidence.pickedStatGains"), "picked gains now attached")
        }

        @Test
        fun `P04 UNFORCED_DEFAULT attaches same-turn evidence without altering source or reason`() {
            assertTrue(training.contains("val unforcedEvidence = selectedTrainingEvidence(trainingMap, skippedTrainingMap, unforced)"))
            val call = window("val unforcedEvidence = selectedTrainingEvidence", "return unforced")
            assertTrue(call.contains("source = SelectionSource.UNFORCED_DEFAULT"), "source preserved")
            assertTrue(call.contains("runnerUps = buildTracerRunnerUps("), "existing runner-up semantics preserved")
            assertTrue(call.contains("pickedFailureChance = unforcedEvidence.pickedFailureChance"), "picked failChance now attached")
            assertTrue(call.contains("pickedStatGains = unforcedEvidence.pickedStatGains"), "picked gains now attached")
        }

        @Test
        fun `exactly one recordTrainingSelection remains at each of P01-P04 and one new event at P05 and P06`() {
            // 4 in recommendTraining (P01 ANALYSIS, P02 FORCED_FROM_SKIPPED, P03, P04) + 2 new (P05 forceStat, P06 Finale Wit)
            // + the goal-floor rest in recommendTraining, which records selected=null before the turn rests.
            assertEquals(7, Regex("recordTrainingSelection\\(").findAll(training).count(), "no duplicate events introduced")
        }

        @Test
        fun `P05 forceStat records the committed pick only after executeTraining succeeds`() {
            // The committed branch is the else of trainingMap.isEmpty(): the only path that actually trains.
            val branchStart = handleBody.indexOf("Now select the training option with the highest weight.")
            val execute = handleBody.indexOf("executeTraining(trainingSelected)")
            assertTrue(branchStart in 0 until execute, "the committed branch precedes executeTraining")
            val preExecute = handleBody.substring(branchStart, execute)
            assertTrue(preExecute.contains("selectedTrainingEvidence(trainingMap, skippedTrainingMap, forceStat)"), "evidence is snapshotted before clearAnalysisCache runs")
            assertFalse(preExecute.contains("tracer.recordTrainingSelection("), "forced selection must not be recorded before executeTraining succeeds")

            val afterExecute = handleBody.substring(execute)
            val onExecuted = afterExecute.substringAfter("onExecuted = {").substringBefore("if (executionOutcome.turnAdvanced)")
            assertTrue(onExecuted.contains("tracer.recordTrainingSelection("), "the committed forced pick is recorded only inside onExecuted")
            assertTrue(onExecuted.contains("selected = forceStat"), "selected is the forced facility")
            assertTrue(onExecuted.contains("source = SelectionSource.FORCED_DEFAULT"), "reuses the existing forced/default source")
            assertTrue(onExecuted.contains("reason = \"forced training override: \$forceStat\""), "factual forced-override reason, not a ranked-analyzer claim")
            assertFalse(onExecuted.contains("runnerUps"), "no fabricated ranked contest for a forced pick")
            assertTrue(onExecuted.contains("gcIncomeLine?.let { MessageLog.i(TAG, it) }"), "Grand Concert point income logs only inside onExecuted")

            val gate = onExecuted.indexOf("if (forceStat != null && forcedEvidence != null) {")
            val record = onExecuted.indexOf("tracer.recordTrainingSelection(")
            assertTrue(gate in 0 until record, "the record is gated by forceStat != null")

            // Whole-function ordering: empty-map decision -> executeTraining -> committed pick record.
            val isEmpty = handleBody.indexOf("if (trainingMap.isEmpty() || goalFloorRestThisTurn) {")
            val recordAbs = handleBody.indexOf("reason = \"forced training override:")
            assertTrue(isEmpty in 0 until execute, "executeTraining follows the empty-map decision")
            assertTrue(execute in 0 until recordAbs, "the committed pick is recorded only after executeTraining succeeds")
        }

        @Test
        fun `failed training click withholds outcome, over-buffer allowance, point income, and clears DecisionTracer pick`() {
            val statsOverBuffer = mutableSetOf<StatName>()
            val tracer = DecisionTracer()
            val runnerUps = listOf(DecisionTracer.TrainingRunnerUp(stat = StatName.STAMINA, rejected = false, reason = "lower score", score = 5.0))
            tracer.recordTrainingSelection(
                selected = StatName.SPEED,
                source = SelectionSource.ANALYSIS,
                reason = "highest weighted score",
                runnerUps = runnerUps,
                pickedFailureChance = 5,
                pickedStatGains = mapOf(StatName.SPEED to 30),
            )

            var incomeLogged = false
            var forcedPickRecorded = false
            val failedOutcome =
                Training.finalizeTrainingExecution(
                    trainingSelected = StatName.SPEED,
                    execute = {
                        Training.executeTrainingClick(
                            clickButton = { false },
                            onClicked = {
                                Training.commitOverBufferRainbowAllowance(
                                    trainingSelected = StatName.SPEED,
                                    numRainbow = 2,
                                    currentStat = 1150,
                                    statGain = 30,
                                    effectiveStatCap = 1100,
                                    statsTrainedOverBuffer = statsOverBuffer,
                                )
                            },
                            onFailed = {
                                tracer.markTrainingExecutionFailed(StatName.SPEED)
                            },
                        )
                    },
                    onExecuted = {
                        incomeLogged = true
                        forcedPickRecorded = true
                    },
                )

            assertEquals(TrainingActionOutcome(selectedTraining = null, turnAdvanced = false), failedOutcome)
            assertTrue(statsOverBuffer.isEmpty(), "failed training click must not consume the one-time over-buffer rainbow allowance")
            assertFalse(incomeLogged, "failed training click must not emit Grand Concert point income")
            assertFalse(forcedPickRecorded, "failed training click must not record a committed forceStat selection")
            val clearedSelection = tracer.lastTrainingSelection()!!
            assertEquals(null, clearedSelection.selected, "failed training click must clear selected on DecisionTracer")
            assertEquals(null, clearedSelection.pickedFailureChance)
            assertEquals(null, clearedSelection.pickedStatGains)
            assertEquals(runnerUps, clearedSelection.runnerUps, "runner-up evidence stays intact when clearing a failed execution")
            assertTrue(clearedSelection.reason.contains("execution failed"), clearedSelection.reason)

            // When the click succeeds, every post-execution side effect commits once.
            val succeededOutcome =
                Training.finalizeTrainingExecution(
                    trainingSelected = StatName.SPEED,
                    execute = {
                        Training.executeTrainingClick(
                            clickButton = { true },
                            onClicked = {
                                Training.commitOverBufferRainbowAllowance(
                                    trainingSelected = StatName.SPEED,
                                    numRainbow = 2,
                                    currentStat = 1150,
                                    statGain = 30,
                                    effectiveStatCap = 1100,
                                    statsTrainedOverBuffer = statsOverBuffer,
                                )
                            },
                        )
                    },
                    onExecuted = {
                        incomeLogged = true
                        forcedPickRecorded = true
                    },
                )
            assertEquals(TrainingActionOutcome(selectedTraining = StatName.SPEED, turnAdvanced = true), succeededOutcome)
            assertEquals(setOf(StatName.SPEED), statsOverBuffer)
            assertTrue(incomeLogged)
            assertTrue(forcedPickRecorded)
        }

        @Test
        fun `rejected scheduled-race warning OK aborts training commit and forced Finale Wit picks scenario button`() {
            val statsOverBuffer = mutableSetOf<StatName>()
            var clearedUnmoved = false
            var onTrainingExecutedCalled = false
            var failureWasWarningOk: Boolean? = null

            val rejectedWarning =
                Training.executeTrainingWithWarningDismissal(
                    clickButton = { true },
                    waitForWarningDialog = {},
                    checkStopBeforeWarning = {},
                    warningOkVisible = { true },
                    clickWarningOk = { false },
                    waitForLoading = {},
                    onCommitted = {
                        Training.commitOverBufferRainbowAllowance(
                            trainingSelected = StatName.SPEED,
                            numRainbow = 2,
                            currentStat = 1150,
                            statGain = 30,
                            effectiveStatCap = 1100,
                            statsTrainedOverBuffer = statsOverBuffer,
                        )
                        clearedUnmoved = true
                        onTrainingExecutedCalled = true
                    },
                    onFailed = { warningOkFailed -> failureWasWarningOk = warningOkFailed },
                )
            assertFalse(rejectedWarning, "rejected warning OK must return false")
            assertEquals(true, failureWasWarningOk)
            assertTrue(statsOverBuffer.isEmpty(), "rejected warning OK must not consume over-buffer rainbow allowance")
            assertFalse(clearedUnmoved, "rejected warning OK must not clear unmovedEnergyRecoveries")
            assertFalse(onTrainingExecutedCalled, "rejected warning OK must not invoke onTrainingExecuted")

            // When no warning dialog appears, training commits normally.
            val cleanTraining =
                Training.executeTrainingWithWarningDismissal(
                    clickButton = { true },
                    waitForWarningDialog = {},
                    checkStopBeforeWarning = {},
                    warningOkVisible = { false },
                    clickWarningOk = { throw AssertionError("clickWarningOk must not run when no warning is visible") },
                    waitForLoading = {},
                    onCommitted = { onTrainingExecutedCalled = true },
                )
            assertTrue(cleanTraining)
            assertTrue(onTrainingExecutedCalled)

            // Forced Finale Wit uses Grand Concert's Wit button in Grand Concert and standard Wit elsewhere.
            assertEquals(
                com.steve1316.uma_android_automation.components.ButtonTrainingWitGrandConcert,
                Training.forcedFinaleWitButton("Grand Live"),
            )
            assertEquals(
                com.steve1316.uma_android_automation.components.ButtonTrainingWit,
                Training.forcedFinaleWitButton("URA Finale"),
            )
        }

        @Test
        fun `the forceStat selection branch no longer records a TrainingSelection before the empty-map decision`() {
            // Pre-repair bug guard: a record here mislabels an empty-map forced-Wit rest as a training.
            val branchStart = handleBody.indexOf("forceStat override active")
            val isEmpty = handleBody.indexOf("if (trainingMap.isEmpty() || goalFloorRestThisTurn) {")
            assertTrue(branchStart in 0 until isEmpty, "the forceStat selection branch precedes the empty-map decision")
            assertFalse(
                handleBody.substring(branchStart, isEmpty).contains("recordTrainingSelection"),
                "no selection is recorded before trainingMap.isEmpty() is known",
            )
        }

        @Test
        fun `the empty-map recovery region emits no forced-override TrainingSelection`() {
            // Forced Finale Wit (P06) may record on its successful tap, but a pre-summer forced Wit that falls
            // through to recoverEnergy() must not, so the P05 forced-override reason is absent from this block.
            val isEmpty = handleBody.indexOf("if (trainingMap.isEmpty() || goalFloorRestThisTurn) {")
            val commit = handleBody.indexOf("Now select the training option with the highest weight.")
            assertTrue(isEmpty in 0 until commit, "the empty-map block precedes the committed branch")
            assertFalse(
                handleBody.substring(isEmpty, commit).contains("forced training override:"),
                "the empty-map/recovery path records no forced override",
            )
        }

        @Test
        fun `exactly one forced-override reason exists after relocation`() {
            assertEquals(1, Regex("forced training override:").findAll(training).count(), "the P05 record was moved, not duplicated")
        }

        @Test
        fun `P06 forced Finale Wit records a late authoritative WIT selection only on the successful-tap branch`() {
            // Window runs from the success log to the recovery-branch log, so a record inside it is on the success path only.
            val p06 = window("Successfully forced Wit training during the Finale", "Could not find Wit training button")
            assertTrue(p06.contains("tracer.recordTrainingSelection("), "the successful forced Wit tap now records a TrainingSelection")
            assertTrue(p06.contains("selected = StatName.WIT"), "selected is WIT")
            assertTrue(p06.contains("source = SelectionSource.FORCED_DEFAULT"), "reuses the forced/default source")
            assertTrue(p06.contains("reason = \"forced Wit training during Finale\""), "reason explicitly identifies the forced Finale path")
            assertTrue(p06.contains("selectedTrainingEvidence(trainingMap, skippedTrainingMap, StatName.WIT)"), "evidence comes from the same-turn helper")
            assertFalse(p06.contains("runnerUps"), "no fabricated ranked contest for a forced pick")
        }

        @Test
        fun `neither empty-map recover-energy fallback records a training selection`() {
            // Spans the failed forced-Wit tap and both recover-energy fallbacks, up to (not including) the
            // non-empty commit branch. P06 sits above this window; the committed P05 sits below it, so a rest
            // is never mislabeled as a training.
            val recovery = window("Could not find Wit training button", "Now select the training option with the highest weight.")
            assertFalse(recovery.contains("recordTrainingSelection"), "the recover-energy fallbacks record no training selection")
        }
    }

    @Nested
    @DisplayName("trainingCandidateEvidence converter")
    inner class CandidateEvidenceConverter {
        @Test
        fun `copies the already-computed scalar evidence off the option`() {
            val option =
                Training.TrainingOption(
                    name = StatName.SPEED,
                    statGains = mapOf(StatName.SPEED to 12),
                    failureChance = 6,
                    relationshipBars = arrayListOf(),
                    numRainbow = 2,
                    numSpiritGaugesCanFill = 1,
                    numSpiritGaugesReadyToBurst = 3,
                    numSkillHints = 4,
                    trainingLevel = 5,
                )
            val ev = Training.trainingCandidateEvidence(option)
            assertEquals(2, ev.numRainbow)
            assertEquals(4, ev.numSkillHints)
            assertEquals(5, ev.trainingLevel)
            // Spirit gauges are carried raw; the serializer, not the converter, gates them on Unity Cup.
            assertEquals(1, ev.numSpiritGaugesCanFill)
            assertEquals(3, ev.numSpiritGaugesReadyToBurst)
        }

        @Test
        fun `an unread training level stays null`() {
            val option = Training.TrainingOption(name = StatName.WIT, statGains = emptyMap(), failureChance = 0, relationshipBars = arrayListOf(), numRainbow = 0, trainingLevel = null)
            assertNull(Training.trainingCandidateEvidence(option).trainingLevel)
        }

        @Test
        fun `reduces relationship bars to the scorer-relevant fields`() {
            val bars = arrayListOf(CustomImageUtils.BarFillResult(statName = StatName.SPEED, fillPercent = 62.5, filledSegments = 3, dominantColor = "green"))
            val option = Training.TrainingOption(name = StatName.SPEED, statGains = emptyMap(), failureChance = 0, relationshipBars = bars, numRainbow = 0)
            val out = Training.trainingCandidateEvidence(option).relationshipBars
            assertEquals(1, out.size)
            assertEquals(62.5, out[0].fillPercent)
            assertEquals(3, out[0].filledSegments)
            assertEquals("green", out[0].dominantColor)
            // No stat block -> not a trainer support, and no fabricated trainer identity.
            assertFalse(out[0].isSupport)
            assertNull(out[0].trainerName)
        }

        @Test
        fun `drops an unreadable (null) performance-gain value rather than emitting zero`() {
            val option =
                Training.TrainingOption(
                    name = StatName.SPEED,
                    statGains = emptyMap(),
                    failureChance = 0,
                    relationshipBars = arrayListOf(),
                    numRainbow = 0,
                    performanceGains = mapOf(PerformancePointType.DANCE to 4, PerformancePointType.VOCAL to null),
                )
            val gains = Training.trainingCandidateEvidence(option).performanceGains
            assertEquals(mapOf("Dance" to 4), gains, "a null (unreadable) type value is omitted, not zero-filled")
        }
    }

    @Nested
    @DisplayName("architecture freeze (source guard)")
    inner class ArchitectureFreeze {
        private val training by lazy { sourceFile("bot/Training.kt").readText().replace("\r\n", "\n") }
        private val decisionTrace by lazy { sourceFile("bot/DecisionTrace.kt").readText().replace("\r\n", "\n") }

        @Test
        fun `DecisionTrace SCHEMA_VERSION is unchanged`() {
            assertTrue(decisionTrace.contains("const val SCHEMA_VERSION: Int = 1"), "no schema version bump")
        }

        @Test
        fun `the final TrainingSelection stays authoritative via lastOrNull in both builders`() {
            assertEquals(
                2,
                Regex("filterIsInstance<DecisionTracer\\.DecisionEvent\\.TrainingSelection>\\(\\)\\.lastOrNull\\(\\)").findAll(decisionTrace).count(),
                "buildSelected and buildCandidates both take the last TrainingSelection, so a late forced event wins",
            )
        }

        @Test
        fun `picked evidence still serializes onto the selected candidate as failChance and gains`() {
            assertTrue(decisionTrace.contains("event.pickedFailureChance?.let { put(\"failChance\", it) }"))
            assertTrue(decisionTrace.contains("event.pickedStatGains?.let { put(\"gains\", statGains(it)) }"))
        }

        @Test
        fun `P01 ANALYSIS and P02 FORCED_FROM_SKIPPED remain complete`() {
            assertTrue(training.contains("pickedFailureChance = best.failureChance.takeIf { it >= 0 }"), "P01 still carries evidence")
            assertTrue(training.contains("pickedStatGains = best.statGains"), "P01 still carries gains")
            assertTrue(training.contains("pickedFailureChance = pick.failureChance.takeIf { it >= 0 }"), "P02 still carries evidence")
            assertTrue(training.contains("pickedStatGains = pick.statGains"), "P02 still carries gains")
        }

        @Test
        fun `the evidence helper stays pure over its argument maps (no OCR, tap, wait, or map mutation in its body)`() {
            val start = training.indexOf("internal fun selectedTrainingEvidence(")
            assertTrue(start >= 0)
            val body = training.substring(start, training.indexOf("\n        }\n", start) + 1)
            for (forbidden in listOf("getSourceBitmap", ".tap(", ".tapCanonical(", "game.wait", ".clear()", ".put(", "recommendTraining")) {
                assertFalse(body.contains(forbidden), "helper must not $forbidden")
            }
        }

        @Test
        fun `warning closure check, allowance snapshot lookup, and DecisionTracer retry suppression handle failed clicks and Trackblazer item exits`() {
            // 1. Warning OK clicked but warning stays open -> fails without committing, and purchase/unreadable banner titles fail closed without clicking OK or committing.
            assertFalse(Training.isSafeTrainingWarningDialogTitle("Purchase Carats"))
            assertFalse(Training.isSafeTrainingWarningDialogTitle("Purchase Alarm Clock"))
            assertFalse(Training.isSafeTrainingWarningDialogTitle("Age Confirmation"))
            assertFalse(Training.isSafeTrainingWarningDialogTitle(null, bannerVisible = true))
            assertTrue(Training.isSafeTrainingWarningDialogTitle(null, bannerVisible = false))
            assertTrue(Training.isSafeTrainingWarningDialogTitle("Scheduled Race"))

            var unsafeWarningClickedOk = false
            var unsafeWarningCommitted = false
            var unsafeWarningFailed: Boolean? = null
            val unsafeResult =
                Training.executeTrainingWithWarningDismissal(
                    clickButton = { true },
                    waitForWarningDialog = {},
                    checkStopBeforeWarning = {},
                    warningOkVisible = { true },
                    isSafeWarningDialog = { Training.isSafeTrainingWarningDialogTitle("Purchase Alarm Clock", bannerVisible = true) },
                    clickWarningOk = {
                        unsafeWarningClickedOk = true
                        true
                    },
                    waitAfterWarningOk = {},
                    isWarningStillOpen = { false },
                    waitForLoading = {},
                    onCommitted = { unsafeWarningCommitted = true },
                    onFailed = { unsafeWarningFailed = it },
                )
            assertFalse(unsafeResult, "unsafe purchase dialog must return false")
            assertFalse(unsafeWarningClickedOk, "unsafe purchase dialog must never click OK")
            assertFalse(unsafeWarningCommitted, "unsafe purchase dialog must never commit the training")
            assertEquals(true, unsafeWarningFailed)

            var committedOnStuckWarning = false
            var warningFailedFlag: Boolean? = null
            val stuckWarning =
                Training.executeTrainingWithWarningDismissal(
                    clickButton = { true },
                    waitForWarningDialog = {},
                    checkStopBeforeWarning = {},
                    warningOkVisible = { true },
                    clickWarningOk = { true },
                    waitAfterWarningOk = {},
                    isWarningStillOpen = { true },
                    waitForLoading = {},
                    onCommitted = { committedOnStuckWarning = true },
                    onFailed = { warningFailedFlag = it },
                )
            assertFalse(stuckWarning)
            assertFalse(committedOnStuckWarning)
            assertEquals(true, warningFailedFlag)

            // 2. Allowance lookup resolves qualifying trainings from skippedTrainingMap and post-clear snapshot.
            val skippedWit =
                Training.TrainingOption(
                    name = StatName.WIT,
                    statGains = mapOf(StatName.WIT to 25),
                    failureChance = 0,
                    relationshipBars = arrayListOf(),
                    numRainbow = 2,
                )
            val snapSpeed = skippedWit.copy(name = StatName.SPEED, statGains = mapOf(StatName.SPEED to 35))
            assertEquals(
                skippedWit,
                Training.lookupTrainingForAllowance(
                    selected = StatName.WIT,
                    trainingMap = emptyMap(),
                    skippedTrainingMap = mapOf(StatName.WIT to skippedWit),
                    lastSnapshot = emptyMap(),
                ),
            )
            assertEquals(
                snapSpeed,
                Training.lookupTrainingForAllowance(
                    selected = StatName.SPEED,
                    trainingMap = emptyMap(),
                    skippedTrainingMap = emptyMap(),
                    lastSnapshot = mapOf(StatName.SPEED to snapSpeed),
                ),
            )

            // 3. DecisionTracer suppresses unexecuted emit after failed click or Trackblazer item-dialog abort and allows same-day retry.
            val emitted = mutableListOf<TurnEvidence>()
            val tracer = DecisionTracer(humanReportEnabled = false).apply {
                traceSink = { emitted.add(it) }
            }
            val date = com.steve1316.uma_android_automation.types.GameDate(day = 25)
            val trainee = com.steve1316.uma_android_automation.types.Trainee()
            tracer.startTurn(date, trainee)
            tracer.recordTrainingSelection(StatName.SPEED, SelectionSource.ANALYSIS, "best score")
            tracer.markTrainingExecutionFailed(StatName.SPEED)
            assertEquals(null, tracer.lastTrainingSelection()?.selected)
            tracer.emit()
            assertTrue(emitted.isEmpty(), "failed training click must not emit an unexecuted trace")
            assertFalse(tracer.hasEmitted, "hasEmitted must stay false so a same-day retry can emit")

            // Trackblazer item-dialog early exit also suppresses emit without setting hasEmitted.
            tracer.recordTrainingSelection(StatName.POWER, SelectionSource.ANALYSIS, "item exit")
            tracer.markTrainingAbortedForRetry(StatName.POWER, "item dialog stayed open")
            tracer.emit()
            assertTrue(emitted.isEmpty(), "Trackblazer item-dialog exit must not emit an unexecuted trace")
            assertFalse(tracer.hasEmitted)

            // Successful same-day retry emits cleanly once.
            tracer.recordTrainingSelection(StatName.STAMINA, SelectionSource.ANALYSIS, "retry succeeded")
            tracer.emit()
            assertEquals(1, emitted.size)
            assertTrue(tracer.hasEmitted)
            assertEquals(StatName.STAMINA, emitted.single().events.filterIsInstance<DecisionTracer.DecisionEvent.TrainingSelection>().last().selected)

            // 4. Verify Trackblazer only clears firstTrainingCheck after confirmed recovery, never before ButtonBack.
            val tbSrc = sourceFile("bot/campaigns/Trackblazer.kt").readText().replace("\r\n", "\n")
            val recoveryBack1 = tbSrc.substringAfter("private fun recoverInsteadOfTraining(").substringBefore("override fun onScheduledRacePrepScreen()")
            assertFalse(
                recoveryBack1.substringBefore("ButtonBack.click").contains("training.firstTrainingCheck = false"),
                "Trackblazer must not clear firstTrainingCheck before ButtonBack and confirmed recovery",
            )
            assertTrue(recoveryBack1.contains("if (!ButtonBack.click(game.imageUtils)) return false"))
            assertTrue(tbSrc.contains("decisionTracer?.markTrainingAbortedForRetry(trainingSelected"))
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
