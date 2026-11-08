package com.omik.myapplication

import com.omik.myapplication.data.video.resumablePosition
import com.omik.myapplication.data.video.videoProgressFraction
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoProgressTest {
    @Test fun savesEachInProgressPositionWithoutAssumingDurationIsKnown() {
        assertEquals(1_500L, resumablePosition(1_500L, 10_000L, false))
        assertEquals(1_500L, resumablePosition(1_500L, 0L, false))
        assertEquals(0L, resumablePosition(-7L, 10_000L, false))
    }

    @Test fun completedOrRestartedVideosAreNotResumable() {
        assertEquals(0L, resumablePosition(9_999L, 10_000L, true))
        assertEquals(0L, resumablePosition(10_000L, 10_000L, false))
        assertEquals(0L, resumablePosition(12_000L, 10_000L, false))
        assertEquals(0L, resumablePosition(0L, 10_000L, false))
    }

    @Test fun progressIndicatorRequiresKnownDurationAndIsClamped() {
        assertEquals(.25f, videoProgressFraction(250L, 1_000L), .0001f)
        assertEquals(0f, videoProgressFraction(250L, 0L), .0001f)
        assertEquals(0f, videoProgressFraction(-1L, 1_000L), .0001f)
        assertEquals(1f, videoProgressFraction(1_200L, 1_000L), .0001f)
    }
}
