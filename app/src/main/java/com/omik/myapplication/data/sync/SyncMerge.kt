package com.omik.myapplication.data.sync

/**
 * État d'une donnée synchronisée (note, paroles, métadonnée) côté local ou cloud.
 * Une suppression est un état explicite horodaté (tombstone), pas une absence.
 */
data class SyncEntry<T>(
    val value: T?,
    val timestampMs: Long,
    val deleted: Boolean,
) {
    val exists: Boolean get() = deleted || value != null

    companion object {
        fun <T> absent(): SyncEntry<T> = SyncEntry(null, 0L, false)
        fun <T> active(value: T, timestampMs: Long): SyncEntry<T> = SyncEntry(value, timestampMs, false)
        fun <T> deleted(timestampMs: Long): SyncEntry<T> = SyncEntry(null, timestampMs, true)
    }
}

enum class MergeAction {
    NONE,
    PULL_REMOTE,
    PUSH_LOCAL,
    DELETE_LOCAL,
    DELETE_REMOTE,
}

data class MergeDecision<T>(val action: MergeAction, val source: SyncEntry<T>)

/**
 * Fusion déterministe « la modification la plus récente gagne », suppressions comprises.
 * En cas d'égalité d'horodatage, la suppression l'emporte pour éviter la résurrection
 * d'une donnée supprimée simultanément sur un autre appareil.
 */
object SyncMerge {

    fun <T> decide(local: SyncEntry<T>, remote: SyncEntry<T>): MergeDecision<T> {
        if (!local.exists && !remote.exists) return MergeDecision(MergeAction.NONE, local)

        if (remote.exists && !local.exists) {
            return if (remote.deleted) {
                MergeDecision(MergeAction.DELETE_LOCAL, remote)
            } else {
                MergeDecision(MergeAction.PULL_REMOTE, remote)
            }
        }

        if (local.exists && !remote.exists) {
            // Un tombstone local sans document distant est déjà satisfait ; on le conserve
            // pour continuer à protéger contre un ancien appareil qui repousserait la donnée.
            return if (local.deleted) {
                MergeDecision(MergeAction.NONE, local)
            } else {
                MergeDecision(MergeAction.PUSH_LOCAL, local)
            }
        }

        val localWins = when {
            local.timestampMs > remote.timestampMs -> true
            local.timestampMs < remote.timestampMs -> false
            local.deleted != remote.deleted -> local.deleted
            else -> true
        }

        if (localWins) {
            if (local.timestampMs == remote.timestampMs && local.deleted == remote.deleted) {
                return MergeDecision(MergeAction.NONE, local)
            }
            return if (local.deleted) {
                MergeDecision(MergeAction.DELETE_REMOTE, local)
            } else {
                MergeDecision(MergeAction.PUSH_LOCAL, local)
            }
        }

        return if (remote.deleted) {
            MergeDecision(MergeAction.DELETE_LOCAL, remote)
        } else {
            MergeDecision(MergeAction.PULL_REMOTE, remote)
        }
    }
}
