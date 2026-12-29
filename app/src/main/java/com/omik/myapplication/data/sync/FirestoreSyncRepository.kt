package com.omik.myapplication.data.sync

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.SetOptions
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.model.Song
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
 * Fusion : par horodatage (`ratedAt`/`updatedAt`/`lastPlayedAt` le plus récent gagne) ;
 * les playlists et catégories sont fusionnées par nom (union des titres) ; les statistiques
 * par maximum. Les morceaux sans clé stable ([TrackKeys]) sont ignorés, jamais devinés.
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
            val now = System.currentTimeMillis()
            var pushedRatings = 0

            // ---------- PUSH : profil + préférences ----------
            store.document("users/$uid").set(
                mapOf(
                    "language" to preferences.languagePreference.value.name,
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "updatedAt" to now,
                ),
                SetOptions.merge()
            ).awaitFirestore()

            val snap = preferences.snapshot()
            store.document("users/$uid/prefs/main").set(
                mapOf(
                    "themeMode" to snap.themeMode.name,
                    "language" to preferences.languagePreference.value.name,
                    "crossfadeActif" to snap.crossfadeActif,
                    "crossfadeDureeSec" to snap.crossfadeDureeSec,
                    "ponderationNotes" to snap.ponderationNotes.toDouble(),
                    "antiRepetition" to snap.antiRepetition,
                    "decouvertePrioritaire" to snap.decouvertePrioritaire,
                    "equalizerEnabled" to preferences.equalizerEnabled.value,
                    "equalizerBandsDb" to preferences.equalizerBandsDb.value.map { it.toDouble() },
                    "updatedAt" to now,
                ),
                SetOptions.merge()
            ).awaitFirestore()

            // ---------- PUSH : notes (+ miroir communautaire si accord) ----------
            val ratingRecords = db.getAllRatingRecords()
            for (chunk in ratingRecords.chunked(BATCH_SIZE)) {
                val batch = store.batch()
                for (record in chunk) {
                    val entry = indexed[record.songId] ?: continue
                    if (record.rating <= 0f) continue
                    batch.set(
                        store.document("users/$uid/ratings/${entry.trackKey}"),
                        trackFields(entry.song) + mapOf(
                            "rating" to record.rating.toDouble(),
                            "ratedAt" to record.timestamp,
                        ),
                        SetOptions.merge()
                    )
                    if (shareCommunity) {
                        batch.set(
                            store.document("tracks/${entry.trackKey}/communityRatings/$uid"),
                            trackFields(entry.song) + mapOf(
                                "rating" to record.rating.toDouble(),
                                "updatedAt" to record.timestamp,
                            ),
                            SetOptions.merge()
                        )
                    }
                    pushedRatings++
                }
                batch.commit().awaitFirestore()
            }

            // ---------- PUSH : statistiques d'écoute ----------
            for (chunk in db.getAllStats().entries.chunked(BATCH_SIZE)) {
                val batch = store.batch()
                for ((songId, stats) in chunk) {
                    val entry = indexed[songId] ?: continue
                    batch.set(
                        store.document("users/$uid/stats/${entry.trackKey}"),
                        trackFields(entry.song) + mapOf(
                            "playCount" to stats.first,
                            "lastPlayedAt" to stats.second,
                        ),
                        SetOptions.merge()
                    )
                }
                batch.commit().awaitFirestore()
            }

            // ---------- PUSH : paroles (privées uniquement, jamais partagées) ----------
            for (chunk in db.getAllLyricsRecords().chunked(BATCH_SIZE)) {
                val batch = store.batch()
                for (record in chunk) {
                    val entry = indexed[record.songId] ?: continue
                    batch.set(
                        store.document("users/$uid/lyrics/${entry.trackKey}"),
                        mapOf("content" to record.content, "updatedAt" to record.updatedAt),
                        SetOptions.merge()
                    )
                }
                batch.commit().awaitFirestore()
            }

            // ---------- PUSH : métadonnées corrigées (coverPath = chemin local, jamais envoyé) ----------
            for (chunk in db.getAllOverrideRecords().chunked(BATCH_SIZE)) {
                val batch = store.batch()
                for (record in chunk) {
                    val entry = indexed[record.songId] ?: continue
                    val fields = mutableMapOf<String, Any>("updatedAt" to record.updatedAt)
                    record.override.title?.let { fields["title"] = it }
                    record.override.artist?.let { fields["artist"] = it }
                    record.override.album?.let { fields["album"] = it }
                    record.override.genre?.let { fields["genre"] = it }
                    batch.set(store.document("users/$uid/overrides/${entry.trackKey}"), fields, SetOptions.merge())
                }
                batch.commit().awaitFirestore()
            }

            // ---------- PUSH : playlists (par nom, union des titres) ----------
            for ((playlistId, name) in db.getPlaylists()) {
                val trackKeys = db.getChansonsPlaylist(playlistId).mapNotNull { indexed[it]?.trackKey }.distinct()
                store.document("users/$uid/playlists/${playlistDocId(name)}").set(
                    mapOf("name" to name, "trackKeys" to trackKeys, "updatedAt" to now),
                    SetOptions.merge()
                ).awaitFirestore()
            }

            // ---------- PUSH : catégories personnalisées ----------
            val categoryTracksLocal = db.getCustomCategoryTracks()
            for (category in db.getCustomCategories()) {
                val trackKeys = categoryTracksLocal[category.id].orEmpty()
                    .mapNotNull { indexed[it]?.trackKey }.distinct()
                store.document("users/$uid/categories/${playlistDocId(category.name)}").set(
                    mapOf("name" to category.name, "trackKeys" to trackKeys, "updatedAt" to now),
                    SetOptions.merge()
                ).awaitFirestore()
            }

            // ---------- PULL : notes (le plus récent gagne) ----------
            val byTrackKey = indexed.values.groupBy { it.trackKey }
            val localRatings = db.getAllRatingRecords().associateBy { it.songId }
            var pulledRatings = 0
            store.collection("users/$uid/ratings").get().awaitFirestore().documents.forEach { doc ->
                val entry = byTrackKey[doc.id]?.singleOrNull() ?: return@forEach
                val rating = doc.getDouble("rating")?.toFloat() ?: return@forEach
                val ratedAt = doc.getLong("ratedAt") ?: 0L
                val localTs = localRatings[entry.song.id]?.timestamp ?: 0L
                if (ratedAt > localTs && rating > 0f) {
                    db.setRating(entry.song.id, rating, ratedAt)
                    pulledRatings++
                }
            }

            // ---------- PULL : statistiques (fusion par maximum) ----------
            store.collection("users/$uid/stats").get().awaitFirestore().documents.forEach { doc ->
                val entry = byTrackKey[doc.id]?.singleOrNull() ?: return@forEach
                db.fusionnerStats(
                    entry.song.id,
                    (doc.getLong("playCount") ?: 0L).toInt(),
                    doc.getLong("lastPlayedAt") ?: 0L
                )
            }

            // ---------- PULL : paroles et métadonnées (le plus récent gagne) ----------
            val localLyrics = db.getAllLyricsRecords().associateBy { it.songId }
            store.collection("users/$uid/lyrics").get().awaitFirestore().documents.forEach { doc ->
                val entry = byTrackKey[doc.id]?.singleOrNull() ?: return@forEach
                val updatedAt = doc.getLong("updatedAt") ?: 0L
                val content = doc.getString("content") ?: return@forEach
                if (updatedAt > (localLyrics[entry.song.id]?.updatedAt ?: 0L)) {
                    db.setLyrics(entry.song.id, content)
                }
            }
            val localOverrides = db.getAllOverrideRecords().associateBy { it.songId }
            store.collection("users/$uid/overrides").get().awaitFirestore().documents.forEach { doc ->
                val entry = byTrackKey[doc.id]?.singleOrNull() ?: return@forEach
                val updatedAt = doc.getLong("updatedAt") ?: 0L
                if (updatedAt > (localOverrides[entry.song.id]?.updatedAt ?: 0L)) {
                    db.setMetadataOverride(
                        entry.song.id,
                        doc.getString("title"), doc.getString("artist"),
                        doc.getString("album"), doc.getString("genre"),
                        coverPath = null
                    )
                }
            }

            // ---------- PULL : playlists et catégories (création si absentes, union des titres) ----------
            val localPlaylistsByName = db.getPlaylists().associateBy({ it.second.lowercase() }, { it.first })
            store.collection("users/$uid/playlists").get().awaitFirestore().documents.forEach { doc ->
                val name = doc.getString("name") ?: return@forEach
                val songIds = doc.get("trackKeys").toStringList()
                    .flatMap { key -> byTrackKey[key].orEmpty().map { it.song.id } }.distinct()
                if (songIds.isEmpty()) return@forEach
                val localId = localPlaylistsByName[name.lowercase()] ?: db.creerPlaylist(name)
                val existing = db.getChansonsPlaylist(localId).toSet()
                songIds.filterNot { it in existing }.forEach { db.ajouterChansonPlaylist(localId, it) }
            }

            val localCategoriesByName = db.getCustomCategories().associateBy { it.name.lowercase() }
            store.collection("users/$uid/categories").get().awaitFirestore().documents.forEach { doc ->
                val name = doc.getString("name") ?: return@forEach
                val category = localCategoriesByName[name.lowercase()]
                    ?: db.creerCategoriePersonnalisee(name) ?: return@forEach
                doc.get("trackKeys").toStringList()
                    .flatMap { key -> byTrackKey[key].orEmpty().map { it.song.id } }.distinct()
                    .forEach { songId -> db.ajouterChansonCategorie(category.id, songId) }
            }

            // ---------- PULL : préférences (premier appareil seulement, pour ne pas écraser les réglages locaux) ----------
            if (preferences.derniereSynchroMs.value == 0L) {
                store.document("users/$uid/prefs/main").get().awaitFirestore().toRemotePrefs()?.let { remote ->
                    preferences.restore(remote, replaceCurrentWithUserApproval = true)
                }
            }

            SyncResult(
                true,
                "Synchronisation terminée : $pushedRatings note(s) envoyée(s), $pulledRatings récupérée(s). " +
                    "Les fichiers audio restent sur cet appareil."
            )
        }

    /** Envoi immédiat d'une note (saisie en cours), si la synchro est activée. */
    suspend fun pushRating(uid: String, song: Song, rating: Float, timestampMs: Long, shareCommunity: Boolean) {
        val store = firestore ?: return
        val trackKey = TrackKeys.keyFor(song.title, song.artist, song.album, song.durationMs) ?: return
        withContext(Dispatchers.IO) {
            if (rating <= 0f) {
                store.document("users/$uid/ratings/$trackKey").delete().awaitFirestore()
                if (shareCommunity) store.document("tracks/$trackKey/communityRatings/$uid").delete().awaitFirestore()
                return@withContext
            }
            store.document("users/$uid/ratings/$trackKey").set(
                trackFields(song) + mapOf("rating" to rating.toDouble(), "ratedAt" to timestampMs),
                SetOptions.merge()
            ).awaitFirestore()
            if (shareCommunity) {
                store.document("tracks/$trackKey/communityRatings/$uid").set(
                    trackFields(song) + mapOf("rating" to rating.toDouble(), "updatedAt" to timestampMs),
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
                    doc.getDouble("rating")?.toFloat()?.let { privateRatings[doc.id] = it }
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

    private fun DocumentSnapshot.toRemotePrefs(): PreferencesKintana.Snapshot? {
        if (!exists()) return null
        val theme = ThemeMode.entries.firstOrNull { it.name == getString("themeMode") } ?: return null
        return PreferencesKintana.Snapshot(
            themeMode = theme,
            crossfadeActif = getBoolean("crossfadeActif") ?: false,
            crossfadeDureeSec = (getLong("crossfadeDureeSec") ?: 4L).toInt(),
            ponderationNotes = (getDouble("ponderationNotes") ?: 1.0).toFloat(),
            antiRepetition = getBoolean("antiRepetition") ?: true,
            decouvertePrioritaire = getBoolean("decouvertePrioritaire") ?: true,
        )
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
