package com.nuvio.tv.nxs.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * NxS's own settings: Home, the hero, trailers, cards and streaming services. Kept on the device
 * (per install, not per profile) and read live, so a change shows the moment you go back to Home.
 */
object NxsPrefs {
    private const val FILE = "nxs_prefs"
    private var prefs: SharedPreferences? = null

    /** How long the hero waits on a title before its trailer starts. */
    enum class TrailerStart(val label: String, val delayMs: Long) {
        QUICK("Quick", 400),
        NORMAL("Normal", 900),
        RELAXED("Relaxed", 2500)
    }

    class BoolPref internal constructor(val key: String, val default: Boolean) {
        private val state = MutableStateFlow(default)
        val flow: StateFlow<Boolean> = state.asStateFlow()
        val value: Boolean get() = state.value
        internal fun load(p: SharedPreferences) { state.value = p.getBoolean(key, default) }
        fun set(on: Boolean) {
            state.value = on
            prefs?.edit()?.putBoolean(key, on)?.apply()
        }
    }

    class StringPref internal constructor(val key: String, val default: String) {
        private val state = MutableStateFlow(default)
        val flow: StateFlow<String> = state.asStateFlow()
        val value: String get() = state.value
        internal fun load(p: SharedPreferences) { state.value = p.getString(key, default) ?: default }
        fun set(v: String) {
            state.value = v
            prefs?.edit()?.putString(key, v)?.apply()
        }
    }

    // Home rows
    val showContinueWatching = BoolPref("row_continue", true)
    val showServices = BoolPref("row_services", true)
    val showTopTen = BoolPref("row_top10", true)
    val showPopularMovies = BoolPref("row_movies", true)
    val showPopularShows = BoolPref("row_shows", true)

    // Hero & trailers
    val trailersOn = BoolPref("trailers_on", true)
    val trailerSound = BoolPref("trailer_sound", false)
    val trailerStart = StringPref("trailer_start", TrailerStart.NORMAL.name)
    val heroFollowsFocus = BoolPref("hero_follows_focus", true)
    val startOnPlay = BoolPref("start_on_play", true)
    /** Details pages start their trailer by themselves (off: only from the Trailer button). */
    val detailsTrailerAuto = BoolPref("details_trailer_auto", false)

    // Cards
    val serviceBadges = BoolPref("card_badges", true)
    val cardTags = BoolPref("card_tags", true)
    val titledArtwork = BoolPref("card_titled_art", true)

    // Streaming services
    /** Comma-separated service keys left out of the Home row. */
    val hiddenServices = StringPref("hidden_services", "")
    val useInstalledBanners = BoolPref("installed_banners", true)
    /** Live TV: leave out providers' "##### AT&T #####"-style divider channels (nothing on them). */
    val liveHideDividers = BoolPref("live_hide_dividers", true)
    /** Live TV: the new NxS guide (off: the classic guide). */
    val nxsGuide = BoolPref("nxs_guide", true)
    /** One-time: the simple guide's "OK watches" applied to existing Live TV settings. */
    val migratedOkWatches = BoolPref("mig_ok_watches", false)
    /** Two-letter country for what's streaming where; blank = the TV's own country. */
    val region = StringPref("region", "")
    /**
     * Where trending rows and the non-Netflix Top 10s come from: "trakt" (what Trakt's mostly-US
     * viewers are watching now) or "tmdb" (most popular titles on the country's services).
     * Netflix always uses Netflix's own official Top 10 when it's available.
     */
    val trendingSource = StringPref("trending_source", "trakt")
    /** Live TV: the country whose groups the guide lists ("" = the USA, or the biggest; "ALL"). */
    val liveCountry = StringPref("live_country", "")
    /** Live TV: the countries the playlist's groups are named by (for Settings' Country list). */
    val liveCountries = StringPref("live_countries", "")

    private val all = listOf(liveHideDividers, nxsGuide, 
        showContinueWatching, showServices, showTopTen, showPopularMovies, showPopularShows,
        trailersOn, trailerSound, heroFollowsFocus, startOnPlay, detailsTrailerAuto,
        serviceBadges, cardTags, titledArtwork, useInstalledBanners
    )
    private val allStrings = listOf(trailerStart, hiddenServices, region, trendingSource, liveCountry)

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        all.forEach { it.load(p) }
        allStrings.forEach { it.load(p) }
    }

    fun trailerStartValue(): TrailerStart =
        runCatching { TrailerStart.valueOf(trailerStart.value) }.getOrDefault(TrailerStart.NORMAL)

    fun hiddenServiceKeys(raw: String = hiddenServices.value): Set<String> =
        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun setServiceHidden(key: String, hidden: Boolean) {
        val now = hiddenServiceKeys().toMutableSet()
        if (hidden) now += key else now -= key
        hiddenServices.set(now.sorted().joinToString(","))
    }

    /** Puts every NxS setting back to how it came. */
    fun resetAll() {
        all.forEach { it.set(it.default) }
        allStrings.forEach { it.set(it.default) }
    }
}
