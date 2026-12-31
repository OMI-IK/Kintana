package com.omik.myapplication.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncMergeTest {

    private fun <T> assertAction(expected: MergeAction, decision: MergeDecision<T>) {
        assertEquals(expected, decision.action)
    }

    @Test
    fun absentOnBothSidesDoesNothing() {
        val decision = SyncMerge.decide(SyncEntry.absent<String>(), SyncEntry.absent())
        assertAction(MergeAction.NONE, decision)
    }

    @Test
    fun newRemoteValueIsPulled() {
        val decision = SyncMerge.decide(
            SyncEntry.absent<String>(),
            SyncEntry.active("cloud", 100L)
        )
        assertAction(MergeAction.PULL_REMOTE, decision)
        assertEquals("cloud", decision.source.value)
        assertEquals(100L, decision.source.timestampMs)
    }

    @Test
    fun newLocalValueIsPushed() {
        val decision = SyncMerge.decide(
            SyncEntry.active("local", 100L),
            SyncEntry.absent()
        )
        assertAction(MergeAction.PUSH_LOCAL, decision)
    }

    @Test
    fun newerRemoteWinsOverOlderLocal() {
        val decision = SyncMerge.decide(
            SyncEntry.active("vieux telephone", 100L),
            SyncEntry.active("cloud recent", 200L)
        )
        assertAction(MergeAction.PULL_REMOTE, decision)
        assertEquals("cloud recent", decision.source.value)
    }

    @Test
    fun newerLocalWinsOverOlderRemote() {
        val decision = SyncMerge.decide(
            SyncEntry.active("local recent", 300L),
            SyncEntry.active("cloud ancien", 200L)
        )
        assertAction(MergeAction.PUSH_LOCAL, decision)
        assertEquals("local recent", decision.source.value)
    }

    @Test
    fun localDeletionNewerThanRemoteDeletesRemote() {
        val decision = SyncMerge.decide(
            SyncEntry.deleted<String>(300L),
            SyncEntry.active("cloud ancien", 200L)
        )
        assertAction(MergeAction.DELETE_REMOTE, decision)
        assertEquals(300L, decision.source.timestampMs)
    }

    @Test
    fun remoteRecreationNewerThanLocalDeletionRevivesLocal() {
        val decision = SyncMerge.decide(
            SyncEntry.deleted<String>(200L),
            SyncEntry.active("recreation", 300L)
        )
        assertAction(MergeAction.PULL_REMOTE, decision)
        assertEquals("recreation", decision.source.value)
    }

    @Test
    fun remoteDeletionNewerThanLocalDeletesLocal() {
        val decision = SyncMerge.decide(
            SyncEntry.active("local", 200L),
            SyncEntry.deleted<String>(300L)
        )
        assertAction(MergeAction.DELETE_LOCAL, decision)
        assertEquals(300L, decision.source.timestampMs)
    }

    @Test
    fun localRecreationNewerThanRemoteDeletionPushesLocal() {
        val decision = SyncMerge.decide(
            SyncEntry.active("recreation locale", 300L),
            SyncEntry.deleted<String>(200L)
        )
        assertAction(MergeAction.PUSH_LOCAL, decision)
        assertEquals("recreation locale", decision.source.value)
    }

    @Test
    fun deletionWinsTimestampTieLocally() {
        val decision = SyncMerge.decide(
            SyncEntry.deleted<String>(100L),
            SyncEntry.active("concurrent", 100L)
        )
        assertAction(MergeAction.DELETE_REMOTE, decision)
    }

    @Test
    fun deletionWinsTimestampTieRemotely() {
        val decision = SyncMerge.decide(
            SyncEntry.active("concurrent", 100L),
            SyncEntry.deleted<String>(100L)
        )
        assertAction(MergeAction.DELETE_LOCAL, decision)
    }

    @Test
    fun identicalStatesDoNothing() {
        val active = SyncMerge.decide(
            SyncEntry.active("pareil", 100L),
            SyncEntry.active("pareil", 100L)
        )
        assertAction(MergeAction.NONE, active)
        val deleted = SyncMerge.decide(
            SyncEntry.deleted<String>(100L),
            SyncEntry.deleted(100L)
        )
        assertAction(MergeAction.NONE, deleted)
    }

    @Test
    fun localTombstoneWithoutRemoteDocumentStaysLocal() {
        val decision = SyncMerge.decide(
            SyncEntry.deleted<String>(100L),
            SyncEntry.absent()
        )
        assertAction(MergeAction.NONE, decision)
    }
}
