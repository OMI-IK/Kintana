package com.omik.myapplication.player

/** Keeps an explicit UI queue-ownership request across a late service connection. */
internal class QueueControlHandoff {
    private var uiOwnsQueue = false
    val isUiOwnershipRequested: Boolean get() = uiOwnsQueue

    fun requestUiOwnership(releaseServiceQueue: () -> Unit) {
        uiOwnsQueue = true
        releaseServiceQueue()
    }

    fun onServiceConnected(releaseServiceQueue: () -> Unit) {
        if (uiOwnsQueue) releaseServiceQueue()
    }
}
