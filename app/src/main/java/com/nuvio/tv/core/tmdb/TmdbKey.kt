package com.nuvio.tv.core.tmdb

import android.content.Context
import com.nuvio.tv.BuildConfig

/**
 * NxS: the TMDB key the app uses. Each person enters their own key in
 * Settings -> TMDB; a key built into the app (secret TMDB_API_KEY) is only a fallback.
 */
object TmdbKey {
    private const val PREFS = "nxs_keys"
    private const val KEY = "tmdb_api_key"

    @Volatile
    private var userKey: String = ""

    /** The key to send to TMDB: the person's own, else the built-in one (may be blank). */
    val value: String
        get() = userKey.ifBlank { BuildConfig.TMDB_API_KEY }

    /** The person's own key, blank when they haven't entered one. */
    val userValue: String
        get() = userKey

    fun init(context: Context) {
        userKey = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "")
            .orEmpty()
            .trim()
    }

    private const val PROMPTED = "tmdb_key_prompted"

    fun promptShown(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PROMPTED, false)

    fun markPromptShown(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(PROMPTED, true).apply()
    }

    fun save(context: Context, key: String) {
        val clean = key.trim()
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, clean)
            .apply()
        userKey = clean
    }
}
