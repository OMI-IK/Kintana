package com.omik.myapplication

import android.content.Context
import android.content.Intent
import java.util.UUID

/**
 * Jeton privé ajouté aux intents internes (notifications, session média) pour que
 * l'activité exportée n'exécute leurs actions que si elles viennent bien de KINTANA.
 * Le jeton est conservé dans des préférences privées, illisibles par les autres
 * applications, et ne donne aucun accès supplémentaire s'il est rejoué.
 */
object InternalLaunchToken {
    const val EXTRA = "com.omik.myapplication.extra.INTERNAL_LAUNCH_TOKEN"
    private const val PREFS = "kintana_internal_launch"
    private const val KEY = "token"

    fun current(context: Context): String {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { return it }
        val token = UUID.randomUUID().toString()
        prefs.edit().putString(KEY, token).apply()
        return token
    }

    fun isValid(context: Context, intent: Intent?): Boolean {
        val provided = intent?.getStringExtra(EXTRA) ?: return false
        return provided == current(context)
    }
}
