package com.nuvio.tv.nxs.catalog

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What Home last showed, kept on the device so the app opens straight onto it and refreshes in
 * the background, instead of starting empty and filling in. Also keeps each title's artwork and
 * streaming service for a week, so cards don't wait on TMDB every time.
 */
data class NxsHomeSnapshot(
    val hero: List<NxsTitle>,
    val services: List<NxsService>,
    val topTen: List<NxsTitle>,
    val rows: List<NxsRow>,
    /** Title key -> service key. */
    val badges: Map<String, String>
)

internal class NxsDiskCache(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("nxs_cache", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------ Home

    fun readHome(): NxsHomeSnapshot? = runCatching {
        val raw = prefs.getString(HOME, null) ?: return null
        val o = JSONObject(raw)
        if (o.optInt("v") != VERSION) return null
        NxsHomeSnapshot(
            hero = o.getJSONArray("hero").titles(),
            services = o.getJSONArray("services").let { a -> (0 until a.length()).map { a.getJSONObject(it).toService() } },
            topTen = o.getJSONArray("top").titles(),
            rows = o.getJSONArray("rows").let { a ->
                (0 until a.length()).map { i ->
                    val r = a.getJSONObject(i)
                    NxsRow(r.getString("t"), r.optString("n").ifBlank { null }, r.getJSONArray("i").titles())
                }
            },
            badges = o.getJSONObject("badges").let { b -> b.keys().asSequence().associateWith { b.getString(it) } }
        )
    }.getOrNull()

    fun writeHome(s: NxsHomeSnapshot) {
        runCatching {
            val o = JSONObject()
                .put("v", VERSION)
                .put("hero", s.hero.toJson())
                .put("services", JSONArray().apply { s.services.forEach { put(it.toJson()) } })
                .put("top", s.topTen.toJson())
                .put("rows", JSONArray().apply {
                    s.rows.forEach { r -> put(JSONObject().put("t", r.title).put("n", r.note ?: "").put("i", r.items.toJson())) }
                })
                .put("badges", JSONObject().apply { s.badges.forEach { (k, v) -> put(k, v) } })
            prefs.edit().putString(HOME, o.toString()).apply()
        }
    }

    // ------------------------------------------------------------------ per-title

    fun readArt(key: String): NxsTitleArt? {
        val parts = prefs.getString("art:$key", null)?.split(SEP) ?: return null
        if (parts.size != 3 || expired(parts[0])) return null
        return NxsTitleArt(parts[1].ifBlank { null }, parts[2].ifBlank { null })
    }

    fun writeArt(key: String, art: NxsTitleArt) {
        prefs.edit().putString("art:$key", listOf(now(), art.logoUrl.orEmpty(), art.titledBackdropUrl.orEmpty()).joinToString(SEP)).apply()
    }

    /** "" means "on none of NxS's services"; null means "not known yet". */
    fun readBadge(key: String): String? {
        val parts = prefs.getString("badge:$key", null)?.split(SEP) ?: return null
        if (parts.size != 2 || expired(parts[0])) return null
        return parts[1]
    }

    fun writeBadge(key: String, serviceKey: String) {
        prefs.edit().putString("badge:$key", now() + SEP + serviceKey).apply()
    }

    /** A streaming service's logo address (looked up from TMDB once a week). */
    fun readWordmark(serviceKey: String): String? {
        val parts = prefs.getString("wm:$serviceKey", null)?.split(SEP) ?: return null
        if (parts.size != 2 || expired(parts[0])) return null
        return parts[1]
    }

    fun writeWordmark(serviceKey: String, url: String) {
        prefs.edit().putString("wm:$serviceKey", now() + SEP + url).apply()
    }

    private fun now() = System.currentTimeMillis().toString()
    private fun expired(ts: String) = (ts.toLongOrNull() ?: 0L) < System.currentTimeMillis() - WEEK_MS

    // ------------------------------------------------------------------ JSON

    private fun List<NxsTitle>.toJson() = JSONArray().apply { forEach { put(it.toJson()) } }

    private fun JSONArray.titles(): List<NxsTitle> = (0 until length()).map { getJSONObject(it).toTitle() }

    private fun NxsTitle.toJson() = JSONObject()
        .put("id", tmdbId)
        .put("m", isMovie)
        .put("t", title)
        .put("o", overview ?: "")
        .put("b", backdropUrl ?: "")
        .put("h", heroUrl ?: "")
        .put("y", year ?: "")
        .put("r", rating ?: -1.0)
        .put("g", JSONArray(genres))
        .put("p", popularity)
        .put("d", released ?: "")

    private fun JSONObject.toTitle() = NxsTitle(
        tmdbId = getInt("id"),
        isMovie = getBoolean("m"),
        title = getString("t"),
        overview = optString("o").ifBlank { null },
        backdropUrl = optString("b").ifBlank { null },
        heroUrl = optString("h").ifBlank { null },
        year = optString("y").ifBlank { null },
        rating = optDouble("r", -1.0).takeIf { it >= 0 },
        genres = optJSONArray("g")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
        popularity = optDouble("p", 0.0),
        released = optString("d").ifBlank { null }
    )

    private fun NxsService.toJson() = JSONObject()
        .put("k", key)
        .put("n", name)
        .put("p", providerId)
        .put("ps", JSONArray(providerIds))
        .put("l", logoUrl ?: "")
        .put("net", networkId ?: -1)
        .put("c", tileColor)
        .put("w", wordmarkWhite)

    private fun JSONObject.toService() = NxsService(
        key = getString("k"),
        name = getString("n"),
        providerId = getInt("p"),
        providerIds = getJSONArray("ps").let { a -> (0 until a.length()).map { a.getInt(it) } },
        logoUrl = optString("l").ifBlank { null },
        networkId = optInt("net", -1).takeIf { it >= 0 },
        tileColor = optLong("c", 0xFF000000),
        wordmarkWhite = optBoolean("w")
    )

    private companion object {
        const val HOME = "home_snapshot"
        const val VERSION = 1
        const val SEP = "\u0001"
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
    }
}
