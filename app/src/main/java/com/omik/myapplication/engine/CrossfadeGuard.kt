package com.omik.myapplication.engine

/**
 * Protects a crossfade hand-off against stale callbacks and concurrent transitions.
 * A startOccurrence call identifies a playback occurrence, not merely a song.
 */
class CrossfadeGuard {
    data class Ticket(
        val serial: Long,
        val sourceMediaId: String,
        val queueRevision: Long
    )

    var currentMediaId: String? = null
        private set

    /** The active reservation, exposed for integrations that need to inspect it. */
    var reservation: Ticket? = null
        private set

    private var nextSerial = 0L
    private var endClaimed = false

    @Synchronized
    fun startOccurrence(mediaId: String) {
        currentMediaId = mediaId
        endClaimed = false
        reservation = null
    }

    @Synchronized
    fun reserve(sourceMediaId: String, queueRevision: Long): Ticket? {
        if (currentMediaId != sourceMediaId || endClaimed) return null

        val active = reservation
        if (active != null) {
            // A changed queue makes the old reservation stale and permits a fresh one.
            if (active.queueRevision == queueRevision) return null
            reservation = null
        }

        nextSerial += 1L
        val ticket = Ticket(nextSerial, sourceMediaId, queueRevision)
        reservation = ticket
        return ticket
    }

    @Synchronized
    fun isValid(ticket: Ticket, queueRevision: Long): Boolean {
        if (reservation != ticket || currentMediaId != ticket.sourceMediaId || endClaimed) {
            return false
        }
        if (ticket.queueRevision != queueRevision) {
            reservation = null
            return false
        }
        return true
    }

    @Synchronized
    fun commit(ticket: Ticket, queueRevision: Long, incomingMediaId: String): Boolean {
        if (!isValid(ticket, queueRevision)) return false
        reservation = null
        currentMediaId = incomingMediaId
        endClaimed = false
        return true
    }

    @Synchronized
    fun cancel() {
        reservation = null
    }

    @Synchronized
    fun claimEnd(mediaId: String): Boolean {
        if (currentMediaId != mediaId || endClaimed) return false
        endClaimed = true
        reservation = null
        return true
    }
}

/** Tracks fade progress from caller-measured elapsed time increments. */
class FadeProgress(durationMs: Long) {
    private val duration = durationMs.coerceAtLeast(0L)
    private var elapsed = 0L

    val fraction: Float
        get() = if (duration == 0L) 1f else elapsed.toFloat() / duration.toFloat()

    fun advance(elapsedMs: Long, bothPlaying: Boolean): Float {
        if (bothPlaying && duration > elapsed) {
            val increment = elapsedMs.coerceAtLeast(0L)
            elapsed += minOf(increment, duration - elapsed)
        }
        return fraction
    }
}
