package com.steve1316.uma_android_automation.bot

import com.steve1316.uma_android_automation.StartModule
import org.json.JSONObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.Executable
import java.io.File

/**
 * The bot recomputes the app's settings identity hash from its own read of the settings and refuses
 * a launch whose hash differs from the one the app verified at Start. That only works if both sides
 * hash identically, so this reads the same golden vectors as launchIdentityVectors.test.ts.
 */
@DisplayName("Launch identity hash")
class LaunchIdentityHashTest {
    private val vectors: JSONObject by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(8) {
            val file = File(dir, "src/lib/__fixtures__/launchIdentity.json")
            if (file.isFile) return@lazy JSONObject(file.readText())
            dir = dir?.parentFile
        }
        throw AssertionError("src/lib/__fixtures__/launchIdentity.json not found from the test working directory")
    }

    private fun strings(key: String) = vectors.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } }

    private fun rows(v: JSONObject): Map<String, String> = v.getJSONObject("rows").let { r -> r.keys().asSequence().associateWith { r.getString(it) } }

    private fun identity(name: String): JSONObject {
        val a = vectors.getJSONArray("identity")
        return (0 until a.length()).map { a.getJSONObject(it) }.single { it.getString("name") == name }
    }

    @AfterEach
    fun clear() = LaunchIdentityGate.clear()

    @Nested
    @DisplayName("golden vectors shared with the app")
    inner class Vectors {
        @Test
        fun `the hashed categories and excluded keys are the app's`() {
            assertEquals(strings("categories").toSet(), LaunchIdentityGate.HASHED_CATEGORIES)
            assertEquals(strings("excludedKeys").toSet(), LaunchIdentityGate.EXCLUDED_KEYS)
        }

        @Test
        fun `stableHash reproduces every vector`() {
            val a = vectors.getJSONArray("stableHash")
            assertTrue(a.length() >= 6)
            for (i in 0 until a.length()) {
                val v = a.getJSONObject(i)
                assertEquals(v.getString("hash"), LaunchIdentityGate.stableHash(v.getString("input")), v.getString("name"))
            }
        }

        @Test
        fun `identityHash reproduces every vector`() {
            val a = vectors.getJSONArray("identity")
            assertTrue(a.length() >= 8)
            for (i in 0 until a.length()) {
                val v = a.getJSONObject(i)
                assertEquals(v.getString("hash"), LaunchIdentityGate.identityHash(rows(v)), v.getString("name"))
            }
        }

        @Test
        fun `queueIdentity reproduces every queue vector, kept across a queue's own writes and changed for another queue`() {
            val a = vectors.getJSONArray("queueIdentity")
            assertTrue(a.length() >= 7)
            val all = (0 until a.length()).map { a.getJSONObject(it) }
            val byName = all.associateBy { it.getString("name") }
            for (v in all) {
                val name = v.getString("name")
                assertEquals(v.getString("identity"), LaunchIdentityGate.queueIdentity(rows(v), v.getBoolean("rotation")), name)
                val slashKeyed = rows(v).mapKeys { (key, _) -> key.replaceFirst('.', '/') }
                assertEquals(v.getString("identity"), LaunchIdentityGate.snapshotQueueIdentity(slashKeyed, v.getBoolean("rotation")), name)
                if (v.has("sameAs")) assertEquals(byName.getValue(v.getString("sameAs")).getString("identity"), v.getString("identity"), name)
                if (v.has("differsFrom")) assertNotEquals(byName.getValue(v.getString("differsFrom")).getString("identity"), v.getString("identity"), name)
            }
        }

        @Test
        fun `the bot's slash-keyed snapshot hashes the same as the app's dot-keyed rows`() {
            val v = identity("a key containing a dot belongs to the category before the first dot")
            val snapshot = rows(v).mapKeys { (key, _) -> key.replaceFirst('.', '/') }
            assertEquals(v.getString("hash"), LaunchIdentityGate.snapshotIdentityHash(snapshot))
        }
    }

    @Nested
    @DisplayName("the vectors can tell a wrong port apart")
    inner class Discrimination {
        @Test
        fun `sorting by code point instead of UTF-16 code unit changes the surrogate vector's hash`() {
            val v = identity("non-ASCII values and a surrogate pair sorted by UTF-16 code unit")
            val lines = rows(v).filterKeys { it.substringBefore('.') in LaunchIdentityGate.HASHED_CATEGORIES }.map { (k, value) -> "$k=$value" }
            val byCodePoint = lines.sortedWith { a, b -> compareCodePoints(a, b) }
            assertNotEquals(lines.sorted(), byCodePoint, "the vector must order differently by code point")
            assertNotEquals(v.getString("hash"), LaunchIdentityGate.stableHash(byCodePoint.joinToString("\n")))
        }

        @Test
        fun `unsorted lines and a different category set both change the hash`() {
            val v = identity("launch-critical rows in shuffled order, with a JSON-looking value")
            val lines = rows(v).map { (k, value) -> "$k=$value" }
            assertNotEquals(v.getString("hash"), LaunchIdentityGate.stableHash(lines.joinToString("\n")), "insertion order must not be the hashed order")
            val withoutRunQueue = lines.filterNot { it.startsWith("runQueue.") }.sorted()
            assertNotEquals(v.getString("hash"), LaunchIdentityGate.stableHash(withoutRunQueue.joinToString("\n")))
        }

        @Test
        fun `per-rotation support deck changes both the launch hash and rotation queue identity`() {
            val baseRows =
                mapOf(
                    "general.appliedRotationSupportDeckIndex" to "0",
                    "runQueue.enableTraineeRotation" to "true",
                    "runQueue.traineeRotation" to """[{"inGameName":"King Halo","presetKey":"King Halo","scenario":"Grandmasters"}]""",
                )
            val deckRows =
                baseRows +
                    ("runQueue.traineeRotation" to """[{"inGameName":"King Halo","presetKey":"King Halo","scenario":"Grandmasters","supportDeckIndex":4}]""")
            assertNotEquals(LaunchIdentityGate.identityHash(baseRows), LaunchIdentityGate.identityHash(deckRows))
            assertNotEquals(LaunchIdentityGate.queueIdentity(baseRows, rotation = true), LaunchIdentityGate.queueIdentity(deckRows, rotation = true))
            val appliedDeckRows = baseRows + ("general.appliedRotationSupportDeckIndex" to "4")
            assertEquals(
                LaunchIdentityGate.identityHash(baseRows),
                LaunchIdentityGate.identityHash(appliedDeckRows),
                "stale runtime deck mirror must not alter launch hash",
            )
            assertEquals(
                LaunchIdentityGate.queueIdentity(baseRows, rotation = false),
                LaunchIdentityGate.queueIdentity(appliedDeckRows, rotation = false),
                "stale runtime deck mirror from an earlier rotation queue must not refuse non-rotation resume",
            )
        }

        @Test
        fun `per-rotation preferred borrow changes both the launch hash and rotation queue identity`() {
            val baseRows =
                mapOf(
                    "general.appliedRotationPreferredBorrowName" to "",
                    "runQueue.enableTraineeRotation" to "true",
                    "runQueue.traineeRotation" to """[{"inGameName":"King Halo","presetKey":"King Halo","scenario":"Grandmasters"}]""",
                )
            val borrowRows =
                baseRows +
                    ("runQueue.traineeRotation" to """[{"inGameName":"King Halo","presetKey":"King Halo","scenario":"Grandmasters","preferredBorrowName":"Progenitors and Guides"}]""")
            assertNotEquals(LaunchIdentityGate.identityHash(baseRows), LaunchIdentityGate.identityHash(borrowRows))
            assertNotEquals(LaunchIdentityGate.queueIdentity(baseRows, rotation = true), LaunchIdentityGate.queueIdentity(borrowRows, rotation = true))
            val appliedBorrowRows = baseRows + ("general.appliedRotationPreferredBorrowName" to "Progenitors and Guides")
            assertEquals(
                LaunchIdentityGate.identityHash(baseRows),
                LaunchIdentityGate.identityHash(appliedBorrowRows),
                "stale runtime borrow mirror must not alter launch hash",
            )
            assertEquals(
                LaunchIdentityGate.queueIdentity(baseRows, rotation = false),
                LaunchIdentityGate.queueIdentity(appliedBorrowRows, rotation = false),
                "stale runtime borrow mirror from an earlier rotation queue must not refuse non-rotation resume",
            )
        }

        @Test
        fun `overlay start after editing a rotation slot deck or borrow does not drift back to the stale snapshot`() {
            // Stale rot0_general snapshot still holds old deck=2 and old borrow="Old Card";
            // applyRotationForRun wrote new deck=5 and borrow="Light Hello" from live traineeRotation JSON.
            val staleSnapshot =
                listOf(
                    Triple("general", "scenario", "Grandmasters"),
                    Triple("general", "appliedRotationSupportDeckIndex", "2"),
                    Triple("general", "appliedRotationPreferredBorrowName", "Old Card"),
                )
            val liveAfterEdit =
                mapOf(
                    "general.scenario" to "Grandmasters",
                    "general.appliedRotationSupportDeckIndex" to "5",
                    "general.appliedRotationPreferredBorrowName" to "Light Hello",
                )
            assertEquals(
                emptyList<String>(),
                com.steve1316.uma_android_automation.StartModule.rotationSlotDrift(staleSnapshot, liveAfterEdit),
                "edited slot deck and borrow must not trigger snapshot drift back to stale rot0_general rows",
            )

            // Even when another setting genuinely drifts, applyRotationSnapshot skips ROTATION_LIVE_MIRROR_KEYS.
            val liveWithOtherDrift = liveAfterEdit + ("general.scenario" to "URA Finale")
            assertEquals(
                listOf("general.scenario"),
                com.steve1316.uma_android_automation.StartModule.rotationSlotDrift(staleSnapshot, liveWithOtherDrift),
            )
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var startSrc: String? = null
            repeat(8) {
                val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
                if (f.isFile) startSrc = f.readText().replace("\r\n", "\n")
                dir = dir?.parentFile
            }
            val applySnapshotFn =
                requireNotNull(startSrc)
                    .substringAfter("fun applyRotationSnapshot(")
                    .substringBefore("internal val ROTATION_LIVE_MIRROR_KEYS")
            assertTrue(
                applySnapshotFn.contains("if (category == \"debug\" || \"\$category.\$key\" in ROTATION_LIVE_MIRROR_KEYS) continue"),
                "applyRotationSnapshot must skip ROTATION_LIVE_MIRROR_KEYS so stale snapshots never overwrite live edits",
            )
        }

        @Test
        fun `a race retry or Alarm Clock choice changed during a rotation queue survives the slot copy and is not drift`() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var startSrc: String? = null
            repeat(8) {
                val f = File(dir, "android/app/src/main/java/com/steve1316/uma_android_automation/StartModule.kt")
                if (f.isFile) startSrc = f.readText().replace("\r\n", "\n")
                dir = dir?.parentFile
            }
            val copyLoop = requireNotNull(startSrc).substringAfter("fun applyRotationSnapshot(").substringBefore("db.setTransactionSuccessful()")
            assertTrue(
                copyLoop.contains("if (category == \"debug\" || \"\$category.\$key\" in ROTATION_LIVE_MIRROR_KEYS) continue\n"),
                "the copy below stands in for applyRotationSnapshot only while it skips the same rows",
            )

            assertAll(
                listOf(
                    Triple("disableRaceRetries", "false", "true"),
                    Triple("disableRaceRetries", "true", "false"),
                    Triple("alarmClockPolicy", "Always", "Never"),
                    Triple("alarmClockPolicy", "Never", "G1Only"),
                ).flatMap { (choice, atStart, changedTo) ->
                    val slot =
                        listOf(
                            Triple("racing", choice, atStart),
                            Triple("racing", "enableRacingPlan", "true"),
                        )
                    val live = mapOf("racing.$choice" to changedTo, "racing.enableRacingPlan" to "true")
                    val beforeSwitch = live + ("racing.enableRacingPlan" to "false")
                    val copied = slot.map { "${it.first}.${it.second}" to it.third }.filterNot { (key, _) -> key in StartModule.ROTATION_LIVE_MIRROR_KEYS }
                    listOf(
                        Executable { assertEquals(emptyList<String>(), StartModule.rotationSlotDrift(slot, live), "$choice $atStart to $changedTo is the player's choice, not drift") },
                        Executable { assertEquals(live, beforeSwitch + copied, "$choice $atStart to $changedTo must hold while the rest of the slot is applied") },
                    )
                },
            )
        }

        private fun compareCodePoints(a: String, b: String): Int {
            val x = a.codePoints().toArray()
            val y = b.codePoints().toArray()
            for (i in 0 until minOf(x.size, y.size)) if (x[i] != y[i]) return x[i].compareTo(y[i])
            return x.size.compareTo(y.size)
        }
    }

    @Nested
    @DisplayName("verdict")
    inner class Verdict {
        @Test
        fun `the same revision with a different settings hash is a mismatch that latches`() {
            LaunchIdentityGate.setExpected(10, identity("launch-critical rows in shuffled order, with a JSON-looking value").getString("hash"))
            val read = identity("the same rows with reuse flipped to true").getString("hash")
            assertEquals(LaunchIdentityGate.Verdict.MISMATCH, LaunchIdentityGate.verdict(10, read))
            assertTrue(LaunchIdentityGate.isBlockedAfterMismatch())
        }

        @Test
        fun `a matching revision and hash pass`() {
            val hash = identity("launch-critical rows in shuffled order, with a JSON-looking value").getString("hash")
            LaunchIdentityGate.setExpected(10, hash)
            assertEquals(LaunchIdentityGate.Verdict.PASS, LaunchIdentityGate.verdict(10, hash))
        }

        @Test
        fun `a different revision with the same hash is still a mismatch`() {
            LaunchIdentityGate.setExpected(10, "6e379b0c")
            assertEquals(LaunchIdentityGate.Verdict.MISMATCH, LaunchIdentityGate.verdict(9, "6e379b0c"))
        }
    }
}
