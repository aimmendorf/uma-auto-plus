package com.steve1316.uma_android_automation.bot

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Correlation lifecycle for the launch-transaction id: the handoff that lets a lineage read taken
 * on the Legacy Select screen (during launch navigation, before the new career attaches) be joined
 * to the career it belongs to - and, critically, NOT to the previous career.
 *
 * The hazard these pin is the between-run off-by-one: [CareerFinalizeGate.context] and
 * [SparkRerollGate.transaction] both still describe the PREVIOUS career while the next launch is
 * being navigated, so a lineage read must never borrow either one. The lineage capture reads
 * [LaunchTransactionGate.pending] (minted for THIS launch), and the new career adopts it as
 * [LaunchTransactionGate.active] only when it actually attaches.
 */
@DisplayName("Launch-transaction correlation lifecycle")
class LaunchTransactionGateTest {
    @BeforeEach
    @AfterEach
    fun isolate() {
        LaunchTransactionGate.reset()
        CareerFinalizeGate.reset()
    }

    private fun deterministicProcess(nonce: String = "proc") = LaunchTransactionGate.initProcess(nonce)

    @Nested
    @DisplayName("minting and adoption")
    inner class MintAdopt {
        @Test
        fun `a cold launch mints a pending id that the attaching career adopts as active`() {
            deterministicProcess()
            assertNull(LaunchTransactionGate.pending)
            assertNull(LaunchTransactionGate.active)

            val pending = LaunchTransactionGate.beginLaunch(nowMs = 1_000L)
            assertNotNull(pending.id)
            assertEquals(pending, LaunchTransactionGate.pending, "the lineage capture reads exactly this pending id")
            assertNull(LaunchTransactionGate.active, "no career has attached yet")

            val adopted = LaunchTransactionGate.adopt(nowMs = 2_000L)
            assertEquals(pending.id, adopted.id, "the career adopts the id the launch minted")
            assertEquals(adopted, LaunchTransactionGate.active)
            assertNull(LaunchTransactionGate.pending, "adoption clears pending so no later career can re-adopt it")
        }

        @Test
        fun `adoption without a pending id mints a fresh active id - a resumed career or a mid-career restart`() {
            deterministicProcess()
            val adopted = LaunchTransactionGate.adopt(nowMs = 5_000L)
            assertNotNull(adopted.id)
            assertEquals(adopted, LaunchTransactionGate.active)
            assertNull(LaunchTransactionGate.pending)
        }

        @Test
        fun `a next launch adopts its own pending id, never the previous career's`() {
            deterministicProcess()
            // Career 1.
            LaunchTransactionGate.beginLaunch(nowMs = 1L)
            val firstActive = LaunchTransactionGate.adopt(nowMs = 2L)
            // Career 2 (between-run launch).
            val secondPending = LaunchTransactionGate.beginLaunch(nowMs = 3L)
            assertNotEquals(firstActive.id, secondPending.id, "the between-run launch must not reuse the previous run's id")
            // While career 2 is being navigated, active still holds career 1's id until attach.
            assertEquals(firstActive.id, LaunchTransactionGate.active?.id)
            val secondActive = LaunchTransactionGate.adopt(nowMs = 4L)
            assertEquals(secondPending.id, secondActive.id)
            assertNotEquals(firstActive.id, secondActive.id)
        }
    }

    @Nested
    @DisplayName("retry and staleness safety")
    inner class Safety {
        @Test
        fun `a capture retried within one launch pass keeps a single pending id`() {
            deterministicProcess()
            val minted = LaunchTransactionGate.beginLaunch(nowMs = 1L)
            // The lineage capture reads pending; a transient read failure that re-reads it must see
            // the same id (reading never mints).
            val firstRead = LaunchTransactionGate.pending
            val secondRead = LaunchTransactionGate.pending
            assertEquals(minted.id, firstRead?.id)
            assertEquals(minted.id, secondRead?.id)
        }

        @Test
        fun `an un-adopted pending from an abandoned launch is discarded by the next launch`() {
            deterministicProcess()
            val abandoned = LaunchTransactionGate.beginLaunch(nowMs = 1L)
            // The launch never attached a career (aborted navigation). The next launch mints anew.
            val fresh = LaunchTransactionGate.beginLaunch(nowMs = 2L)
            assertNotEquals(abandoned.id, fresh.id)
            assertEquals(fresh.id, LaunchTransactionGate.pending?.id)
            // The abandoned id can never become active.
            val adopted = LaunchTransactionGate.adopt(nowMs = 3L)
            assertEquals(fresh.id, adopted.id)
        }

        @Test
        fun `a stale finalize context cannot contaminate the lineage id`() {
            deterministicProcess()
            // The previous career's finalize identity is still installed while the next launch is
            // navigated - exactly the state during between-run lineage capture.
            CareerFinalizeGate.beginCareer(nonce = "prevCareerNonce", queueRun = 1, nowMs = 0L)
            val pending = LaunchTransactionGate.beginLaunch(nowMs = 1L)
            // The lineage id is independent of the finalize context; it never derives from it.
            assertFalse(pending.id.contains("prevCareerNonce"))
            assertNotNull(CareerFinalizeGate.context, "the finalize context legitimately still holds the previous career")
            assertEquals("prevCareerNonce", CareerFinalizeGate.context?.nonce)
        }

        @Test
        fun `every launch in a process gets a distinct id`() {
            deterministicProcess()
            val ids = mutableSetOf<String>()
            repeat(50) {
                ids.add(LaunchTransactionGate.beginLaunch(nowMs = it.toLong()).id)
                LaunchTransactionGate.adopt(nowMs = it.toLong())
            }
            assertEquals(50, ids.size, "no two launches in one process may share an id")
        }

        @Test
        fun `initProcess is idempotent so ids cannot be renumbered mid-process`() {
            LaunchTransactionGate.initProcess("first")
            LaunchTransactionGate.initProcess("second")
            val id = LaunchTransactionGate.beginLaunch(nowMs = 1L).id
            assertTrue(id.startsWith("first-"), "the first process nonce wins; a later call is a no-op")
        }

        @Test
        fun `invalidate drops the active id`() {
            deterministicProcess()
            LaunchTransactionGate.beginLaunch(nowMs = 1L)
            LaunchTransactionGate.adopt(nowMs = 2L)
            assertNotNull(LaunchTransactionGate.active)
            LaunchTransactionGate.invalidate()
            assertNull(LaunchTransactionGate.active)
        }

        @Test
        fun `finalize-only navigation never mints a pending launch and Game start only adopts pending when careerLaunched is true`() {
            deterministicProcess()
            val stalePending = LaunchTransactionGate.beginLaunch(nowMs = 1L)
            val resumed = LaunchTransactionGate.adopt(nowMs = 2L, acceptPending = false)
            assertNotEquals(stalePending.id, resumed.id, "resumed or hand-started career must not adopt an unrelated pending launch id")
            assertNull(LaunchTransactionGate.pending, "discarded pending id must be cleared")

            // Queue launch mints transaction A and records deck observation under A; a secondary
            // Game.start navigation with preservePendingLaunchTransaction = true must NOT mint B,
            // so Game.start adopts A and its observations remain joined to the career.
            val txA = LaunchTransactionGate.beginLaunch(nowMs = 10L)
            com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldBeginLaunchTransaction(
                resumeInProgressCareer = false,
                finalizeToHome = false,
                preservePendingLaunchTransaction = true,
            ).let { shouldMint ->
                assertFalse(shouldMint, "secondary navigation after an already-launched career must preserve pending transaction A")
                if (shouldMint) LaunchTransactionGate.beginLaunch(nowMs = 11L)
            }
            assertTrue(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldBeginLaunchTransaction(
                    resumeInProgressCareer = false,
                    finalizeToHome = false,
                    preservePendingLaunchTransaction = false,
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldBeginLaunchTransaction(
                    resumeInProgressCareer = true,
                    finalizeToHome = false,
                    preservePendingLaunchTransaction = false,
                ),
            )
            assertFalse(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldBeginLaunchTransaction(
                    resumeInProgressCareer = false,
                    finalizeToHome = true,
                    preservePendingLaunchTransaction = false,
                ),
            )
            val adopted = LaunchTransactionGate.adopt(nowMs = 12L, acceptPending = true)
            assertEquals(txA.id, adopted.id, "Game.start must adopt transaction A instead of an empty replacement transaction")

            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            assertTrue(
                navSrc.contains("if (shouldBeginLaunchTransaction(resumeInProgressCareer, finalizeToHome, preservePendingLaunchTransaction)) {\n            LaunchTransactionGate.beginLaunch("),
                "navigate must gate beginLaunch through shouldBeginLaunchTransaction",
            )
            val gameSrc = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            assertTrue(
                gameSrc.contains("preservePendingLaunchTransaction = careerLaunched,"),
                "Game.start secondary navigation must pass preservePendingLaunchTransaction = careerLaunched",
            )
            assertTrue(
                gameSrc.contains("LaunchTransactionGate.adopt(System.currentTimeMillis(), acceptPending = careerLaunched)"),
                "Game.start must only adopt a pending launch id when careerLaunched is true",
            )
        }

        @Test
        fun `interrupted launch carries pending launch transaction and observed deck into the retry`() {
            deterministicProcess()
            // Attempt 1 minted tx1 and published LaunchDeckObservation under tx1 at Start Career, then failed before Game.start adopted tx1.
            val tx1 = LaunchTransactionGate.beginLaunch(nowMs = 100L)
            val deck =
                LaunchDeckObservation(
                    launchTransactionId = tx1.id,
                    slot = 3,
                    slotReason = null,
                    typeCounts = listOf(2, 0, 1, 1, 2),
                    typeCountsReason = null,
                    borrow = null,
                    borrowReason = null,
                )
            LaunchDeckObservation.latest = deck
            try {
                // Attempt 1 launched a career and left pending tx1 unadopted -> carry launch flag to retry.
                val carryLaunch =
                    com.steve1316.uma_android_automation.StartModule.shouldCarryLaunchToRetry(
                        attemptCareerLaunched = true,
                        hasPendingLaunchTransaction = LaunchTransactionGate.pending != null,
                    )
                assertTrue(carryLaunch, "unadopted launch must carry careerLaunched into the retry")
                assertFalse(
                    com.steve1316.uma_android_automation.StartModule.shouldCarryLaunchToRetry(
                        attemptCareerLaunched = true,
                        hasPendingLaunchTransaction = false,
                    ),
                    "mid-career retry after adoption must not carry careerLaunched",
                )
                assertFalse(
                    com.steve1316.uma_android_automation.StartModule.shouldCarryLaunchToRetry(
                        attemptCareerLaunched = false,
                        hasPendingLaunchTransaction = true,
                    ),
                    "pre-Start-Career failure or resumed career must not carry careerLaunched",
                )

                val unsafeClass = Class.forName("sun.misc.Unsafe")
                val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
                val startModule =
                    unsafeClass.getMethod("allocateInstance", Class::class.java)
                        .invoke(theUnsafe, com.steve1316.uma_android_automation.StartModule::class.java)
                        as com.steve1316.uma_android_automation.StartModule
                val launchedField =
                    com.steve1316.uma_android_automation.StartModule::class.java
                        .getDeclaredField("nextRunCareerLaunched")
                        .apply { isAccessible = true }
                launchedField.setBoolean(startModule, false)

                startModule.rearmRetryLaunchHandoff(
                    launchingPriorRunCreditedNow = false,
                    replacementCareerLaunched = true,
                    phaseCareerPersisted = true,
                    persistPhaseCareerOnLaunch = null,
                    retryCareerLaunched = carryLaunch,
                )
                val retryCareerLaunched = launchedField.getBoolean(startModule)
                assertTrue(retryCareerLaunched, "rearmRetryLaunchHandoff must set nextRunCareerLaunched when retryCareerLaunched is true")

                // Retry passes preservePendingLaunchTransaction = careerLaunched into secondary navigation and adopts tx1.
                assertFalse(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.shouldBeginLaunchTransaction(
                        resumeInProgressCareer = false,
                        finalizeToHome = false,
                        preservePendingLaunchTransaction = retryCareerLaunched,
                    ),
                )
                val adopted = LaunchTransactionGate.adopt(nowMs = 105L, acceptPending = retryCareerLaunched)
                assertEquals(tx1.id, adopted.id, "retry must adopt tx1 rather than minting an unrelated transaction")
                assertEquals(deck, LaunchDeckObservation.forCareer(adopted.id), "observed launch deck must remain joined to adopted tx1")

                val startSrc = sourceFile("StartModule.kt").readText().replace("\r\n", "\n")
                val gameSrc = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
                assertTrue(
                    gameSrc.contains("var careerLaunchedInRun: Boolean = careerLaunched"),
                    "Game must track careerLaunchedInRun without mutating careerLaunched before refusal checks",
                )
                assertTrue(
                    startSrc.contains("retryCareerLaunched = lastRunLeftUnadoptedLaunch"),
                    "StartModule retry must carry unadopted launch state into nextRunCareerLaunched",
                )
            } finally {
                LaunchDeckObservation.latest = null
            }
        }

        @Test
        fun `unaccepted Start Career tap or failed second confirmation does not carry a fresh launch into retry`() {
            // 1. Pre-Run Confirmation alone does not mark careerLaunchAccepted even after the first Start Career tap.
            val atPreRun =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = com.steve1316.uma_android_automation.LaunchLatchUpdate(),
                )
            assertTrue(atPreRun.careerLaunchInitiated && atPreRun.careerLaunchScreenSeen)
            assertFalse(atPreRun.careerLaunchAccepted, "PRE_RUN_CONFIRMATION alone must not mark careerLaunchAccepted")

            // 2. Simulating an interrupt after the first tap (careerStartTapped = true) before the game responds:
            // careerLaunchAccepted stays false, while a TP-short dialog clears both careerStartTapped and careerLaunchAccepted.
            val tappedUnaccepted = atPreRun.copy(careerStartTapped = true)
            assertFalse(tappedUnaccepted.careerLaunchAccepted)
            val tpRejected =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedUnaccepted.copy(careerLaunchAccepted = true),
                )
            assertFalse(tpRejected.careerStartTapped)
            assertFalse(tpRejected.careerLaunchAccepted)

            // 3. Post-tap loading or a post-Start screen marks careerLaunchAccepted = true so genuine post-accept interrupts still carry.
            val loadingAccepted =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedUnaccepted,
                )
            assertTrue(loadingAccepted.careerLaunchAccepted, "GAME_LOADING after Start Career proves the game accepted the launch")
            val cinematicAccepted =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = atPreRun,
                )
            assertTrue(cinematicAccepted.careerLaunchAccepted && cinematicAccepted.careerStartTapped)

            val gameSrc = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val closeBlock = gameSrc.substringAfter("close = {").substringBefore("navigator.close()")
            assertTrue(
                closeBlock.contains("hasAcceptedCareerLaunch()"),
                "Game close block must gate careerLaunchedInRun on an accepted launch rather than a raw first Start Career tap",
            )
            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val preRun = navSrc.substringAfter("private fun handlePreRunConfirmation(): TransitionResult {").substringBefore("\n    /**")
            assertTrue(
                preRun.contains("return handleSecondStartCareerConfirmation("),
                "handlePreRunConfirmation must delegate the optional second confirmation check to handleSecondStartCareerConfirmation",
            )
        }

        @Test
        fun `failed second Start Career click continues navigation so loading or post-Start screen latches acceptance`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            val navClass = com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java
            val tappedField = navClass.getDeclaredField("careerStartTapped").apply { isAccessible = true }
            val acceptedField = navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }
            val initiatedField = navClass.getDeclaredField("careerLaunchInitiated").apply { isAccessible = true }
            val launchScreenField = navClass.getDeclaredField("careerLaunchScreenSeen").apply { isAccessible = true }

            fun newNavigatorAfterFirstTap(): com.steve1316.uma_android_automation.CareerLaunchNavigator {
                val nav = allocate.invoke(theUnsafe, navClass) as com.steve1316.uma_android_automation.CareerLaunchNavigator
                initiatedField.setBoolean(nav, true)
                launchScreenField.setBoolean(nav, true)
                tappedField.setBoolean(nav, true)
                acceptedField.setBoolean(nav, false)
                return nav
            }

            // Second confirmation seen, all three clicks fail (e.g. button vanished because tap 1 was already accepted):
            // must continue instead of failing or clearing careerStartTapped, keep careerLaunchAccepted false, and let the
            // next tick's GAME_LOADING or post-Start screen latch acceptance.
            for (nextState in listOf(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.CINEMATIC_INTRO,
            )) {
                val nav = newNavigatorAfterFirstTap()
                var clicks = 0
                var waits = 0
                val result =
                    nav.handleSecondStartCareerConfirmation(
                        checkSecondConfirmation = { true },
                        clickPrimary = {
                            clicks++
                            false
                        },
                        clickOffset = {
                            clicks++
                            false
                        },
                        clickRight = {
                            clicks++
                            false
                        },
                        waitAfterSecondClick = { waits++ },
                        logInfo = {},
                        logWarn = {},
                    )
                assertEquals(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult.Continue,
                    result,
                    "missed second confirmation click must return Continue ($nextState)",
                )
                assertEquals(3, clicks, "all three templates must be tried before giving up the second click")
                assertEquals(0, waits, "missed second click must not sleep 3s before re-detecting")
                assertTrue(nav.careerStartTapped, "missed second click must not clear careerStartTapped ($nextState)")
                assertFalse(nav.careerLaunchAccepted, "missed second click alone must leave careerLaunchAccepted false")
                assertFalse(nav.hasAcceptedCareerLaunch(), "launch is not accepted until the next frame proves it")

                val latched =
                    com.steve1316.uma_android_automation.applyLaunchStateLatch(
                        detectedState = nextState,
                        rosterSelectionPending = false,
                        finalizeToHomeMode = false,
                        launchFlowEntered = true,
                        current =
                            com.steve1316.uma_android_automation.LaunchLatchUpdate(
                                careerLaunchInitiated = true,
                                careerLaunchScreenSeen = true,
                                careerStartTapped = nav.careerStartTapped,
                                careerLaunchAccepted = nav.careerLaunchAccepted,
                            ),
                    )
                assertTrue(latched.careerStartTapped, "next state $nextState must keep careerStartTapped")
                assertTrue(latched.careerLaunchAccepted, "next state $nextState must latch careerLaunchAccepted")
            }

            // If TP Restore appears on the next tick instead, both flags still clear cleanly.
            val tpNav = newNavigatorAfterFirstTap()
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult.Continue,
                tpNav.handleSecondStartCareerConfirmation(
                    checkSecondConfirmation = { true },
                    clickPrimary = { false },
                    clickOffset = { false },
                    clickRight = { false },
                    waitAfterSecondClick = {},
                    logInfo = {},
                    logWarn = {},
                ),
            )
            val tpCleared =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current =
                        com.steve1316.uma_android_automation.LaunchLatchUpdate(
                            careerLaunchInitiated = true,
                            careerLaunchScreenSeen = true,
                            careerStartTapped = tpNav.careerStartTapped,
                            careerLaunchAccepted = tpNav.careerLaunchAccepted,
                        ),
                )
            assertFalse(tpCleared.careerStartTapped)
            assertFalse(tpCleared.careerLaunchAccepted)

            // Short-circuit preserved when the primary second-confirmation click succeeds.
            val clickedNav = newNavigatorAfterFirstTap()
            var offsetCalls = 0
            var rightCalls = 0
            var clickWaits = 0
            assertEquals(
                com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult.Continue,
                clickedNav.handleSecondStartCareerConfirmation(
                    checkSecondConfirmation = { true },
                    clickPrimary = { true },
                    clickOffset = {
                        offsetCalls++
                        true
                    },
                    clickRight = {
                        rightCalls++
                        true
                    },
                    waitAfterSecondClick = { clickWaits++ },
                    logInfo = {},
                    logWarn = {},
                ),
            )
            assertEquals(0, offsetCalls)
            assertEquals(0, rightCalls)
            assertEquals(1, clickWaits)
            assertTrue(clickedNav.careerStartTapped)
            assertFalse(clickedNav.careerLaunchAccepted)

            // Stop raised during the 3 s wait after tap 1 must abort the second Start Career confirmation without clicking.
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            try {
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
                val stoppedNav = newNavigatorAfterFirstTap()
                var stopChecks = 0
                var stopClicks = 0
                assertEquals(
                    com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult.Continue,
                    stoppedNav.handleSecondStartCareerConfirmation(
                        checkSecondConfirmation = {
                            stopChecks++
                            true
                        },
                        clickPrimary = {
                            stopClicks++
                            true
                        },
                        clickOffset = {
                            stopClicks++
                            true
                        },
                        clickRight = {
                            stopClicks++
                            true
                        },
                        waitAfterSecondClick = {},
                        logInfo = {},
                        logWarn = {},
                    ),
                )
                assertEquals(0, stopChecks, "second Start Career confirmation must not even probe when Stop is active")
                assertEquals(0, stopClicks, "second Start Career confirmation must never spend TP after Stop")

                val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
                val preRun = navSrc.substringAfter("private fun handlePreRunConfirmation(): TransitionResult {").substringBefore("\n    /**")
                assertTrue(preRun.contains("if (isGestureAborted()) return TransitionResult.Continue"), "handlePreRunConfirmation must check isGestureAborted before tap 1")
                assertTrue(preRun.contains("isStopped = ::isGestureAborted"), "handlePreRunConfirmation must pass isGestureAborted to Start Career clicks")
            } finally {
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            }
        }

        @Test
        fun `unaccepted Start Career tap persists PHASE_CAREER without marking careerLaunchedInRun`() {
            var launchedMarked = false
            var persistedCalls = 0
            Game.applyLaunchCloseHandoff(
                hasAcceptedLaunch = false,
                onAcceptedLaunch = { launchedMarked = true },
                onNewCareerLaunched = { persistedCalls++ },
            )
            assertFalse(launchedMarked, "unaccepted tap must not mark careerLaunchedInRun")
            assertEquals(1, persistedCalls, "exported Start Career tap must still persist PHASE_CAREER via onNewCareerLaunched")

            Game.applyLaunchCloseHandoff(
                hasAcceptedLaunch = true,
                onAcceptedLaunch = { launchedMarked = true },
                onNewCareerLaunched = { persistedCalls++ },
            )
            assertTrue(launchedMarked, "accepted launch must mark careerLaunchedInRun")
            assertEquals(2, persistedCalls, "accepted launch must invoke onNewCareerLaunched")

            val gameSrc = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val closeBlock = gameSrc.substringAfter("close = {").substringBefore("navigator.close()")
            assertTrue(closeBlock.contains("applyLaunchCloseHandoff("), "Game close block must route launch handoff through applyLaunchCloseHandoff")
        }

        @Test
        fun `ambiguous Connecting loading, returning confirmation, and abandoned launch restart do not latch or leak acceptance`() {
            val tappedUnaccepted =
                com.steve1316.uma_android_automation.LaunchLatchUpdate(
                    careerLaunchInitiated = true,
                    newCareerLaunched = true,
                    careerLaunchScreenSeen = true,
                    careerStartTapped = true,
                    careerLaunchAccepted = false,
                )

            // 1. Bare Connecting (loadingConfirmsTransition = false) must not latch acceptance; Now Loading (true) must latch it.
            val connecting =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedUnaccepted,
                    loadingConfirmsTransition = false,
                )
            assertFalse(connecting.careerLaunchAccepted, "bare Connecting indicator must not latch careerLaunchAccepted")
            val nowLoading =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.GAME_LOADING,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedUnaccepted,
                    loadingConfirmsTransition = true,
                )
            assertTrue(nowLoading.careerLaunchAccepted, "Now Loading after Start Career must latch careerLaunchAccepted")

            // 2. Returning to PRE_RUN_CONFIRMATION clears acceptance while preserving careerStartTapped.
            val returnedPreRun =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedUnaccepted.copy(careerLaunchAccepted = true),
                )
            assertTrue(returnedPreRun.careerStartTapped, "returning PRE_RUN_CONFIRMATION must preserve careerStartTapped")
            assertFalse(returnedPreRun.careerLaunchAccepted, "returning PRE_RUN_CONFIRMATION must clear careerLaunchAccepted")

            // 3. Restarting launch preserves the pending transaction if prior pass already accepted a launch,
            // and navigate() resets careerStartTapped/careerLaunchAccepted even across restartingLaunch.
            assertTrue(com.steve1316.uma_android_automation.preservePendingOnLaunchRestart(preservePendingLaunchTransaction = false, priorLaunchAccepted = true))
            assertFalse(com.steve1316.uma_android_automation.preservePendingOnLaunchRestart(preservePendingLaunchTransaction = false, priorLaunchAccepted = false))
            assertTrue(com.steve1316.uma_android_automation.preservePendingOnLaunchRestart(preservePendingLaunchTransaction = true, priorLaunchAccepted = false))

            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val navigateBody = navSrc.substringAfter("fun navigate(").substringBefore("private fun handlePreRunConfirmation")
            assertFalse(navigateBody.contains("if (!restartingLaunch) careerLaunchAccepted = false"), "careerLaunchAccepted must reset unconditionally on navigate()")
            assertFalse(navigateBody.contains("if (!restartingLaunch) careerStartTapped = false"), "careerStartTapped must reset unconditionally on navigate()")
            assertTrue(navigateBody.contains("loadingConfirmsTransition = lastLoadingConfirmedTransition"), "navigate() must pass lastLoadingConfirmedTransition to applyLaunchStateLatch")
        }

        @Test
        fun `constructor failure during runSingleGame preserves an already-carried launch for retry`() {
            // Game constructor threw before assigning entryPoint (entryPoint == null), while careerLaunched was carried in:
            // resolveAttemptCareerLaunched stays true so shouldCarryLaunchToRetry keeps the pending transaction for the next retry.
            val carriedOnCtorCrash =
                com.steve1316.uma_android_automation.StartModule.resolveAttemptCareerLaunched(
                    initialCareerLaunched = true,
                    entryPointCareerLaunched = null,
                )
            assertTrue(carriedOnCtorCrash)
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.shouldCarryLaunchToRetry(
                    attemptCareerLaunched = carriedOnCtorCrash,
                    hasPendingLaunchTransaction = true,
                ),
            )
            // Normal non-launched attempt crashing in constructor does NOT fabricate a carried launch.
            assertFalse(
                com.steve1316.uma_android_automation.StartModule.resolveAttemptCareerLaunched(
                    initialCareerLaunched = false,
                    entryPointCareerLaunched = null,
                ),
            )
            assertTrue(
                com.steve1316.uma_android_automation.StartModule.resolveAttemptCareerLaunched(
                    initialCareerLaunched = false,
                    entryPointCareerLaunched = true,
                ),
            )

            val startSrc = sourceFile("StartModule.kt").readText().replace("\r\n", "\n")
            val runSingle = startSrc.substringAfter("private fun runSingleGame(").substringBefore("botThread.start()")
            assertFalse(
                runSingle.contains("if (entryPoint != null && shouldCarryLaunchToRetry("),
                "catch block must not drop a carried careerLaunched flag when Game construction fails before entryPoint is assigned",
            )
            assertTrue(
                runSingle.contains("resolveAttemptCareerLaunched(careerLaunched, entryPoint?.careerLaunchedInRun)"),
                "runSingleGame must combine initial careerLaunched with entryPoint?.careerLaunchedInRun",
            )
        }

        @Test
        fun `loading poll inside handleGameLoading latches careerLaunchAccepted when Connecting transitions to Now Loading`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val nav =
                unsafeClass
                    .getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java)
                    as com.steve1316.uma_android_automation.CareerLaunchNavigator

            val navClass = com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java
            navClass.getDeclaredField("scenarioSelectPickedName").apply { isAccessible = true }.set(nav, "")
            navClass.getDeclaredField("careerLaunchInitiated").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("newCareerLaunched").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("careerLaunchScreenSeen").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("careerStartTapped").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }.setBoolean(nav, false)
            navClass.getDeclaredField("launchFlowEntered").apply { isAccessible = true }.setBoolean(nav, true)

            // Bare Connecting poll keeps careerLaunchAccepted false.
            nav.recordLoadingPoll(nowLoading = false)
            assertFalse(nav.careerLaunchAccepted, "bare Connecting poll must not latch careerLaunchAccepted")

            // Transition to Now Loading during handleGameLoading latches careerLaunchAccepted immediately.
            nav.recordLoadingPoll(nowLoading = true)
            assertTrue(nav.careerLaunchAccepted, "Now Loading observed during handleGameLoading must latch careerLaunchAccepted")
            assertTrue(nav.hasAcceptedCareerLaunch())

            // Before Start Career is tapped, Now Loading alone never latches careerLaunchAccepted.
            navClass.getDeclaredField("careerStartTapped").apply { isAccessible = true }.setBoolean(nav, false)
            navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }.setBoolean(nav, false)
            nav.recordLoadingPoll(nowLoading = true)
            assertFalse(nav.careerLaunchAccepted, "Now Loading before Start Career tap must never latch careerLaunchAccepted")

            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val loadingFn = navSrc.substringAfter("private fun gameLoading(bitmap: Bitmap): Boolean {").substringBefore("private fun handleGameLoading()")
            assertTrue(loadingFn.contains("recordLoadingPoll(nowLoading)"), "gameLoading must forward Now Loading polls to recordLoadingPoll")
        }

        @Test
        fun `unaccepted Start Career exits on PHASE_LAUNCHING resume persist PHASE_CAREER without revoking prior credit and guard success export`() {
            val creditedPriorKey =
                CareerEndKey(
                    trainee = "Oguri Cap",
                    scenario = "URA Finale",
                    fans = 120_000,
                    atMs = 1_000L,
                    credited = true,
                    creditedRun = 1,
                )
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)

            val navClass = com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java
            val startTappedField = navClass.getDeclaredField("careerStartTapped").apply { isAccessible = true }
            val launchAcceptedField = navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }
            val launchInitiatedField = navClass.getDeclaredField("careerLaunchInitiated").apply { isAccessible = true }
            val launchScreenSeenField = navClass.getDeclaredField("careerLaunchScreenSeen").apply { isAccessible = true }
            val scenarioPickedField = navClass.getDeclaredField("scenarioSelectPickedName").apply { isAccessible = true }

            fun newExportedTappedNav(): com.steve1316.uma_android_automation.CareerLaunchNavigator {
                val nav =
                    unsafeClass.getMethod("allocateInstance", Class::class.java)
                        .invoke(theUnsafe, navClass) as com.steve1316.uma_android_automation.CareerLaunchNavigator
                scenarioPickedField.set(nav, "")
                launchInitiatedField.setBoolean(nav, true)
                launchScreenSeenField.setBoolean(nav, true)
                startTappedField.setBoolean(nav, true)
                launchAcceptedField.setBoolean(nav, false)
                return nav
            }

            // 1a. Exit 1 (Stop during the post-tap wait): queueStopRequested blocks second confirmation with 0 probes/clicks;
            // close handoff persists PHASE_CAREER(2) without setting careerLaunchedInRun, so next Start resumes run 2 with run 1 credited.
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            try {
                com.steve1316.automation_library.utils.BotService.isRunning = true
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = true
                val stopNav = newExportedTappedNav()
                var stopProbes = 0
                var stopClicks = 0
                val stopRes =
                    stopNav.handleSecondStartCareerConfirmation(
                        checkSecondConfirmation = {
                            stopProbes++
                            true
                        },
                        clickPrimary = {
                            stopClicks++
                            true
                        },
                        clickOffset = {
                            stopClicks++
                            true
                        },
                        clickRight = {
                            stopClicks++
                            true
                        },
                        waitAfterSecondClick = {},
                        isStopped = { com.steve1316.uma_android_automation.components.isGestureAborted() },
                        logInfo = {},
                        logWarn = {},
                    )
                assertEquals(com.steve1316.uma_android_automation.CareerLaunchNavigator.TransitionResult.Continue, stopRes)
                assertEquals(0, stopProbes)
                assertEquals(0, stopClicks)
                assertTrue(stopNav.hasExportedCareerLaunch())
                assertFalse(stopNav.hasAcceptedCareerLaunch())

                var stopCareerLaunched = false
                var stopSavedPhase = com.steve1316.uma_android_automation.StartModule.PHASE_LAUNCHING
                var stopSavedRun = 1
                val stopHandoff =
                    com.steve1316.uma_android_automation.StartModule.Companion.LaunchingPhaseCareerHandoff(
                        launchingPriorRunCreditedNow = true,
                        saveQueueState = {
                            stopSavedPhase = com.steve1316.uma_android_automation.StartModule.PHASE_CAREER
                            stopSavedRun = 2
                            true
                        },
                        onPersisted = {},
                    )
                Game.applyLaunchCloseHandoff(
                    hasAcceptedLaunch = stopNav.hasAcceptedCareerLaunch(),
                    onAcceptedLaunch = { stopCareerLaunched = true },
                    onNewCareerLaunched = { stopHandoff.onNewCareerLaunched() },
                )
                assertFalse(stopCareerLaunched, "stop_during_wait: unaccepted tap must not mark careerLaunchedInRun")
                assertTrue(stopHandoff.phaseCareerPersisted)
                val stopPlan = com.steve1316.uma_android_automation.StartModule.resumePlanFor(stopSavedPhase, stopSavedRun, savedCompletedRuns = 1)
                assertEquals(2, stopPlan.startFromRun)
                assertEquals(1, stopPlan.priorCompletedRuns)
                assertFalse(
                    com.steve1316.uma_android_automation.StartModule.shouldHaltUnfinishedPriorCareerOnLaunchingResume(
                        resumedFromLaunchingRun = null,
                        savedCareerEndKey = creditedPriorKey,
                        probeState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                        probeQuickModeDialog = false,
                        lastCreditedRun = 1,
                    ),
                )
            } finally {
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
            }

            // 1b. Exit 2 (Retryable exception after exported tap before acceptance): neither succeeded nor failed DB save re-arms refusal.
            val retryNav = newExportedTappedNav()
            assertFalse(retryNav.buildTransitionSuccessResult("GAME_LOADING").careerLaunched)
            val startModule =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.StartModule::class.java)
                    as com.steve1316.uma_android_automation.StartModule
            val refuseField =
                com.steve1316.uma_android_automation.StartModule::class.java
                    .getDeclaredField("nextRunRefuseUnfinishedPriorCareer")
                    .apply { isAccessible = true }
            for (saveOk in listOf(true, false)) {
                var retryCareerLaunched = false
                val retryHandoff =
                    com.steve1316.uma_android_automation.StartModule.Companion.LaunchingPhaseCareerHandoff(
                        launchingPriorRunCreditedNow = true,
                        saveQueueState = { saveOk },
                        onPersisted = {},
                    )
                Game.applyLaunchCloseHandoff(
                    hasAcceptedLaunch = retryNav.hasAcceptedCareerLaunch(),
                    onAcceptedLaunch = { retryCareerLaunched = true },
                    onNewCareerLaunched = { retryHandoff.onNewCareerLaunched() },
                )
                assertFalse(retryCareerLaunched)
                assertEquals(saveOk, retryHandoff.phaseCareerPersisted)
                refuseField.setBoolean(startModule, false)
                startModule.rearmRetryLaunchHandoff(
                    launchingPriorRunCreditedNow = true,
                    replacementCareerLaunched = retryHandoff.replacementCareerLaunched(retryCareerLaunched),
                    phaseCareerPersisted = retryHandoff.phaseCareerPersisted,
                    persistPhaseCareerOnLaunch = { retryHandoff.onNewCareerLaunched() },
                    retryCareerLaunched = false,
                )
                assertFalse(
                    refuseField.getBoolean(startModule),
                    "retry_exception (saveOk=$saveOk): retry after exported Start Career tap must not re-arm prior-career refusal",
                )
            }

            // 1c. Exit 3 (Connecting-only loading timeout): bare Connecting poll keeps hasAcceptedCareerLaunch() false;
            // close handoff still persists PHASE_CAREER(2) and keeps run 1 credited on resume.
            val timeoutNav = newExportedTappedNav()
            timeoutNav.recordLoadingPoll(nowLoading = false)
            assertTrue(timeoutNav.hasExportedCareerLaunch())
            assertFalse(timeoutNav.hasAcceptedCareerLaunch())
            var timeoutCareerLaunched = false
            var timeoutSavedPhase = com.steve1316.uma_android_automation.StartModule.PHASE_LAUNCHING
            var timeoutSavedRun = 1
            Game.applyLaunchCloseHandoff(
                hasAcceptedLaunch = timeoutNav.hasAcceptedCareerLaunch(),
                onAcceptedLaunch = { timeoutCareerLaunched = true },
                onNewCareerLaunched = {
                    timeoutSavedPhase = com.steve1316.uma_android_automation.StartModule.PHASE_CAREER
                    timeoutSavedRun = 2
                },
            )
            assertFalse(timeoutCareerLaunched)
            assertEquals(com.steve1316.uma_android_automation.StartModule.PHASE_CAREER, timeoutSavedPhase)
            val timeoutPlan = com.steve1316.uma_android_automation.StartModule.resumePlanFor(timeoutSavedPhase, timeoutSavedRun, savedCompletedRuns = 1)
            assertEquals(2, timeoutPlan.startFromRun)
            assertEquals(1, timeoutPlan.priorCompletedRuns)

            val gameSrc = sourceFile("bot/Game.kt").readText().replace("\r\n", "\n")
            val closeBlock = gameSrc.substringAfter("close = {").substringBefore("if (interruptedError != null)")
            assertTrue(
                closeBlock.contains("if (navigator.careerStartTapped && navigator.hasExportedCareerLaunch())") &&
                    closeBlock.contains("applyLaunchCloseHandoff("),
                "Game.start launch close block must wire exported taps through applyLaunchCloseHandoff",
            )

            // 2. Redetected PRE_RUN_CONFIRMATION clears careerLaunchAccepted but preserves careerStartTapped (TP restore still clears both).
            val tappedAccepted =
                com.steve1316.uma_android_automation.LaunchLatchUpdate(
                    careerLaunchInitiated = true,
                    newCareerLaunched = true,
                    careerLaunchScreenSeen = true,
                    careerStartTapped = true,
                    careerLaunchAccepted = true,
                )
            val atConfirm =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.PRE_RUN_CONFIRMATION,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedAccepted,
                )
            assertTrue(atConfirm.careerStartTapped, "redetected PRE_RUN_CONFIRMATION must preserve careerStartTapped")
            assertFalse(atConfirm.careerLaunchAccepted, "redetected PRE_RUN_CONFIRMATION must clear careerLaunchAccepted")
            val atTpShort =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.TP_RESTORE_DIALOG,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedAccepted,
                )
            assertFalse(atTpShort.careerStartTapped, "TP_RESTORE_DIALOG must still clear careerStartTapped")
            assertFalse(atTpShort.careerLaunchAccepted, "TP_RESTORE_DIALOG must still clear careerLaunchAccepted")

            // 3. Success export and post-Start dialog fallback require accepted launch; real ACTIVE_TRAINING_MENU latches acceptance after tap.
            val atTrainingMenu =
                com.steve1316.uma_android_automation.applyLaunchStateLatch(
                    detectedState = com.steve1316.uma_android_automation.CareerLaunchNavigator.LaunchScreenState.ACTIVE_TRAINING_MENU,
                    rosterSelectionPending = false,
                    finalizeToHomeMode = false,
                    launchFlowEntered = true,
                    current = tappedAccepted.copy(careerLaunchAccepted = false),
                )
            assertTrue(atTrainingMenu.careerLaunchAccepted, "real ACTIVE_TRAINING_MENU after Start Career tap must latch careerLaunchAccepted")

            val nav =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java)
                    as com.steve1316.uma_android_automation.CareerLaunchNavigator
            navClass.getDeclaredField("scenarioSelectPickedName").apply { isAccessible = true }.set(nav, "")
            navClass.getDeclaredField("careerLaunchInitiated").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("careerLaunchScreenSeen").apply { isAccessible = true }.setBoolean(nav, true)
            navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }.setBoolean(nav, false)
            assertFalse(
                nav.buildTransitionSuccessResult("ACTIVE_TRAINING_MENU").careerLaunched,
                "buildTransitionSuccessResult must not export careerLaunched=true without careerLaunchAccepted",
            )
            navClass.getDeclaredField("careerLaunchAccepted").apply { isAccessible = true }.setBoolean(nav, true)
            assertTrue(nav.buildTransitionSuccessResult("ACTIVE_TRAINING_MENU").careerLaunched)

            val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
            val postStartDialog = navSrc.substringAfter("DialogUtils gradient-banner match is OCR-free").substringBefore("if (gameLoading(bitmap))")
            assertTrue(
                postStartDialog.contains("if (hasAcceptedCareerLaunch() && DialogUtils.check(iu, sourceBitmap = bitmap))"),
                "post-Start unknown dialog fallback must require hasAcceptedCareerLaunch() instead of bare careerLaunchInitiated",
            )
        }

        @Test
        fun `failed PHASE_CAREER save after an exported Start Career tap must not re-arm prior-career refusal on retry`() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val startModule =
                unsafeClass.getMethod("allocateInstance", Class::class.java)
                    .invoke(theUnsafe, com.steve1316.uma_android_automation.StartModule::class.java)
                    as com.steve1316.uma_android_automation.StartModule
            val refuseField =
                com.steve1316.uma_android_automation.StartModule::class.java
                    .getDeclaredField("nextRunRefuseUnfinishedPriorCareer")
                    .apply { isAccessible = true }

            var saveCalls = 0
            var persistSucceeded = false
            var ledgerRefreshes = 0
            val handoff =
                com.steve1316.uma_android_automation.StartModule.Companion.LaunchingPhaseCareerHandoff(
                    launchingPriorRunCreditedNow = true,
                    saveQueueState = {
                        saveCalls++
                        persistSucceeded
                    },
                    onPersisted = { ledgerRefreshes++ },
                )
            val onNewCareerLaunched: () -> Unit = { handoff.onNewCareerLaunched() }

            // 1. Exported Start Career tap sent without acceptance; PHASE_CAREER save fails on disk.
            var careerLaunchedInRun = false
            Game.applyLaunchCloseHandoff(
                hasAcceptedLaunch = false,
                onAcceptedLaunch = { careerLaunchedInRun = true },
                onNewCareerLaunched = onNewCareerLaunched,
            )
            assertFalse(careerLaunchedInRun)
            assertFalse(handoff.phaseCareerPersisted)
            assertTrue(handoff.exportedLaunchTapAttempted)
            assertEquals(1, saveCalls)

            // 2. Retry path: replacementCareerLaunched stays true despite the failed save, so prior-career refusal is NOT re-armed
            // and the pending PHASE_CAREER write is retried immediately before attempt 2.
            persistSucceeded = true
            refuseField.setBoolean(startModule, false)
            startModule.rearmRetryLaunchHandoff(
                launchingPriorRunCreditedNow = true,
                replacementCareerLaunched = handoff.replacementCareerLaunched(careerLaunchedInRun),
                phaseCareerPersisted = handoff.phaseCareerPersisted,
                persistPhaseCareerOnLaunch = onNewCareerLaunched,
                retryCareerLaunched = false,
            )
            assertFalse(
                refuseField.getBoolean(startModule),
                "a failed PHASE_CAREER save after an exported Start Career tap must not re-arm prior-career refusal",
            )
            assertEquals(2, saveCalls, "retry handoff should re-attempt the failed PHASE_CAREER save")
            assertTrue(handoff.phaseCareerPersisted)
            assertEquals(1, ledgerRefreshes)

            // 3. Negative control: when no exported Start Career tap occurred before a retry, prior-career refusal IS re-armed.
            val untappedHandoff =
                com.steve1316.uma_android_automation.StartModule.Companion.LaunchingPhaseCareerHandoff(
                    launchingPriorRunCreditedNow = true,
                    saveQueueState = { true },
                    onPersisted = {},
                )
            refuseField.setBoolean(startModule, false)
            startModule.rearmRetryLaunchHandoff(
                launchingPriorRunCreditedNow = true,
                replacementCareerLaunched = untappedHandoff.replacementCareerLaunched(false),
                phaseCareerPersisted = untappedHandoff.phaseCareerPersisted,
                persistPhaseCareerOnLaunch = { untappedHandoff.onNewCareerLaunched() },
                retryCareerLaunched = false,
            )
            assertTrue(
                refuseField.getBoolean(startModule),
                "retry before any exported Start Career tap must still re-arm prior-career refusal",
            )

            val startSrc = sourceFile("StartModule.kt").readText().replace("\r\n", "\n")
            assertTrue(startSrc.contains("val launchPhaseHandoff ="), "StartModule must allocate LaunchingPhaseCareerHandoff per run")
            assertTrue(
                startSrc.contains("replacementCareerLaunched = launchPhaseHandoff.replacementCareerLaunched(lastRunCareerLaunched)"),
                "StartModule retry must use launchPhaseHandoff.replacementCareerLaunched(lastRunCareerLaunched)",
            )
        }

        @Test
        fun `queue Skip and service stop abort Start Career tap 1, waitSafe, and second confirmation`() {
            val prevRunning = com.steve1316.automation_library.utils.BotService.isRunning
            val prevStop = com.steve1316.uma_android_automation.StartModule.queueStopRequested
            val prevSkip = com.steve1316.uma_android_automation.StartModule.queueSkipRequested
            val prevClock = Game.watchdogClock
            try {
                Game.watchdogClock = { System.currentTimeMillis() }
                com.steve1316.automation_library.utils.BotService.isRunning = true
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = false
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = true

                val unsafeClass = Class.forName("sun.misc.Unsafe")
                val theUnsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
                val navClass = com.steve1316.uma_android_automation.CareerLaunchNavigator::class.java
                val nav = unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(theUnsafe, navClass) as com.steve1316.uma_android_automation.CareerLaunchNavigator
                val finalizeField = navClass.getDeclaredField("finalizeToHomeMode").apply { isAccessible = true }
                val waitSafe = navClass.getDeclaredMethod("waitSafe", Double::class.javaPrimitiveType).apply { isAccessible = true }

                // 1. Launch-mode waitSafe must return immediately when queueSkipRequested is raised (not sleep 0.6s).
                finalizeField.setBoolean(nav, false)
                val t0 = System.nanoTime()
                waitSafe.invoke(nav, 0.6)
                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                assertTrue(elapsedMs < 250L, "launch-mode waitSafe must exit immediately on queueSkipRequested, took ${elapsedMs}ms")

                // 2. Finalize-mode waitSafe keeps running on queueSkipRequested so post-career finalize is not cut short.
                finalizeField.setBoolean(nav, true)
                val t1 = System.nanoTime()
                waitSafe.invoke(nav, 0.25)
                val finalizeMs = (System.nanoTime() - t1) / 1_000_000L
                assertTrue(finalizeMs >= 150L, "finalize-mode waitSafe must not abort on queueSkipRequested, took ${finalizeMs}ms")

                // 3. handleSecondStartCareerConfirmation with isGestureAborted blocks on both queueSkipRequested and !BotService.isRunning.
                var probes = 0
                var clicks = 0
                nav.handleSecondStartCareerConfirmation(
                    checkSecondConfirmation = {
                        probes++
                        true
                    },
                    clickPrimary = {
                        clicks++
                        true
                    },
                    clickOffset = {
                        clicks++
                        true
                    },
                    clickRight = {
                        clicks++
                        true
                    },
                    waitAfterSecondClick = {},
                    isStopped = { com.steve1316.uma_android_automation.components.isGestureAborted() },
                    logInfo = {},
                    logWarn = {},
                )
                assertEquals(0, probes, "Skip must block second Start Career confirmation before probing")
                assertEquals(0, clicks, "Skip must block second Start Career confirmation before clicking")

                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = false
                com.steve1316.automation_library.utils.BotService.isRunning = false
                nav.handleSecondStartCareerConfirmation(
                    checkSecondConfirmation = {
                        probes++
                        true
                    },
                    clickPrimary = {
                        clicks++
                        true
                    },
                    clickOffset = {
                        clicks++
                        true
                    },
                    clickRight = {
                        clicks++
                        true
                    },
                    waitAfterSecondClick = {},
                    isStopped = { com.steve1316.uma_android_automation.components.isGestureAborted() },
                    logInfo = {},
                    logWarn = {},
                )
                assertEquals(0, probes, "service stop (!BotService.isRunning) must block second Start Career confirmation")
                assertEquals(0, clicks)

                // 4. Production wiring: tap 1, second confirmation, and launch loop all honor Skip and service stop.
                val navSrc = sourceFile("CareerLaunchNavigator.kt").readText().replace("\r\n", "\n")
                val preRun = navSrc.substringAfter("private fun handlePreRunConfirmation(): TransitionResult {").substringBefore("\n    /**")
                assertTrue(preRun.contains("if (isGestureAborted()) return TransitionResult.Continue"))
                assertTrue(preRun.contains("ButtonStartCareer.click(iu, isStopped = ::isGestureAborted)"))
                assertTrue(preRun.contains("ButtonStartCareerOffset.click(iu, isStopped = ::isGestureAborted)"))
                assertTrue(preRun.contains("ButtonStartCareerRight.click(iu, isStopped = ::isGestureAborted)"))
                val secondCall = preRun.substringAfter("return handleSecondStartCareerConfirmation(").substringBefore("return TransitionResult.Failed(")
                assertTrue(Regex("""(?m)^\s*isStopped = ::isGestureAborted,\s*$""").containsMatchIn(secondCall))
                assertTrue(navSrc.contains("if (!finalizeToHomeMode && StartModule.queueSkipRequested)"))
            } finally {
                Game.watchdogClock = prevClock
                com.steve1316.automation_library.utils.BotService.isRunning = prevRunning
                com.steve1316.uma_android_automation.StartModule.queueStopRequested = prevStop
                com.steve1316.uma_android_automation.StartModule.queueSkipRequested = prevSkip
            }
        }
    }

    @Nested
    @DisplayName("only explicit lifecycle sites mutate the gate")
    inner class SourceGuards {
        @Test
        fun `pending ids are minted only by the launch navigator`() {
            val callers = callersOf("LaunchTransactionGate.beginLaunch(")
            assertEquals(setOf("CareerLaunchNavigator.kt"), callers, "beginLaunch belongs to the navigate() launch pass and nowhere else")
        }

        @Test
        fun `adoption happens only at the Game career-attachment boundary`() {
            val callers = callersOf("LaunchTransactionGate.adopt(")
            assertEquals(setOf("Game.kt"), callers, "adopt belongs to the career-attachment boundary in Game.start and nowhere else")
        }

        @Test
        fun `the scenario Campaign never touches the gate - constructors must stay side-effect free`() {
            val text = sourceFile("bot/Campaign.kt").readText()
            for (call in listOf("LaunchTransactionGate.beginLaunch(", "LaunchTransactionGate.adopt(", "LaunchTransactionGate.reset(")) {
                assertFalse(call in text, "Campaign.kt must not call $call - a constructor-time mutation is the defect this design avoids")
            }
        }
    }

    private fun callersOf(call: String): Set<String> =
        sourceFiles().filter { it.name != "LaunchTransactionGate.kt" && call in it.readText() }.map { it.name }.toSet()

    private fun sourceFile(relative: String): File = File(sourceRoot(), relative).also { require(it.isFile) { "missing ${it.path}" } }

    private fun sourceFiles(): List<File> = sourceRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun sourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir"))
        repeat(5) {
            val candidate = File(dir, "src/main/java/com/steve1316/uma_android_automation")
            if (candidate.isDirectory) return candidate
            val fromRepoRoot = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation")
            if (fromRepoRoot.isDirectory) return fromRepoRoot
            dir = dir?.parentFile
        }
        throw IllegalStateException("could not locate the Kotlin source root from ${System.getProperty("user.dir")}")
    }
}
