package com.omik.myapplication.data.settings

import android.content.Context
import com.omik.myapplication.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Réglages persistants de KINTANA.
 *
 * Toutes les valeurs sont enregistrées dans SharedPreferences et exposées
 * sous forme de StateFlow pour que l'interface se mette à jour immédiatement.
 */
class PreferencesKintana(context: Context) {
    data class PlaybackQueueSnapshot(
        val songIds: List<Long>,
        val currentIndex: Int,
        val label: String,
        val manualQueue: Boolean = false
    )


    data class Snapshot(
        val themeMode: ThemeMode,
        val crossfadeActif: Boolean,
        val crossfadeDureeSec: Int,
        val ponderationNotes: Float,
        val antiRepetition: Boolean,
        val decouvertePrioritaire: Boolean,
        val language: LanguagePreference = LanguagePreference.FRANCAIS,
        val equalizerEnabled: Boolean = false,
        val equalizerBandsDb: List<Float> = List(PreferencesKintana.EQUALIZER_BAND_COUNT) { 0f }
    )

    private val prefs = context.applicationContext
        .getSharedPreferences(NOM_FICHIER, Context.MODE_PRIVATE)
    private val networkPrefs = context.applicationContext
        .getSharedPreferences(NOM_FICHIER_RESEAU, Context.MODE_PRIVATE)

    // Assistant affiché une seule fois après la mise à jour (voir ONBOARDING_VERSION).
    private val _onboardingSeenVersion = MutableStateFlow(prefs.getInt(CLE_ONBOARDING_SEEN, 0))
    val onboardingSeenVersion: StateFlow<Int> = _onboardingSeenVersion.asStateFlow()

    // Consentements cloud : synchro privée Firestore et partage communautaire (notes + titres seulement).
    // Locaux à cet appareil, jamais copiés dans les préférences synchronisées.
    private val _cloudSyncActif = MutableStateFlow(prefs.getBoolean(CLE_CLOUD_SYNC, false))
    val cloudSyncActif: StateFlow<Boolean> = _cloudSyncActif.asStateFlow()

    private val _partageCommunauteActif = MutableStateFlow(prefs.getBoolean(CLE_PARTAGE_COMMUNAUTE, false))
    val partageCommunauteActif: StateFlow<Boolean> = _partageCommunauteActif.asStateFlow()

    private val _derniereSynchroMs = MutableStateFlow(prefs.getLong(CLE_DERNIERE_SYNCHRO, 0L))
    val derniereSynchroMs: StateFlow<Long> = _derniereSynchroMs.asStateFlow()

    private val _prefsUpdatedAt = MutableStateFlow(prefs.getLong(CLE_PREFS_UPDATED_AT, 0L))
    val prefsUpdatedAt: StateFlow<Long> = _prefsUpdatedAt.asStateFlow()

    private val _profileDisplayName = MutableStateFlow(prefs.getString(CLE_PROFILE_DISPLAY_NAME, "").orEmpty())
    val profileDisplayName: StateFlow<String> = _profileDisplayName.asStateFlow()

    private val _profilePhotoUri = MutableStateFlow(prefs.getString(CLE_PROFILE_PHOTO_URI, null))
    val profilePhotoUri: StateFlow<String?> = _profilePhotoUri.asStateFlow()

    private val _languagePreference = MutableStateFlow(
        LanguagePreference.fromStored(prefs.getString(CLE_LANGUE, null))
    )
    val languagePreference: StateFlow<LanguagePreference> = _languagePreference.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == prefs.getString(CLE_THEME, null) }
            ?: ThemeMode.SOMBRE
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _crossfadeActif = MutableStateFlow(prefs.getBoolean(CLE_CROSSFADE, false))
    val crossfadeActif: StateFlow<Boolean> = _crossfadeActif.asStateFlow()

    private val _crossfadeDureeSec = MutableStateFlow(
        prefs.getInt(CLE_CROSSFADE_DUREE, DUREE_CROSSFADE_DEFAUT)
    )
    val crossfadeDureeSec: StateFlow<Int> = _crossfadeDureeSec.asStateFlow()

    private val _equalizerEnabled = MutableStateFlow(prefs.getBoolean(CLE_EQUALIZER_ACTIF, false))
    val equalizerEnabled: StateFlow<Boolean> = _equalizerEnabled.asStateFlow()

    private val _equalizerBandsDb = MutableStateFlow(readEqualizerBands())
    val equalizerBandsDb: StateFlow<List<Float>> = _equalizerBandsDb.asStateFlow()

    private val _ponderationNotes = MutableStateFlow(
        prefs.getFloat(CLE_PONDERATION, 1.0f)
    )
    val ponderationNotes: StateFlow<Float> = _ponderationNotes.asStateFlow()

    private val _antiRepetition = MutableStateFlow(prefs.getBoolean(CLE_ANTI_REPETITION, true))
    val antiRepetition: StateFlow<Boolean> = _antiRepetition.asStateFlow()

    private val _decouvertePrioritaire = MutableStateFlow(
        prefs.getBoolean(CLE_DECOUVERTE, true)
    )
    val decouvertePrioritaire: StateFlow<Boolean> = _decouvertePrioritaire.asStateFlow()

    // Le consentement réseau reste propre à cet appareil et n'est pas inclus dans la sauvegarde.
    private val _identificationAuto = MutableStateFlow(prefs.getBoolean(CLE_IDENTIFICATION_AUTO, false))
    val identificationAuto: StateFlow<Boolean> = _identificationAuto.asStateFlow()

    // Ce consentement séparé autorise l'envoi explicite d'audio à Groq (Whisper + LLM); il n'est pas synchronisé.
    private val _groqAudioActif = MutableStateFlow(prefs.getBoolean(CLE_GROQ_AUDIO_ACTIF, false))
    val groqAudioActif: StateFlow<Boolean> = _groqAudioActif.asStateFlow()

    // Ce consentement séparé autorise l'envoi explicite d'audio à Gemini; il n'est pas synchronisé.
    private val _geminiAudioActif = MutableStateFlow(prefs.getBoolean(CLE_GEMINI_AUDIO_ACTIF, false))
    val geminiAudioActif: StateFlow<Boolean> = _geminiAudioActif.asStateFlow()

    // Consentement distinct pour la découverte en ligne et Groq web : envoie seulement
    // quelques noms d'artistes/genres préférés (jamais d'audio), jamais synchronisé.
    private val _decouverteEnLigneActif = MutableStateFlow(prefs.getBoolean(CLE_DECOUVERTE_EN_LIGNE, false))
    val decouverteEnLigneActif: StateFlow<Boolean> = _decouverteEnLigneActif.asStateFlow()

    // « Permets-moi d'en douter » : vérification quotidienne des métadonnées et titres par IA.
    private val _douteActif = MutableStateFlow(prefs.getBoolean(CLE_DOUTE_ACTIF, true))
    val douteActif: StateFlow<Boolean> = _douteActif.asStateFlow()

    // L'utilisation des données mobiles est un choix explicite, local à cet appareil et exclu des sauvegardes.
    private val _donneesMobilesAutorisees = MutableStateFlow(networkPrefs.getBoolean(CLE_DONNEES_MOBILES_AUTORISEES, false))
    val donneesMobilesAutorisees: StateFlow<Boolean> = _donneesMobilesAutorisees.asStateFlow()

    fun snapshot(): Snapshot = Snapshot(
        themeMode = _themeMode.value,
        crossfadeActif = _crossfadeActif.value,
        crossfadeDureeSec = _crossfadeDureeSec.value,
        ponderationNotes = _ponderationNotes.value,
        antiRepetition = _antiRepetition.value,
        decouvertePrioritaire = _decouvertePrioritaire.value,
        language = _languagePreference.value,
        equalizerEnabled = _equalizerEnabled.value,
        equalizerBandsDb = _equalizerBandsDb.value
    )

    /** Horodate une modification locale des préférences synchronisées. */
    private fun marquerPreferencesModifiees(timestampMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(CLE_PREFS_UPDATED_AT, timestampMs).apply()
        _prefsUpdatedAt.value = timestampMs
    }

    /** Aligne l'horodatage local sur celui qui vient d'être poussé dans le cloud. */
    fun setPreferencesUpdatedAt(timestampMs: Long) {
        prefs.edit().putLong(CLE_PREFS_UPDATED_AT, timestampMs).apply()
        _prefsUpdatedAt.value = timestampMs
    }

    fun setOnboardingSeenVersion(version: Int) {
        prefs.edit().putInt(CLE_ONBOARDING_SEEN, version).apply()
        _onboardingSeenVersion.value = version
    }

    fun setCloudSyncActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_CLOUD_SYNC, actif).apply()
        _cloudSyncActif.value = actif
    }

    fun setPartageCommunauteActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_PARTAGE_COMMUNAUTE, actif).apply()
        _partageCommunauteActif.value = actif
    }

    fun setDerniereSynchroMs(ms: Long) {
        prefs.edit().putLong(CLE_DERNIERE_SYNCHRO, ms).apply()
        _derniereSynchroMs.value = ms
    }

    fun setProfileDisplayName(name: String) {
        val normalized = name.trim().take(40)
        prefs.edit().putString(CLE_PROFILE_DISPLAY_NAME, normalized).apply()
        _profileDisplayName.value = normalized
    }

    fun setProfilePhotoUri(uri: String?) {
        val normalized = uri?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().apply {
            if (normalized == null) remove(CLE_PROFILE_PHOTO_URI) else putString(CLE_PROFILE_PHOTO_URI, normalized)
        }.apply()
        _profilePhotoUri.value = normalized
    }

    /**
     * Remplace toutes les préférences uniquement si l'appelant confirme explicitement
     * que l'utilisateur a demandé ce remplacement. Retourne false sans effet sinon.
     */
    fun restore(
        snapshot: Snapshot,
        replaceCurrentWithUserApproval: Boolean,
        updatedAtMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!replaceCurrentWithUserApproval) return false
        require(snapshot.crossfadeDureeSec in DUREE_CROSSFADE_MIN..DUREE_CROSSFADE_MAX)
        require(snapshot.ponderationNotes.isFinite() && snapshot.ponderationNotes in 0f..2f)
        require(snapshot.equalizerBandsDb.size == EQUALIZER_BAND_COUNT)
        val bands = snapshot.equalizerBandsDb.map { it.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB) }

        val committed = prefs.edit()
            .putString(CLE_THEME, snapshot.themeMode.name)
            .putString(CLE_LANGUE, snapshot.language.name)
            .putBoolean(CLE_CROSSFADE, snapshot.crossfadeActif)
            .putInt(CLE_CROSSFADE_DUREE, snapshot.crossfadeDureeSec)
            .putBoolean(CLE_EQUALIZER_ACTIF, snapshot.equalizerEnabled)
            .putString(CLE_EQUALIZER_BANDES, bands.joinToString(","))
            .putFloat(CLE_PONDERATION, snapshot.ponderationNotes)
            .putBoolean(CLE_ANTI_REPETITION, snapshot.antiRepetition)
            .putBoolean(CLE_DECOUVERTE, snapshot.decouvertePrioritaire)
            .putLong(CLE_PREFS_UPDATED_AT, updatedAtMs)
            .commit()
        if (!committed) return false

        _themeMode.value = snapshot.themeMode
        _languagePreference.value = snapshot.language
        _crossfadeActif.value = snapshot.crossfadeActif
        _crossfadeDureeSec.value = snapshot.crossfadeDureeSec
        _equalizerEnabled.value = snapshot.equalizerEnabled
        _equalizerBandsDb.value = bands
        _ponderationNotes.value = snapshot.ponderationNotes
        _antiRepetition.value = snapshot.antiRepetition
        _decouvertePrioritaire.value = snapshot.decouvertePrioritaire
        _prefsUpdatedAt.value = updatedAtMs
        return true
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(CLE_THEME, mode.name).apply()
        _themeMode.value = mode
        marquerPreferencesModifiees()
    }

    fun setLanguagePreference(language: LanguagePreference) {
        prefs.edit().putString(CLE_LANGUE, language.name).apply()
        _languagePreference.value = language
        marquerPreferencesModifiees()
    }

    fun setCrossfadeActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_CROSSFADE, actif).apply()
        _crossfadeActif.value = actif
        marquerPreferencesModifiees()
    }

    fun setCrossfadeDureeSec(secondes: Int) {
        val borne = secondes.coerceIn(DUREE_CROSSFADE_MIN, DUREE_CROSSFADE_MAX)
        prefs.edit().putInt(CLE_CROSSFADE_DUREE, borne).apply()
        _crossfadeDureeSec.value = borne
        marquerPreferencesModifiees()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(CLE_EQUALIZER_ACTIF, enabled).apply()
        _equalizerEnabled.value = enabled
        marquerPreferencesModifiees()
    }

    fun setEqualizerBandsDb(values: List<Float>) {
        require(values.size == EQUALIZER_BAND_COUNT)
        val bounded = values.map { it.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB) }
        prefs.edit().putString(CLE_EQUALIZER_BANDES, bounded.joinToString(",")).apply()
        _equalizerBandsDb.value = bounded
        marquerPreferencesModifiees()
    }

    private fun readEqualizerBands(): List<Float> {
        val saved = prefs.getString(CLE_EQUALIZER_BANDES, null)
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?.take(EQUALIZER_BAND_COUNT)
            .orEmpty()
        return (saved + List(EQUALIZER_BAND_COUNT - saved.size) { 0f })
            .map { it.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB) }
    }

    fun setPonderationNotes(valeur: Float) {
        val borne = valeur.coerceIn(0f, 2f)
        prefs.edit().putFloat(CLE_PONDERATION, borne).apply()
        _ponderationNotes.value = borne
        marquerPreferencesModifiees()
    }

    fun setAntiRepetition(actif: Boolean) {
        prefs.edit().putBoolean(CLE_ANTI_REPETITION, actif).apply()
        _antiRepetition.value = actif
        marquerPreferencesModifiees()
    }

    fun setDecouvertePrioritaire(actif: Boolean) {
        prefs.edit().putBoolean(CLE_DECOUVERTE, actif).apply()
        _decouvertePrioritaire.value = actif
        marquerPreferencesModifiees()
    }

    fun setIdentificationAuto(actif: Boolean) {
        prefs.edit().putBoolean(CLE_IDENTIFICATION_AUTO, actif).apply()
        _identificationAuto.value = actif
    }

    fun setGroqAudioActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_GROQ_AUDIO_ACTIF, actif).apply()
        _groqAudioActif.value = actif
    }

    fun setGeminiAudioActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_GEMINI_AUDIO_ACTIF, actif).apply()
        _geminiAudioActif.value = actif
    }

    fun setDecouverteEnLigneActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_DECOUVERTE_EN_LIGNE, actif).apply()
        _decouverteEnLigneActif.value = actif
    }

    fun setDouteActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_DOUTE_ACTIF, actif).apply()
        _douteActif.value = actif
    }

    fun getOnlineSuggestionsCache(): String? =
        prefs.getString(CLE_ONLINE_SUGGESTIONS_JSON, null)?.takeIf { it.isNotBlank() }

    fun saveOnlineSuggestionsCache(json: String, dayKey: String) {
        prefs.edit()
            .putString(CLE_ONLINE_SUGGESTIONS_JSON, json)
            .putString(CLE_ONLINE_SUGGESTIONS_DAY, dayKey)
            .apply()
    }

    fun getOnlineSuggestionsDay(): String? =
        prefs.getString(CLE_ONLINE_SUGGESTIONS_DAY, null)

    fun getCommunityRecIdsCache(): List<Long> = prefs.getString(CLE_COMMUNITY_REC_IDS, null)
        ?.split(',')?.mapNotNull(String::toLongOrNull)?.distinct().orEmpty()

    fun saveCommunityRecIdsCache(ids: List<Long>, dayKey: String) {
        prefs.edit()
            .putString(CLE_COMMUNITY_REC_IDS, ids.distinct().joinToString(","))
            .putString(CLE_COMMUNITY_REC_DAY, dayKey)
            .apply()
    }

    fun getCommunityRecDay(): String? =
        prefs.getString(CLE_COMMUNITY_REC_DAY, null)

    fun getDoubtVerifiedSongIds(): Set<Long> = prefs.getString(CLE_DOUTE_VERIFIED_IDS, null)
        ?.split(',')?.mapNotNull(String::toLongOrNull)?.toSet().orEmpty()

    fun markDoubtSongVerified(songId: Long) {
        if (songId < 0L) return
        val updated = getDoubtVerifiedSongIds() + songId
        prefs.edit().putString(CLE_DOUTE_VERIFIED_IDS, updated.joinToString(",")).apply()
    }

    fun getDoubtLastRunDay(): String? =
        prefs.getString(CLE_DOUTE_LAST_DAY, null)

    fun setDoubtLastRunDay(dayKey: String) {
        prefs.edit().putString(CLE_DOUTE_LAST_DAY, dayKey).apply()
    }

    fun setDonneesMobilesAutorisees(autorisees: Boolean) {
        networkPrefs.edit().putBoolean(CLE_DONNEES_MOBILES_AUTORISEES, autorisees).apply()
        _donneesMobilesAutorisees.value = autorisees
    }

    fun getPlaybackQueueSnapshot(): PlaybackQueueSnapshot? {
        val ids = prefs.getString(CLE_FILE_IDS, null)
            ?.split(',')
            ?.mapNotNull { it.toLongOrNull() }
            .orEmpty()
        if (ids.isEmpty()) return null
        return PlaybackQueueSnapshot(
            songIds = ids,
            currentIndex = prefs.getInt(CLE_FILE_INDEX, 0).coerceIn(0, ids.lastIndex),
            label = prefs.getString(CLE_FILE_LABEL, null)?.takeIf { it.isNotBlank() } ?: "File d’attente",
            manualQueue = prefs.getBoolean(CLE_FILE_MANUELLE, false)
        )
    }

    fun savePlaybackQueueSnapshot(songIds: List<Long>, currentIndex: Int, label: String, manualQueue: Boolean = false) {
        if (songIds.isEmpty()) {
            prefs.edit()
                .remove(CLE_FILE_IDS)
                .remove(CLE_FILE_INDEX)
                .remove(CLE_FILE_LABEL)
                .remove(CLE_FILE_MANUELLE)
                .apply()
            return
        }
        prefs.edit()
            .putString(CLE_FILE_IDS, songIds.joinToString(","))
            .putInt(CLE_FILE_INDEX, currentIndex.coerceIn(0, songIds.lastIndex))
            .putString(CLE_FILE_LABEL, label)
            .putBoolean(CLE_FILE_MANUELLE, manualQueue)
            .apply()
    }

    private val _musicSortOrder = MutableStateFlow(
        com.omik.myapplication.data.model.MediaSortOrder.fromStored(prefs.getString("music_sort_order", null))
    )
    val musicSortOrder: StateFlow<com.omik.myapplication.data.model.MediaSortOrder> = _musicSortOrder.asStateFlow()

    private val _videoSortOrder = MutableStateFlow(
        com.omik.myapplication.data.model.MediaSortOrder.fromStored(prefs.getString("video_sort_order", null))
    )
    val videoSortOrder: StateFlow<com.omik.myapplication.data.model.MediaSortOrder> = _videoSortOrder.asStateFlow()

    private val _musicViewMode = MutableStateFlow(
        com.omik.myapplication.data.model.MediaViewMode.fromStored(
            prefs.getString("music_view_mode", null) ?: com.omik.myapplication.data.model.MediaViewMode.GRILLE.name
        )
    )
    val musicViewMode: StateFlow<com.omik.myapplication.data.model.MediaViewMode> = _musicViewMode.asStateFlow()

    private val _videoViewMode = MutableStateFlow(
        com.omik.myapplication.data.model.MediaViewMode.fromStored(prefs.getString("video_view_mode", null))
    )
    val videoViewMode: StateFlow<com.omik.myapplication.data.model.MediaViewMode> = _videoViewMode.asStateFlow()

    private val _videoModuleEnabled = MutableStateFlow(prefs.getBoolean("video_module_enabled", true))
    val videoModuleEnabled: StateFlow<Boolean> = _videoModuleEnabled.asStateFlow()

    fun setVideoModuleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("video_module_enabled", enabled).apply()
        _videoModuleEnabled.value = enabled
    }

    private val _recentVideoIds = MutableStateFlow(readVideoHistory())
    val recentVideoIds: StateFlow<List<Long>> = _recentVideoIds.asStateFlow()

    private val _videoOpenedAt = MutableStateFlow(readVideoHistoryTimes())
    val videoOpenedAt: StateFlow<Map<Long, Long>> = _videoOpenedAt.asStateFlow()

    private fun readVideoHistory(): List<Long> = prefs.getString("video_history_ids", null)
        ?.split(',')
        ?.mapNotNull(String::toLongOrNull)
        ?.distinct()
        ?.take(30)
        .orEmpty()

    private fun readVideoHistoryTimes(): Map<Long, Long> = prefs.getString("video_history_times", null)
        ?.split(',')
        ?.mapNotNull { entry ->
            val parts = entry.split(':', limit = 2)
            val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val time = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            if (id >= 0L && time > 0L) id to time else null
        }
        ?.toMap()
        .orEmpty()

    fun recordVideoOpened(mediaId: Long, openedAtMs: Long = System.currentTimeMillis()) {
        if (mediaId < 0L) return
        val updated = (listOf(mediaId) + _recentVideoIds.value.filterNot { it == mediaId }).take(30)
        val updatedTimes = (_videoOpenedAt.value + (mediaId to openedAtMs))
            .filterKeys { it in updated }
            .toMap()
        prefs.edit()
            .putString("video_history_ids", updated.joinToString(","))
            .putString(
                "video_history_times",
                updatedTimes.entries.joinToString(",") { (id, time) -> "$id:$time" }
            )
            .apply()
        _recentVideoIds.value = updated
        _videoOpenedAt.value = updatedTimes
    }

    private fun readVideoIds(key: String): List<Long> = prefs.getString(key, null)
        ?.split(',')?.mapNotNull(String::toLongOrNull)?.distinct().orEmpty()

    private val _favoriteVideoIds = MutableStateFlow(readVideoIds("video_favorite_ids"))
    val favoriteVideoIds: StateFlow<List<Long>> = _favoriteVideoIds.asStateFlow()

    fun toggleVideoFavorite(mediaId: Long) {
        if (mediaId < 0L) return
        val updated = if (mediaId in _favoriteVideoIds.value) _favoriteVideoIds.value - mediaId
        else listOf(mediaId) + _favoriteVideoIds.value
        prefs.edit().putString("video_favorite_ids", updated.joinToString(",")).apply()
        _favoriteVideoIds.value = updated
    }

    fun getVideoQueueIds(): List<Long> = readVideoIds("video_queue_ids")

    fun saveVideoQueueIds(ids: List<Long>) {
        prefs.edit().putString("video_queue_ids", ids.distinct().joinToString(",")).apply()
    }

    fun setMusicSortOrder(order: com.omik.myapplication.data.model.MediaSortOrder) {
        prefs.edit().putString("music_sort_order", order.name).apply()
        _musicSortOrder.value = order
    }

    fun setVideoSortOrder(order: com.omik.myapplication.data.model.MediaSortOrder) {
        prefs.edit().putString("video_sort_order", order.name).apply()
        _videoSortOrder.value = order
    }

    fun setMusicViewMode(mode: com.omik.myapplication.data.model.MediaViewMode) {
        prefs.edit().putString("music_view_mode", mode.name).apply()
        _musicViewMode.value = mode
    }

    fun setVideoViewMode(mode: com.omik.myapplication.data.model.MediaViewMode) {
        prefs.edit().putString("video_view_mode", mode.name).apply()
        _videoViewMode.value = mode
    }

    data class PlaybackResumeSnapshot(val mediaId: Long, val positionMs: Long)

    fun getAudioResumeSnapshot(): PlaybackResumeSnapshot? =
        prefs.getLong("audio_resume_media_id", -1L).takeIf { it >= 0L }?.let { id ->
            PlaybackResumeSnapshot(id, prefs.getLong("audio_resume_position_ms", 0L).coerceAtLeast(0L))
        }

    fun saveAudioResume(mediaId: Long, positionMs: Long) {
        if (mediaId < 0L) return
        prefs.edit()
            .putLong("audio_resume_media_id", mediaId)
            .putLong("audio_resume_position_ms", positionMs.coerceAtLeast(0L))
            .apply()
    }

    fun getVideoResumeSnapshot(): PlaybackResumeSnapshot? =
        prefs.getLong("video_resume_media_id", -1L).takeIf { it >= 0L }?.let { id ->
            PlaybackResumeSnapshot(id, prefs.getLong("video_resume_position_ms", 0L).coerceAtLeast(0L))
        }

    fun saveVideoResume(mediaId: Long, positionMs: Long) {
        if (mediaId < 0L) return
        prefs.edit()
            .putLong("video_resume_media_id", mediaId)
            .putLong("video_resume_position_ms", positionMs.coerceAtLeast(0L))
            .apply()
    }

    companion object {
        private const val NOM_FICHIER = "kintana_settings"
        private const val NOM_FICHIER_RESEAU = "kintana_network_settings"

        private const val CLE_THEME = "theme"
        private const val CLE_LANGUE = "language_preference"
        private const val CLE_CROSSFADE = "crossfade_actif"
        private const val CLE_CROSSFADE_DUREE = "crossfade_duree"
        private const val CLE_EQUALIZER_ACTIF = "equalizer_actif"
        private const val CLE_EQUALIZER_BANDES = "equalizer_bandes_db"
        private const val CLE_PONDERATION = "ponderation_notes"
        private const val CLE_ANTI_REPETITION = "anti_repetition"
        private const val CLE_DECOUVERTE = "decouverte_prioritaire"
        private const val CLE_ONBOARDING_SEEN = "onboarding_seen_version"
        private const val CLE_CLOUD_SYNC = "cloud_sync_actif"
        private const val CLE_PARTAGE_COMMUNAUTE = "partage_communaute_actif"
        private const val CLE_DERNIERE_SYNCHRO = "derniere_synchro_ms"
        private const val CLE_PREFS_UPDATED_AT = "prefs_updated_at_ms"
        const val ONBOARDING_VERSION = 2
        private const val CLE_PROFILE_DISPLAY_NAME = "profile_display_name"
        private const val CLE_PROFILE_PHOTO_URI = "profile_photo_uri"
        private const val CLE_IDENTIFICATION_AUTO = "identification_auto_wifi"
        private const val CLE_GROQ_AUDIO_ACTIF = "groq_audio_actif"
        private const val CLE_GEMINI_AUDIO_ACTIF = "gemini_audio_actif"
        private const val CLE_DONNEES_MOBILES_AUTORISEES = "donnees_mobiles_autorisees"
        private const val CLE_DECOUVERTE_EN_LIGNE = "decouverte_en_ligne_actif"
        private const val CLE_ONLINE_SUGGESTIONS_JSON = "online_suggestions_cache_json"
        private const val CLE_ONLINE_SUGGESTIONS_DAY = "online_suggestions_cache_day"
        private const val CLE_COMMUNITY_REC_IDS = "community_rec_cache_ids"
        private const val CLE_COMMUNITY_REC_DAY = "community_rec_cache_day"
        private const val CLE_DOUTE_ACTIF = "doubt_metadata_enabled"
        private const val CLE_DOUTE_VERIFIED_IDS = "doubt_verified_song_ids"
        private const val CLE_DOUTE_LAST_DAY = "doubt_last_run_day"
        private const val CLE_FILE_IDS = "playback_queue_song_ids"
        private const val CLE_FILE_INDEX = "playback_queue_current_index"
        private const val CLE_FILE_LABEL = "playback_queue_label"
        private const val CLE_FILE_MANUELLE = "playback_queue_manual"
        const val DUREE_CROSSFADE_DEFAUT = 4
        const val DUREE_CROSSFADE_MIN = 2
        const val DUREE_CROSSFADE_MAX = 12
        const val EQUALIZER_BAND_COUNT = 5
        const val EQUALIZER_MIN_DB = -12f
        const val EQUALIZER_MAX_DB = 12f
    }
}
