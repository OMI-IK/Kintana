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

    private val prefs = context.applicationContext
        .getSharedPreferences(NOM_FICHIER, Context.MODE_PRIVATE)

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

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(CLE_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setCrossfadeActif(actif: Boolean) {
        prefs.edit().putBoolean(CLE_CROSSFADE, actif).apply()
        _crossfadeActif.value = actif
    }

    fun setCrossfadeDureeSec(secondes: Int) {
        val borne = secondes.coerceIn(DUREE_CROSSFADE_MIN, DUREE_CROSSFADE_MAX)
        prefs.edit().putInt(CLE_CROSSFADE_DUREE, borne).apply()
        _crossfadeDureeSec.value = borne
    }

    fun setPonderationNotes(valeur: Float) {
        val borne = valeur.coerceIn(0f, 2f)
        prefs.edit().putFloat(CLE_PONDERATION, borne).apply()
        _ponderationNotes.value = borne
    }

    fun setAntiRepetition(actif: Boolean) {
        prefs.edit().putBoolean(CLE_ANTI_REPETITION, actif).apply()
        _antiRepetition.value = actif
    }

    fun setDecouvertePrioritaire(actif: Boolean) {
        prefs.edit().putBoolean(CLE_DECOUVERTE, actif).apply()
        _decouvertePrioritaire.value = actif
    }

    companion object {
        private const val NOM_FICHIER = "kintana_settings"

        private const val CLE_THEME = "theme"
        private const val CLE_CROSSFADE = "crossfade_actif"
        private const val CLE_CROSSFADE_DUREE = "crossfade_duree"
        private const val CLE_PONDERATION = "ponderation_notes"
        private const val CLE_ANTI_REPETITION = "anti_repetition"
        private const val CLE_DECOUVERTE = "decouverte_prioritaire"

        const val DUREE_CROSSFADE_DEFAUT = 4
        const val DUREE_CROSSFADE_MIN = 2
        const val DUREE_CROSSFADE_MAX = 12
    }
}
