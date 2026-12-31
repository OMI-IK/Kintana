package com.omik.myapplication.data.sync

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.SetOptions
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.metadata.ReleaseType
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.settings.LanguagePreference
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Synchronisation utilisateur → Firestore (compte KINTANA), SQLite restant le cache hors ligne.
 *
 * Structure :
 * - `users/{uid}/...`  : données PRIVÉES (notes, stats, playlists, paroles, métadonnées,
 *   catégories, classifications, préférences, profil). Lisible/écrivable par le seul propriétaire.
 * - `tracks/{trackKey}/communityRatings/{uid}` : UNIQUEMENT si l'utilisateur a accepté le
 *   partage communautaire — note + titre/artiste/album/durée. Jamais d'e-mail, jamais de paroles.
 *
 * Jamais envoyé : fichiers audio/vidéo, chemins et URIs locales (y compris `coverPath`),
 * clés API (Groq/Gemini), consentements (locaux à l'appareil).
 *
 * Sens de la synchro : **lire le cloud, fusionner localement, puis envoyer** le résultat fusionné.
 * - Notes/paroles/métadonnées : la modification la plus récente gagne (`ratedAt`/`updatedAt`),
 *   suppressions comprises grâce aux tombstones locales et distantes (`deleted = true`).
 * - Statistiques : fusion par maximum dans les deux sens (le compteur ne diminue jamais).
 * - Playlists et catégories : fusion par nom (union des titres).
 * - Préférences : la date `updatedAt` la plus récente gagne ; sur un nouvel appareil, les
 *   préférences du cloud sont restaurées avant tout envoi.
 * Les morceaux sans clé stable ([TrackKeys]) sont ignorés, jamais devinés.
 */
class FirestoreSyncRepository(
    context: Context,
    private val db: KintanaDb,
    private val preferences: PreferencesKintana,
) {
    private val firestore: FirebaseFirestore? = runCatching {
        val appContext = context.applicationContext
        val app = FirebaseApp.getApps(appContext).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseOptions.fromResource(appContext)?.let { FirebaseApp.initializeApp(appContext, it) }
        app?.let { firebaseApp ->
            FirebaseFirestore.getInstance(firebaseApp).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .build()
            }
        }
    }.getOrNull()

    val configured: Boolean = firestore != null

    data class SyncResult(val ok: Boolean, val message: String)

    private class IndexedSong(val song: Song, val trackKey: String)

    private data class RemotePrefs(val snapshot: PreferencesKintana.Snapshot, val updatedAt: Long)

    private data class FirestoreOp(
        val path: String,
        val fields: Map<String, Any>? = null,
        val merge: Boolean = true,
        val delete: Boolean = false,
    ) {
        companion object {
            fun set(path: String, fields: Map<String, Any>, merge: Boolean = true): FirestoreOp =
                FirestoreOp(path = path, fields = fields, merge = merge, delete = false)

            fun delete(path: String): FirestoreOp =
                FirestoreOp(path = path, fields = null, merge = true, delete = true)
        }
    }

    private fun indexSongs(songs: Collection<Song>): Map<Long, IndexedSong> =
        songs.mapNotNull { song ->
            TrackKeys.keyFor(song.title, song.artist, song.album, song.durationMs)
                ?.let { song.id to IndexedSong(song, it) }
        }.toMap()

    suspend fun sync(uid: String, songs: List<Song>, shareCommunity: Boolean): SyncResult =
        withContext(Dispatchers.IO) {
            val store = firestore ?: return@withContext SyncResult(
                false,
                "Firestore non configuré pour cette build (google-services.json absent). Les données restent sur l’appareil."
            )
            val indexed = indexSongs(songs)
            val byTrackKey = indexed.values.groupBy { it.trackKey }
            val songByTrackKey = byTrackKey.mapValues { (_, entries) -> entries.first().song }
            val now = System.currentTimeMillis()
            val ops = mutableListOf<FirestoreOp>()
            var pushedRatings = 0
            var pulledRatings = 0

            // ---------- 1. LECTURE DISTANTE (avant toute écriture) ----------
            val remoteRatingDocs = store.collection("users/$uid/ratings").get().awaitFirestore().documents
            val remoteStatsDocs = store.collection("users/$uid/stats").get().awaitFirestore().documents
            val remoteLyricsDocs = store.collection("users/$uid/lyrics").get().awaitFirestore().documents
            val remoteOverrideDocs = store.collection("users/$uid/overrides").get().awaitFirestore().documents
            val remotePlaylistDocs = store.collection("users/$uid/playlists").get().awaitFirestore().documents
            val remoteCategoryDocs = store.collection("users/$uid/categories").get().awaitFirestore().documents
            val remotePrefs = store.document("users/$uid/prefs/main").get().awaitFirestore().toRemotePrefs()

            // ---------- 2. FUSION LOCALE : notes + miroir communautaire ----------
            val remoteRatings = remoteRatingDocs.mapNotNull { doc ->
                remoteRatingEntry(doc)?.let { doc.id to it }
            }.toMap()
            val localRatings = db.getAllRatingRecords().associateBy { it.songId }
            val localRatingDeletions = db.getTombstones(KintanaDb.TOMBSTONE_RATING)
            for (trackKey in songByTrackKey.keys + remoteRatings.keys) {
                val song = songByTrackKey[trackKey] ?: continue
                val record = localRatings[song.id]
                val localDeletedAt = localRatingDeletions[song.id]
                val localEntry = when {
                    record != null && record.rating > 0f ->
                        SyncEntry.active(record.rating, record.timestamp)
                    localDeletedAt != null -> SyncEntry.deleted<Float>(localDeletedAt)
                    else -> SyncEntry.absent()
                }
                val remoteEntry = remoteRatings[trackKey] ?: SyncEntry.absent()
                val decision = SyncMerge.decide(localEntry, remoteEntry)
                when (decision.action) {
                    MergeAction.PULL_REMOTE -> {
                        val rating = decision.source.value ?: continue
                        db.setRating(song.id, rating, decision.source.timestampMs)
                        pulledRatings++
                    }
                    MergeAction.DELETE_LOCAL -> {
                        db.setRating(song.id, 0f, decision.source.timestampMs)
                    }
                    MergeAction.PUSH_LOCAL -> {
                        val rating = decision.source.value ?: continue
                        val ts = decision.source.timestampMs
                        ops += FirestoreOp.set(
                            "users/$uid/ratings/$trackKey",
                            trackFields(song) + mapOf(
                                "rating" to rating.toDouble(),
                                "ratedAt" to ts,
                                "deleted" to false,
                            )
                        )
                        pushedRatings++
                    }
                    MergeAction.DELETE_REMOTE -> {
                        val ts = decision.source.timestampMs
                        ops += FirestoreOp.set(
                            "users/$uid/ratings/$trackKey",
                            trackFields(song) + mapOf(
                                "rating" to 0.0,
                                "ratedAt" to ts,
                                "deleted" to true,
                            )
                        )
                        ops += FirestoreOp.delete("tracks/$trackKey/communityRatings/$uid")
                    }
                    MergeAction.NONE -> Unit
                }

                // Miroir communautaire : toujours écrit pour une note active si le partage est actif
                // (y compris pour les notes déjà synchronisées ou tout juste récupérées).
                val activeAfterMerge: Pair<Float, Long>? = when (decision.action) {
                    MergeAction.PULL_REMOTE, MergeAction.PUSH_LOCAL ->
                        decision.source.value?.let { it to decision.source.timestampMs }
                    MergeAction.NONE ->
                        if (!localEntry.deleted) localEntry.value?.let { it to localEntry.timestampMs } else null
                    MergeAction.DELETE_LOCAL, MergeAction.DELETE_REMOTE -> null
                }
                if (shareCommunity && activeAfterMerge != null) {
                    val (rating, ts) = activeAfterMerge
                    ops += FirestoreOp.set(
                        "tracks/$trackKey/communityRatings/$uid",
                        trackFields(song) + mapOf(
                            "rating" to rating.toDouble(),
                            "updatedAt" to ts,
                        )
                    )
                }
            }

            // ---------- 3. FUSION LOCALE : statistiques (maximum dans les deux sens) ----------
            for (doc in remoteStatsDocs) {
                val song = songByTrackKey[doc.id] ?: continue
                db.fusionnerStats(
                    song.id,
                    (doc.getLong("playCount") ?: 0L).toInt(),
                    doc.getLong("lastPlayedAt") ?: 0L
                )
            }
            for ((songId, stats) in db.getAllStats()) {
                val entry = indexed[songId] ?: continue
                ops += FirestoreOp.set(
                    "users/$uid/stats/${entry.trackKey}",
                    trackFields(entry.song) + mapOf(
                        "playCount" to stats.first,
                        "lastPlayedAt" to stats.second,
                    )
                )
            }

            // ---------- 4. FUSION LOCALE : paroles (date du cloud conservée) ----------
            val remoteLyrics = remoteLyricsDocs.mapNotNull { doc ->
                remoteLyricsEntry(doc)?.let { doc.id to it }
            }.toMap()
            val localLyrics = db.getAllLyricsRecords().associateBy { it.songId }
            val localLyricsDeletions = db.getTombstones(KintanaDb.TOMBSTONE_LYRICS)
            for (trackKey in songByTrackKey.keys + remoteLyrics.keys) {
                val song = songByTrackKey[trackKey] ?: continue
                val record = localLyrics[song.id]
                val localDeletedAt = localLyricsDeletions[song.id]
                val localEntry = when {
                    record != null -> SyncEntry.active(record.content, record.updatedAt)
                    localDeletedAt != null -> SyncEntry.deleted<String>(localDeletedAt)
                    else -> SyncEntry.absent()
                }
                val remoteEntry = remoteLyrics[trackKey] ?: SyncEntry.absent()
                val decision = SyncMerge.decide(localEntry, remoteEntry)
                when (decision.action) {
                    MergeAction.PULL_REMOTE -> {
                        val content = decision.source.value ?: continue
                        db.setLyrics(song.id, content, decision.source.timestampMs)
                    }
                    MergeAction.DELETE_LOCAL -> {
                        db.supprimerLyrics(song.id, decision.source.timestampMs)
                    }
                    MergeAction.PUSH_LOCAL -> {
                        val content = decision.source.value ?: continue
                        ops += FirestoreOp.set(
                            "users/$uid/lyrics/$trackKey",
                            mapOf(
                                "content" to content,
                                "updatedAt" to decision.source.timestampMs,
                                "deleted" to false,
                            ),
                            merge = false
                        )
                    }
                    MergeAction.DELETE_REMOTE -> {
                        ops += FirestoreOp.set(
                            "users/$uid/lyrics/$trackKey",
                            mapOf(
                                "content" to "",
                                "updatedAt" to decision.source.timestampMs,
                                "deleted" to true,
                            ),
                            merge = false
                        )
                    }
                    MergeAction.NONE -> Unit
                }
            }

            // ---------- 5. FUSION LOCALE : métadonnées (pochette locale et releaseType conservés) ----------
            val remoteOverrides = remoteOverrideDocs.mapNotNull { doc ->
                remoteOverrideEntry(doc)?.let { doc.id to it }
            }.toMap()
            val localOverrides = db.getAllOverrideRecords().associateBy { it.songId }
            val localOverrideDeletions = db.getTombstones(KintanaDb.TOMBSTONE_OVERRIDE)
            for (trackKey in songByTrackKey.keys + remoteOverrides.keys) {
                val song = songByTrackKey[trackKey] ?: continue
                val record = localOverrides[song.id]
                val localDeletedAt = localOverrideDeletions[song.id]
                val localEntry = when {
                    record != null -> SyncEntry.active(record.override, record.updatedAt)
                    localDeletedAt != null -> SyncEntry.deleted<KintanaDb.MetadataOverride>(localDeletedAt)
                    else -> SyncEntry.absent()
                }
                val remoteEntry = remoteOverrides[trackKey] ?: SyncEntry.absent()
                val decision = SyncMerge.decide(localEntry, remoteEntry)
                when (decision.action) {
                    MergeAction.PULL_REMOTE -> {
                        val override = decision.source.value ?: continue
                        db.applyRemoteMetadataOverride(
                            song.id,
                            override.title,
                            override.artist,
                            override.album,
                            override.genre,
                            override.releaseType,
                            decision.source.timestampMs
                        )
                    }
                    MergeAction.DELETE_LOCAL -> {
                        db.clearMetadataOverride(song.id, decision.source.timestampMs)
                    }
                    MergeAction.PUSH_LOCAL -> {
                        val override = decision.source.value ?: continue
                        val fields = mutableMapOf<String, Any>(
                            "updatedAt" to decision.source.timestampMs,
                            "deleted" to false,
                        )
                        override.title?.let { fields["title"] = it }
                        override.artist?.let { fields["artist"] = it }
                        override.album?.let { fields["album"] = it }
                        override.genre?.let { fields["genre"] = it }
                        override.releaseType?.let { fields["releaseType"] = it.name }
                        ops += FirestoreOp.set(
                            "users/$uid/overrides/$trackKey",
                            fields,
                            merge = false
                        )
                    }
                    MergeAction.DELETE_REMOTE -> {
                        ops += FirestoreOp.set(
                            "users/$uid/overrides/$trackKey",
                            mapOf(
                                "updatedAt" to decision.source.timestampMs,
                                "deleted" to true,
                            ),
                            merge = false
                        )
                    }
                    MergeAction.NONE -> Unit
                }
            }

            // ---------- 6. FUSION LOCALE : playlists et catégories (union des titres) ----------
            val localPlaylistsByName = db.getPlaylists().associateBy({ it.second.lowercase() }, { it.first })
            for (doc in remotePlaylistDocs) {
                val name = doc.getString("name") ?: continue
                val songIds = doc.get("trackKeys").toStringList()
                    .flatMap { key -> byTrackKey[key].orEmpty().map { it.song.id } }.distinct()
                if (songIds.isEmpty()) continue
                val localId = localPlaylistsByName[name.lowercase()] ?: db.creerPlaylist(name)
                val existing = db.getChansonsPlaylist(localId).toSet()
                songIds.filterNot { it in existing }.forEach { db.ajouterChansonPlaylist(localId, it) }
            }
            for ((playlistId, name) in db.getPlaylists()) {
                val trackKeys = db.getChansonsPlaylist(playlistId)
                    .mapNotNull { indexed[it]?.trackKey }.distinct()
                ops += FirestoreOp.set(
                    "users/$uid/playlists/${playlistDocId(name)}",
                    mapOf("name" to name, "trackKeys" to trackKeys, "updatedAt" to now)
                )
            }

            val localCategoriesByName = db.getCustomCategories().associateBy { it.name.lowercase() }
            for (doc in remoteCategoryDocs) {
                val name = doc.getString("name") ?: continue
                val category = localCategoriesByName[name.lowercase()]
                    ?: db.creerCategoriePersonnalisee(name) ?: continue
                doc.get("trackKeys").toStringList()
                    .flatMap { key -> byTrackKey[key].orEmpty().map { it.song.id } }.distinct()
                    .forEach { songId -> db.ajouterChansonCategorie(category.id, songId) }
            }
            val categoryTracksLocal = db.getCustomCategoryTracks()
            for (category in db.getCustomCategories()) {
                val trackKeys = categoryTracksLocal[category.id].orEmpty()
                    .mapNotNull { indexed[it]?.trackKey }.distinct()
                ops += FirestoreOp.set(
                    "users/$uid/categories/${playlistDocId(category.name)}",
                    mapOf("name" to category.name, "trackKeys" to trackKeys, "updatedAt" to now)
                )
            }

            // ---------- 7. FUSION LOCALE : préférences (la date la plus récente gagne) ----------
            var prefsUpdatedAt = preferences.prefsUpdatedAt.value
            if (remotePrefs != null) {
                val remoteWins = when {
                    prefsUpdatedAt == 0L ->
                        // Nouvel appareil (jamais synchronisé) : restaurer le cloud avant d'envoyer.
                        // Appareil déjà synchronisé avant le suivi des dates : conserver son local.
                        preferences.derniereSynchroMs.value == 0L
                    else -> remotePrefs.updatedAt > prefsUpdatedAt
                }
                if (remoteWins) {
                    preferences.restore(
                        remotePrefs.snapshot,
                        replaceCurrentWithUserApproval = true,
                        updatedAtMs = remotePrefs.updatedAt
                    )
                    prefsUpdatedAt = remotePrefs.updatedAt
                }
            }
            val snap = preferences.snapshot()
            val prefsTimestamp = if (prefsUpdatedAt > 0L) prefsUpdatedAt else now

            // ---------- 8. ENVOI DU RÉSULTAT FUSIONNÉ ----------
            ops += FirestoreOp.set(
                "users/$uid",
                mapOf(
                    "language" to snap.language.name,
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "updatedAt" to now,
                )
            )
            ops += FirestoreOp.set(
                "users/$uid/prefs/main",
                mapOf(
                    "themeMode" to snap.themeMode.name,
                    "language" to snap.language.name,
                    "crossfadeActif" to snap.crossfadeActif,
                    "crossfadeDureeSec" to snap.crossfadeDureeSec,
                    "ponderationNotes" to snap.ponderationNotes.toDouble(),
                    "antiRepetition" to snap.antiRepetition,
                    "decouvertePrioritaire" to snap.decouvertePrioritaire,
                    "equalizerEnabled" to snap.equalizerEnabled,
                    "equalizerBandsDb" to snap.equalizerBandsDb.map { it.toDouble() },
                    "updatedAt" to prefsTimestamp,
                )
            )

            commitOps(store, ops)
            if (prefsTimestamp > preferences.prefsUpdatedAt.value) {
                preferences.setPreferencesUpdatedAt(prefsTimestamp)
            }

            SyncResult(
                true,
                "Synchronisation terminée : $pushedRatings note(s) envoyée(s), $pulledRatings récupérée(s). " +
                    "Les fichiers audio restent sur cet appareil."
            )
        }

    /** Envoi immédiat d'une note (saisie en cours), si la synchro est activée. */
    suspend fun pushRating(
        uid: String,
        song: Song,
        rating: Float,
        timestampMs: Long,
        shareCommunity: Boolean
    ) {
        val store = firestore ?: return
        val trackKey = TrackKeys.keyFor(song.title, song.artist, song.album, song.durationMs) ?: return
        val ts = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            if (rating <= 0f) {
                // Tombstone privé au lieu d'une suppression sèche : les autres appareils
                // savent que la suppression est plus récente que leur ancienne note.
                store.document("users/$uid/ratings/$trackKey").set(
                    trackFields(song) + mapOf(
                        "rating" to 0.0,
                        "ratedAt" to ts,
                        "deleted" to true,
                    ),
                    SetOptions.merge()
                ).awaitFirestore()
                store.document("tracks/$trackKey/communityRatings/$uid").delete().awaitFirestore()
                return@withContext
            }
            store.document("users/$uid/ratings/$trackKey").set(
                trackFields(song) + mapOf(
                    "rating" to rating.toDouble(),
                    "ratedAt" to ts,
                    "deleted" to false,
                ),
                SetOptions.merge()
            ).awaitFirestore()
            if (shareCommunity) {
                store.document("tracks/$trackKey/communityRatings/$uid").set(
                    trackFields(song) + mapOf(
                        "rating" to rating.toDouble(),
                        "updatedAt" to ts,
                    ),
                    SetOptions.merge()
                ).awaitFirestore()
            }
        }
    }

    /**
     * Recommandations famille calculées sur l'appareil à partir des notes partagées
     * (collectionGroup `communityRatings`, lecture seule, limite de sécurité).
     * Aucune donnée ne repart vers le serveur depuis ce calcul.
     */
    suspend fun recommandationsCommunautaires(uid: String, songs: List<Song>): List<Song> {
        val store = firestore ?: return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                val indexed = indexSongs(songs)
                val byTrackKey = indexed.values.groupBy { it.trackKey }
                // Les notes privées de l'utilisateur sont relues depuis sa collection ratings.
                val privateRatings = mutableMapOf<String, Float>()
                store.collection("users/$uid/ratings").get().awaitFirestore().documents.forEach { doc ->
                    if (doc.getBoolean("deleted") == true) return@forEach
                    doc.getDouble("rating")?.toFloat()?.takeIf { it > 0f }?.let { privateRatings[doc.id] = it }
                }
                // tracks/{trackKey}/communityRatings/{uid} : id du doc = uid, parent.parent = le morceau.
                val community = store.collectionGroup("communityRatings").limit(COMMUNITY_LIMIT)
                    .get().awaitFirestore().documents.mapNotNull { doc ->
                    val trackKey = doc.reference.parent.parent?.id ?: return@mapNotNull null
                    val rating = doc.getDouble("rating")?.toFloat() ?: return@mapNotNull null
                    CommunityRating(userId = doc.id, trackKey = trackKey, rating = rating)
                }
                val picks = CommunityRecommender.recommend(privateRatings, community, uid)
                picks.mapNotNull { (trackKey, _) -> byTrackKey[trackKey]?.singleOrNull()?.song }
            }.getOrElse { emptyList() }
        }
    }

    private fun remoteRatingEntry(doc: DocumentSnapshot): SyncEntry<Float>? {
        val deleted = doc.getBoolean("deleted") ?: false
        val ratedAt = doc.getLong("ratedAt") ?: 0L
        if (deleted) return SyncEntry.deleted(ratedAt)
        val rating = doc.getDouble("rating")?.toFloat() ?: return null
        if (rating <= 0f) return null
        return SyncEntry.active(rating, ratedAt)
    }

    private fun remoteLyricsEntry(doc: DocumentSnapshot): SyncEntry<String>? {
        val deleted = doc.getBoolean("deleted") ?: false
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        if (deleted) return SyncEntry.deleted(updatedAt)
        val content = doc.getString("content") ?: return null
        return SyncEntry.active(content, updatedAt)
    }

    private fun remoteOverrideEntry(doc: DocumentSnapshot): SyncEntry<KintanaDb.MetadataOverride>? {
        val deleted = doc.getBoolean("deleted") ?: false
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        if (deleted) return SyncEntry.deleted(updatedAt)
        val override = KintanaDb.MetadataOverride(
            title = doc.getString("title"),
            artist = doc.getString("artist"),
            album = doc.getString("album"),
            genre = doc.getString("genre"),
            coverPath = null,
            releaseType = ReleaseType.fromStorage(doc.getString("releaseType"))
        )
        return SyncEntry.active(override, updatedAt)
    }

    private suspend fun commitOps(store: FirebaseFirestore, ops: List<FirestoreOp>) {
        if (ops.isEmpty()) return
        for (chunk in ops.chunked(BATCH_SIZE)) {
            val batch = store.batch()
            for (op in chunk) {
                val ref = store.document(op.path)
                if (op.delete) {
                    batch.delete(ref)
                } else if (op.merge) {
                    batch.set(ref, op.fields ?: emptyMap<String, Any>(), SetOptions.merge())
                } else {
                    batch.set(ref, op.fields ?: emptyMap<String, Any>())
                }
            }
            batch.commit().awaitFirestore()
        }
    }

    private fun trackFields(song: Song): Map<String, Any> = mapOf(
        "title" to song.title,
        "artist" to song.artist,
        "album" to song.album,
        "durationMs" to song.durationMs,
    )

    private fun playlistDocId(name: String): String {
        val normalized = TrackKeys.normalize(name) ?: "sans-nom"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun DocumentSnapshot.toRemotePrefs(): RemotePrefs? {
        if (!exists()) return null
        val theme = ThemeMode.entries.firstOrNull { it.name == getString("themeMode") } ?: return null
        val rawBands = (get("equalizerBandsDb") as? List<*>)
            ?.mapNotNull { (it as? Number)?.toFloat() }
            .orEmpty()
        val bands = List(PreferencesKintana.EQUALIZER_BAND_COUNT) { index ->
            (rawBands.getOrNull(index) ?: 0f)
                .coerceIn(PreferencesKintana.EQUALIZER_MIN_DB, PreferencesKintana.EQUALIZER_MAX_DB)
        }
        val ponderation = (getDouble("ponderationNotes") ?: 1.0).toFloat()
            .takeIf { it.isFinite() } ?: 1f
        val snapshot = PreferencesKintana.Snapshot(
            themeMode = theme,
            crossfadeActif = getBoolean("crossfadeActif") ?: false,
            crossfadeDureeSec = ((getLong("crossfadeDureeSec") ?: 4L).toInt())
                .coerceIn(PreferencesKintana.DUREE_CROSSFADE_MIN, PreferencesKintana.DUREE_CROSSFADE_MAX),
            ponderationNotes = ponderation.coerceIn(0f, 2f),
            antiRepetition = getBoolean("antiRepetition") ?: true,
            decouvertePrioritaire = getBoolean("decouvertePrioritaire") ?: true,
            language = LanguagePreference.fromStored(getString("language")),
            equalizerEnabled = getBoolean("equalizerEnabled") ?: false,
            equalizerBandsDb = bands,
        )
        return RemotePrefs(snapshot, getLong("updatedAt") ?: 0L)
    }

    private fun Any?.toStringList(): List<String> =
        (this as? List<*>)?.mapNotNull { it as? String }.orEmpty()

    companion object {
        private const val BATCH_SIZE = 400
        private const val COMMUNITY_LIMIT = 2000L
    }
}

private suspend fun <T> Task<T>.awaitFirestore(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Firestore failed"))
    }
}
