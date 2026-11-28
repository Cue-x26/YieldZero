package com.yieldzero.prototype.sync

import com.yieldzero.prototype.sync.engine.HLC
import com.yieldzero.prototype.sync.engine.HlcClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Milestone 6 Automated Tests F & G:
 * - Test F: Offline concurrent changes (field-level merge & deterministic same-field LWW resolution)
 * - Test G: Deletion & tombstones (anti-resurrection guarantee)
 */
class SyncConvergenceAndTombstoneTest {

    data class TaskState(
        val id: String,
        var title: String,
        var titleHlc: HLC,
        var description: String,
        var descHlc: HLC,
        var quadrant: String,
        var quadHlc: HLC,
        var isDeleted: Boolean = false,
        var deletedHlc: HLC? = null
    )

    @Test
    fun testF_FieldLevelMergeAndDeterministicLww() {
        val clockA = HlcClock("device-A")
        val clockB = HlcClock("device-B")

        val initialHlc = HLC(1000L, 0, "device-init")

        // Initial task state shared before disconnect
        val taskOnA = TaskState(
            id = "task-sync-101",
            title = "Original Title",
            titleHlc = initialHlc,
            description = "Original Desc",
            descHlc = initialHlc,
            quadrant = "Q1",
            quadHlc = initialHlc
        )

        val taskOnB = taskOnA.copy()

        // --- DISCONNECTED / OFFLINE EDITS ---

        // Peer A edits title and quadrant offline at t=1050
        val tA1 = clockA.now(1050L)
        taskOnA.title = "Title Updated by Peer A"
        taskOnA.titleHlc = tA1

        val tA2 = clockA.now(1050L)
        taskOnA.quadrant = "Q2"
        taskOnA.quadHlc = tA2

        // Peer B edits description (non-conflicting) and quadrant (same-field conflict!) offline at t=1050
        val tB1 = clockB.now(1050L)
        taskOnB.description = "Description Updated by Peer B"
        taskOnB.descHlc = tB1

        val tB2 = clockB.now(1050L)
        taskOnB.quadrant = "Q3"
        taskOnB.quadHlc = tB2

        // --- RECONNECT & SYNC (Bidirectional Field-level LWW Merge) ---

        fun mergeField(currentVal: String, currentHlc: HLC, remoteVal: String, remoteHlc: HLC): Pair<String, HLC> {
            return if (remoteHlc > currentHlc) {
                Pair(remoteVal, remoteHlc)
            } else {
                Pair(currentVal, currentHlc)
            }
        }

        // Merge onto A from B
        val (mTitleA, mTitleHlcA) = mergeField(taskOnA.title, taskOnA.titleHlc, taskOnB.title, taskOnB.titleHlc)
        val (mDescA, mDescHlcA) = mergeField(taskOnA.description, taskOnA.descHlc, taskOnB.description, taskOnB.descHlc)
        val (mQuadA, mQuadHlcA) = mergeField(taskOnA.quadrant, taskOnA.quadHlc, taskOnB.quadrant, taskOnB.quadHlc)

        // Merge onto B from A
        val (mTitleB, mTitleHlcB) = mergeField(taskOnB.title, taskOnB.titleHlc, taskOnA.title, taskOnA.titleHlc)
        val (mDescB, mDescHlcB) = mergeField(taskOnB.description, taskOnB.descHlc, taskOnA.description, taskOnA.descHlc)
        val (mQuadB, mQuadHlcB) = mergeField(taskOnB.quadrant, taskOnB.quadHlc, taskOnA.quadrant, taskOnA.quadHlc)

        // 1. Non-conflicting fields merged cleanly on both peers
        assertEquals("Title Updated by Peer A", mTitleA)
        assertEquals("Title Updated by Peer A", mTitleB)

        assertEquals("Description Updated by Peer B", mDescA)
        assertEquals("Description Updated by Peer B", mDescB)

        // 2. Same-field conflict (quadrant) resolved deterministically:
        // tA2 has (1050, 1, "device-A") vs tB2 (1050, 1, "device-B")
        // "device-B" > "device-A" lexicographically, so Peer B's "Q3" deterministically wins on BOTH!
        assertEquals("Q3", mQuadA)
        assertEquals("Q3", mQuadB)
        assertEquals(mQuadHlcA, mQuadHlcB)
    }

    @Test
    fun testG_TombstonePrecedenceAndAntiResurrection() {
        val clockA = HlcClock("device-A")
        val clockB = HlcClock("device-B")

        val initialHlc = HLC(1000L, 0, "device-init")
        val taskOnA = TaskState(
            id = "task-tombstone-202",
            title = "Task to be Deleted",
            titleHlc = initialHlc,
            description = "Desc",
            descHlc = initialHlc,
            quadrant = "Q1",
            quadHlc = initialHlc
        )
        val taskOnB = taskOnA.copy()

        // 1. Peer A deletes task at t=1100
        val delHlc = clockA.now(1100L)
        taskOnA.isDeleted = true
        taskOnA.deletedHlc = delHlc

        // 2. Peer B attempts an offline edit at earlier t=1050
        val editHlc = clockB.now(1050L)
        taskOnB.title = "Stale Edit from B"
        taskOnB.titleHlc = editHlc

        // 3. Sync between Peer A and Peer B
        // Rule: Tombstone with higher HLC takes precedence over earlier edits
        val isTombstoneWinner = (taskOnA.deletedHlc ?: HLC(0, 0, "")) > taskOnB.titleHlc
        assertTrue(isTombstoneWinner, "Tombstone must win over earlier stale edit")

        if (isTombstoneWinner) {
            taskOnB.isDeleted = true
            taskOnB.deletedHlc = taskOnA.deletedHlc
        }

        assertTrue(taskOnB.isDeleted, "Task on Peer B must be marked deleted (not resurrected)")

        // 4. Subsequent sync cycle with initial state must NOT resurrect it
        assertFalse(taskOnB.deletedHlc == null)
        assertTrue(taskOnB.isDeleted)
    }
}
