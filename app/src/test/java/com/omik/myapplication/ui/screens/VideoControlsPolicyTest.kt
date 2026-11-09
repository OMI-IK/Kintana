package com.omik.myapplication.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoControlsPolicyTest {
    @Test fun controlsAutoHideOnlyDuringPlaybackWhenNoDialogIsOpen() {
        assertEquals(true, shouldAutoHideVideoControls(isPlaying = true, dialogOpen = false))
        assertEquals(false, shouldAutoHideVideoControls(isPlaying = false, dialogOpen = false))
        assertEquals(false, shouldAutoHideVideoControls(isPlaying = true, dialogOpen = true))
        assertEquals(false, shouldAutoHideVideoControls(isPlaying = false, dialogOpen = true))
        assertEquals(3_000L, VIDEO_CONTROLS_AUTO_HIDE_DELAY_MS)
    }
}
