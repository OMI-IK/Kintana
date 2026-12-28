package com.omik.myapplication.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackCycleModeTest {
    @Test
    fun cyclesThroughAllFiveStatesAndWrapsBack() {
        val start = PlaybackCycleMode.SMART_SHUFFLE
        val s1 = start.next()
        val s2 = s1.next()
        val s3 = s2.next()
        val s4 = s3.next()
        val s5 = s4.next()

        assertEquals(PlaybackCycleMode.SHUFFLE, s1)
        assertEquals(PlaybackCycleMode.IN_ORDER, s2)
        assertEquals(PlaybackCycleMode.REPEAT_QUEUE, s3)
        assertEquals(PlaybackCycleMode.REPEAT_ONE, s4)
        assertEquals(PlaybackCycleMode.SMART_SHUFFLE, s5)
    }

    @Test
    fun mapsCombinedLegacyStatesCoherently() {
        assertEquals(
            PlaybackCycleMode.REPEAT_ONE,
            PlaybackCycleMode.from(ModeLecture.ALEATOIRE, ModeRepetition.REPETER_MORCEAU)
        )
        assertEquals(
            PlaybackCycleMode.REPEAT_QUEUE,
            PlaybackCycleMode.from(ModeLecture.ALEATOIRE, ModeRepetition.REPETER_FILE)
        )
        assertEquals(
            PlaybackCycleMode.SMART_SHUFFLE,
            PlaybackCycleMode.from(ModeLecture.SELON_MES_NOTES, ModeRepetition.DESACTIVEE)
        )
        assertEquals(
            PlaybackCycleMode.SHUFFLE,
            PlaybackCycleMode.from(ModeLecture.ALEATOIRE, ModeRepetition.DESACTIVEE)
        )
        assertEquals(
            PlaybackCycleMode.IN_ORDER,
            PlaybackCycleMode.from(ModeLecture.DANS_LORDRE, ModeRepetition.DESACTIVEE)
        )
    }
}
