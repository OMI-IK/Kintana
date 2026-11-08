package com.omik.myapplication.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueControlHandoffTest {
    @Test
    fun requestMadeBeforeServiceConnectionIsAppliedWhenServiceConnects() {
        val handoff = QueueControlHandoff()
        var releases = 0

        // The ViewModel records the request while no service is available.
        assertFalse(handoff.isUiOwnershipRequested)
        handoff.requestUiOwnership { }
        assertTrue(handoff.isUiOwnershipRequested)
        handoff.onServiceConnected { releases++ }

        assertEquals(1, releases)
    }

    @Test
    fun requestMadeWithConnectedServiceReleasesItImmediatelyAndOnReconnect() {
        val handoff = QueueControlHandoff()
        var releases = 0

        handoff.requestUiOwnership { releases++ }
        handoff.onServiceConnected { releases++ }

        assertEquals(2, releases)
    }

    @Test
    fun serviceConnectionBeforeUiRequestDoesNotClearItsQueue() {
        val handoff = QueueControlHandoff()
        var releases = 0

        handoff.onServiceConnected { releases++ }
        assertEquals(0, releases)

        handoff.requestUiOwnership { releases++ }
        assertEquals(1, releases)
    }
}
