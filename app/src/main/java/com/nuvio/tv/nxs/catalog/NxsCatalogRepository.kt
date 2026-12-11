package com.nuvio.tv.nxs.catalog

import android.util.Log
import com.nuvio.tv.core.tmdb.TmdbKey
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDiscoverResponse
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.data.remote.api.TmdbWatchProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import retrofit2.Response
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** One movie or show from TMDB, as NxS shows it. */
data class NxsTitle(
    val tmdbId: Int,
    val isMovie: Boolean,
    val title: String,
    val overview: String?,
    val backdropUrl: String?,
    val heroUrl: String?,
    val year: String?,
    val rating: Double?,
    val genres: List<String>,
    val popularity: Double,
    /** Release or first-air date, "YYYY-MM-DD". */
    val released: String? = null,
    /** IMDb id once looked up (opens details faster; add-ons know it best). */
    val imdbId: String? = null,
    /** Original language ("en", "hi"…), to keep top-ups to what US viewers mostly watch. */
    val language: String? = null
) {
    /** Out in the last 45 days. */
    val isNew: Boolean
        get() = released?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            ?.let { !it.isAfter(java.time.LocalDate.now()) && it.isAfter(java.time.LocalDate.now().minusDays(45)) } == true

    /** Unique across movies and shows. */
    val key: String get() = (if (isMovie) "movie:" else "tv:") + tmdbId
    /** What the details page opens. */
    val detailId: String get() = imdbId ?: "tmdb:$tmdbId"
    val detailType: String get() = if (isMovie) "movie" else "series"
}

/** A streaming service NxS shows as a tile and a badge. */
data class NxsService(
    val key: String,
    val name: String,
    val providerId: Int,
    /** Every TMDB provider id that is this service (base, with ads, premium, channels…). */
    val providerIds: List<Int>,
    val logoUrl: String?,
    /** TMDB network of its own shows, for an "Originals" row. */
    val networkId: Int?,
    /** The service's wordmark (TMDB network logo), for its tile. */
    val wordmarkUrl: String? = null,
    /** Tile background, in the service's own style (ARGB). */
    val tileColor: Long = 0xFF000000,
    /** Draw the wordmark white (for logos that are dark or don't stand out on the tile). */
    val wordmarkWhite: Boolean = false
)

/** A title's artwork: its logo, and a backdrop with the title written on it. */
data class NxsTitleArt(val logoUrl: String?, val titledBackdropUrl: String?)

/** One row of titles on a page. */
data class NxsRow(
    val title: String,
    val note: String? = null,
    val items: List<NxsTitle>,
    /** Shown with big 1–10 numbers, like a Top 10. */
    val ranked: Boolean = false
)

/**
 * NxS's catalogs, all from TMDB with the person's own key: trending, popular, and each streaming
 * service's own page. Where a title streams comes from TMDB's watch-provider data (JustWatch).
 * Results are kept in memory for 30 minutes so moving around the app doesn't ask TMDB again.
 */
@Singleton
class NxsCatalogRepository @Inject constructor(
    private val okHttpClient: okhttp3.OkHttpClient,
    moshi: com.squareup.moshi.Moshi,
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context
) {
    /**
     * NxS's own lane to TMDB. Home asks TMDB for a lot (artwork and services for every card); on
     * the app's shared connection that queued up in front of the details page, trailers and
     * everything else that uses TMDB, which is why opening a title was slow. With its own lane
     * those never wait behind Home.
     */
    private val tmdbApi: TmdbApi = retrofit2.Retrofit.Builder()
        .baseUrl("https://api.themoviedb.org/3/")
        .client(
            okHttpClient.newBuilder()
                .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 16; maxRequestsPerHost = 8 })
                .build()
        )
        .addConverterFactory(retrofit2.converter.moshi.MoshiConverterFactory.create(moshi))
        .build()
        .create(TmdbApi::class.java)

    private val disk = NxsDiskCache(context)

    /** What Home showed last time, to open straight onto. */
    fun readHomeSnapshot(): NxsHomeSnapshot? = disk.readHome()
    fun writeHomeSnapshot(snapshot: NxsHomeSnapshot) = disk.writeHome(snapshot)

    /** The services NxS offers, in tile order. Names are matched against TMDB's list. */
    private data class ServiceSpec(
        val key: String,
        val name: String,
        val match: List<String>,
        val fallbackProviderId: Int,
        val networkId: Int?,
        val tileColor: Long,
        val wordmarkWhite: Boolean
    )

    private val specs = listOf(
        ServiceSpec("netflix", "Netflix", listOf("netflix"), 8, 213, 0xFF000000, false),
        ServiceSpec("hulu", "Hulu", listOf("hulu"), 15, 453, 0xFF000000, false),
        ServiceSpec("appletv", "Apple TV+", listOf("apple tv plus", "apple tv"), 350, 2552, 0xFF000000, true),
        ServiceSpec("prime", "Prime Video", listOf("amazon prime video", "prime video"), 9, 1024, 0xFF0F171E, true),
        ServiceSpec("disney", "Disney+", listOf("disney plus"), 337, 2739, 0xFF0B1B4B, true),
        ServiceSpec("max", "Max", listOf("hbo max", "max"), 1899, 3186, 0xFF002BE7, true),
        ServiceSpec("paramount", "Paramount+", listOf("paramount plus"), 531, 4330, 0xFF0064FF, true),
        ServiceSpec("peacock", "Peacock", listOf("peacock"), 386, 3353, 0xFF000000, true)
    )

    /** The country used for what's streaming where: the one chosen in Settings, or the TV's own. */
    val region: String
        get() = com.nuvio.tv.nxs.settings.NxsPrefs.region.value.takeIf { it.length == 2 }
            ?: "US" // NxS shows US catalogs unless another country is chosen in Settings

    /** Forgets what's been loaded (after the country changes), so Home fetches it afresh. */
    fun clearMemory() {
        cache.clear()
        services = null
        badgeCache.clear()
    }

    private val key: String get() = TmdbKey.value
    fun hasKey(): Boolean = key.isNotBlank()

    /** Why the last TMDB request failed, in plain words (shown on Home when nothing loads). */
    @Volatile var lastError: String? = null
        private set

    private class Cached<out T>(val value: T, val at: Long)
    private val cache = ConcurrentHashMap<String, Cached<Any>>()
    private val servicesLock = Mutex()
    private var services: List<NxsService>? = null
    private val badgeCache = ConcurrentHashMap<String, String>() // title key -> service key ("" = none)
    private val badgeLimit = Semaphore(6)

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(name: String, load: suspend () -> T): T {
        val hit = cache[name]
        if (hit != null && System.currentTimeMillis() - hit.at < CACHE_MS) return hit.value as T
        val value = load()
        cache[name] = Cached(value, System.currentTimeMillis())
        return value
    }

    /** The streaming services, with logos and ids from TMDB (falls back to known ids offline). */
    suspend fun services(): List<NxsService> = servicesLock.withLock {
        services?.let { return it }
        val known: List<TmdbWatchProvider> = runCatching {
            val movie = kotlinx.coroutines.withTimeout(10_000) { tmdbApi.getWatchProviderList("movie", key, region) }.body()?.results.orEmpty()
            val tv = kotlinx.coroutines.withTimeout(10_000) { tmdbApi.getWatchProviderList("tv", key, region) }.body()?.results.orEmpty()
            (movie + tv).distinctBy { it.providerId }
        }.getOrElse { emptyList() }
        // TMDB lists one service under several names ("Paramount Plus", "Paramount Plus
        // Essential", "Paramount Plus Premium", "Paramount+ Amazon Channel"…), and its catalog is
        // spread across them, so every matching name counts. "Apple TV" alone also names Apple's
        // rental store, which has no subscription titles, so it can't add wrong ones.
        fun norm(name: String?) = name.orEmpty().lowercase(Locale.US).replace("+", " plus ")
            .replace(Regex("\\s+"), " ").trim()
        // Tiles are drawn by NxS (or use the installed app's own banner), so no logo lookups.
        val wordmarks: Map<String, String?> = emptyMap()
        val resolved = specs.map { spec ->
            val matches = known.filter { p ->
                val n = norm(p.providerName)
                spec.match.any { wanted -> n == wanted || n.startsWith("$wanted ") }
            }
            val main = matches.minByOrNull { it.displayPriority ?: Int.MAX_VALUE }
            val ids = (matches.map { it.providerId } + spec.fallbackProviderId).distinct()
            NxsService(
                key = spec.key,
                name = spec.name,
                providerId = main?.providerId ?: spec.fallbackProviderId,
                providerIds = ids,
                logoUrl = main?.logoPath?.let { "$IMG/w154$it" },
                networkId = spec.networkId,
                wordmarkUrl = wordmarks[spec.key],
                tileColor = spec.tileColor,
                wordmarkWhite = spec.wordmarkWhite
            )
        }
        if (known.isNotEmpty()) services = resolved
        resolved
    }

    suspend fun service(key: String): NxsService? = services().firstOrNull { it.key == key }

    private val wordmarkCache = ConcurrentHashMap<String, String>()

    /**
     * The service's real logo (its wordmark, e.g. Netflix's red NETFLIX), from TMDB's network
     * logos, loaded when its tile is shown and kept for a week. Nothing is bundled with the app.
     */
    suspend fun wordmarkFor(service: NxsService): String? {
        wordmarkCache[service.key]?.let { return it }
        disk.readWordmark(service.key)?.let { wordmarkCache[service.key] = it; return it }
        val id = service.networkId ?: return null
        val path = runCatching {
            kotlinx.coroutines.withTimeout(10_000) { tmdbApi.getNetworkDetails(id, key) }.body()?.logoPath
        }.getOrNull() ?: KNOWN_WORDMARKS[service.key]
        // TMDB keeps some logos as SVG; asking for .png gets a picture Android can show.
        val url = path?.let { "$IMG/w500" + it.replace(".svg", ".png") } ?: return null
        wordmarkCache[service.key] = url
        disk.writeWordmark(service.key, url)
        return url
    }

    // ------------------------------------------------------------------ Home

    /**
     * What's popular on the big streaming services in the chosen country (US unless changed):
     * the first three pages of TMDB's "streaming here, most popular" list. Home's rows come from
     * this, so they show what people in that country can watch and are watching.
     */
    private suspend fun streamingPool(type: String): List<TmdbDiscoverResult> = cached("pool:$type") {
        val p = services().flatMap { it.providerIds }.distinct().joinToString("|")
        coroutineScope {
            (1..3).map { page ->
                async {
                    load {
                        if (type == "movie") {
                            tmdbApi.discoverMovies(
                                apiKey = key, page = page, sortBy = "popularity.desc",
                                watchRegion = region, withWatchProviders = p, withWatchMonetizationTypes = "flatrate"
                            )
                        } else {
                            tmdbApi.discoverTv(
                                apiKey = key, page = page, sortBy = "popularity.desc",
                                watchRegion = region, withWatchProviders = p, withWatchMonetizationTypes = "flatrate"
                            )
                        }
                    }
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }
    }

    /**
     * What's trending right now, as TMDB ids, most trending first. From Trakt (what its viewers,
     * mostly in the US, are watching right now) unless TMDB is chosen in Settings. TMDB's own
     * "trending" list is worldwide, so it isn't used: TMDB mode ranks by popularity on the
     * country's services instead (an empty list here).
     */
    private suspend fun trendingIds(type: String): List<Int> = cached("trending:$type:${trendingSource()}") {
        if (trendingSource() == "trakt") traktTrending(type) else emptyList()
    }

    private fun trendingSource(): String = com.nuvio.tv.nxs.settings.NxsPrefs.trendingSource.value

    /** Trakt's trending movies or shows (two pages of 100), as TMDB ids. */
    private suspend fun traktTrending(type: String): List<Int> {
        val clientId = com.nuvio.tv.BuildConfig.TRAKT_CLIENT_ID
        if (clientId.isBlank()) return emptyList()
        val kind = if (type == "movie") "movies" else "shows"
        val item = if (type == "movie") "movie" else "show"
        return coroutineScope {
            (1..2).map { page ->
                async {
                    val body = getText("https://api.trakt.tv/$kind/trending?limit=100&page=$page") {
                        header("trakt-api-version", "2")
                        header("trakt-api-key", clientId)
                    } ?: return@async emptyList<Int>()
                    runCatching {
                        val arr = org.json.JSONArray(body)
                        (0 until arr.length()).mapNotNull { i ->
                            arr.optJSONObject(i)?.optJSONObject(item)?.optJSONObject("ids")
                                ?.optInt("tmdb", 0)?.takeIf { it > 0 }
                        }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinct()
        }
    }

    /** A plain GET (on a background thread), or null if it fails. */
    private suspend fun getText(url: String, extra: okhttp3.Request.Builder.() -> Unit = {}): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                kotlinx.coroutines.withTimeout(15_000) {
                    val request = okhttp3.Request.Builder().url(url).apply(extra).build()
                    okHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) response.body?.string() else {
                            Log.w(TAG, "GET $url -> ${response.code}"); null
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "GET $url failed: ${it.message}") }.getOrNull()
        }

    /**
     * Ranks [pool] (titles streaming here) by what's trending, then tops it up with the most
     * popular of the rest. In the US the top-up keeps to English-language titles, so a worldwide
     * popularity spike doesn't fill a US list with titles few people here are watching.
     */
    private fun <T> rankByTrending(pool: List<T>, trending: List<Int>, id: (T) -> Int, language: (T) -> String?): List<T> {
        val byId = pool.associateBy(id)
        val ranked = trending.mapNotNull { byId[it] }
        val seen = ranked.map(id).toSet()
        val rest = pool.filter { id(it) !in seen }
        val topUp = if (region == "US") rest.filter { language(it) == "en" } + rest.filter { language(it) != "en" } else rest
        return ranked + topUp
    }

    /** Trending titles that are streaming in the chosen country, most trending first. */
    private suspend fun trendingHere(type: String): List<TmdbDiscoverResult> =
        rankByTrending(streamingPool(type), trendingIds(type), { it.id }, { it.originalLanguage })

    // ------------------------------------------------------------------ Netflix's official Top 10

    /** One week of Netflix's official Top 10 for a country: titles in rank order. */
    private data class NetflixWeek(val weekStart: String, val weekEnd: String, val movies: List<String>, val shows: List<String>)

    /**
     * Netflix's official weekly Top 10 for the chosen country. Netflix publishes it at
     * netflix.com/tudum/top10; a small job in the NxS repository copies the newest week into a
     * tiny file (top10-netflix.json) each day, so the TV doesn't download Netflix's whole archive.
     */
    private suspend fun netflixWeek(): NetflixWeek = cached("netflix-official:$region") {
        val body = getText(NETFLIX_TOP10_URL)
        runCatching {
            val root = org.json.JSONObject(body ?: return@runCatching null)
            val c = root.getJSONObject("countries").optJSONObject(region) ?: return@runCatching null
            fun names(key: String) = c.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("title") } }.orEmpty()
            NetflixWeek(root.optString("week_start"), root.optString("week_end"), names("movies"), names("shows"))
        }.getOrNull() ?: NetflixWeek("", "", emptyList(), emptyList())
    }

    private val matchCache = ConcurrentHashMap<String, NxsTitle>()

    /**
     * Finds Netflix's titles on TMDB. Netflix's names aren't always TMDB's ("Dr. Seuss' The
     * Grinch" is TMDB's "The Grinch"), so: a title that's on Netflix here and whose name matches
     * (or is part of Netflix's name) wins; a same-name title not on Netflix (like "The Grinch
     * Musical") only if nothing on Netflix fits.
     */
    private suspend fun matchTitles(names: List<String>, isMovie: Boolean, onNetflix: List<NxsTitle>): List<NxsTitle> = coroutineScope {
        val type = if (isMovie) "movie" else "tv"
        val netflix = services().firstOrNull { it.key == "netflix" }
        fun norm(t: String) = t.lowercase(Locale.US).replace("&", "and").replace(Regex("[^a-z0-9 ]"), "").replace(Regex("\\s+"), " ").trim()
        names.map { name ->
            async {
                matchCache["$type:$name"]?.let { return@async it }
                val want = norm(name)
                fun fits(t: NxsTitle): Int {
                    val have = norm(t.title)
                    return when {
                        have == want -> 2
                        have.length >= 4 && (want.endsWith(" $have") || want.startsWith("$have ")) -> 1
                        else -> 0
                    }
                }
                onNetflix.filter { fits(it) > 0 }.maxByOrNull { fits(it) }?.let { matchCache["$type:$name"] = it; return@async it }
                // Searched as Netflix writes it and, for names like "Dr. Seuss' The Grinch", without the part before the apostrophe.
                val queries = listOfNotNull(name, name.substringAfter("' ", "").takeIf { it.length >= 3 })
                val found = queries.flatMap { q -> load { tmdbApi.searchMulti(key, q) } }
                    .filter { it.mediaType == type }.distinctBy { it.id }.map { it.toTitle(isMovie) }
                val candidates = found.filter { fits(it) > 0 }.sortedByDescending { fits(it) }.take(4)
                var pick: NxsTitle? = null
                if (netflix != null) {
                    for (c in candidates) {
                        val ids = runCatching {
                            tmdbApi.getTitleWatchProviders(type, c.tmdbId, key).body()?.results?.get(region)?.flatrate.orEmpty().map { it.providerId }
                        }.getOrDefault(emptyList())
                        if (ids.any { it in netflix.providerIds }) { pick = c; break }
                    }
                }
                pick = pick ?: candidates.firstOrNull() ?: found.firstOrNull()
                pick?.also { matchCache["$type:$name"] = it }
            }
        }.awaitAll().filterNotNull().distinctBy { it.key }
    }

    private fun weekLabel(w: NetflixWeek): String? = runCatching {
        val f = java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.US)
        "Netflix's official list · ${LocalDate.parse(w.weekStart).format(f)} – ${LocalDate.parse(w.weekEnd).format(f)}"
    }.getOrNull()

    suspend fun heroCandidates(): List<NxsTitle> = cached("hero") {
        coroutineScope {
            val movies = async { trendingHere("movie").map { it.toTitle(true) } }
            val shows = async { trendingHere("tv").map { it.toTitle(false) } }
            interleave(shows.await(), movies.await()).filter { it.heroUrl != null }.take(6)
        }
    }

    suspend fun topTenShowsToday(): List<NxsTitle> = cached("top10tv") {
        trendingHere("tv").map { it.toTitle(false) }.filter { it.backdropUrl != null }.take(10)
    }

    suspend fun popularMovies(): List<NxsTitle> = cached("popmovie") {
        streamingPool("movie").map { it.toTitle(true) }.filter { it.backdropUrl != null }
    }

    suspend fun popularShows(): List<NxsTitle> = cached("poptv") {
        streamingPool("tv").map { it.toTitle(false) }.filter { it.backdropUrl != null }
    }

    // ------------------------------------------------------------------ search

    /** Movies and shows matching [query] (TMDB), best matches first; pages 1–2. */
    suspend fun search(query: String): List<NxsTitle> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return cached("search:${q.lowercase()}") {
            coroutineScope {
                (1..2).map { page -> async { load { tmdbApi.searchMulti(key, q, page = page) } } }.awaitAll().flatten()
            }.filter { it.mediaType == "movie" || it.mediaType == "tv" }
                .distinctBy { "${it.mediaType}:${it.id}" }
                .map { it.toTitle(it.mediaType == "movie") }
        }
    }

    /** What's popular right now in the chosen country, for Search before anything is typed. */
    suspend fun popularNow(): List<NxsTitle> =
        interleave(topTenShowsToday(), popularMovies().take(10)).take(12)

    // ------------------------------------------------------------------ title artwork

    private val artCache = ConcurrentHashMap<String, NxsTitleArt>()
    private val artLimit = Semaphore(6)

    /**
     * The title's own artwork from TMDB: its logo and, when there is one, a backdrop with the
     * title written on it (what Prime Video and Netflix use on their cards).
     */
    suspend fun titleArt(title: NxsTitle): NxsTitleArt {
        artCache[title.key]?.let { return it }
        disk.readArt(title.key)?.let { artCache[title.key] = it; return it }
        val images = artLimit.withPermit {
            runCatching {
                kotlinx.coroutines.withTimeout(10_000) {
                    if (title.isMovie) tmdbApi.getMovieImages(title.tmdbId, key) else tmdbApi.getTvImages(title.tmdbId, key)
                }.body()
            }.getOrNull()
        } ?: return NxsTitleArt(null, null)
        val logo = images.logos.orEmpty().let { l -> l.firstOrNull { it.iso6391 == "en" } ?: l.firstOrNull { it.iso6391 == null } }
        val titled = images.backdrops.orEmpty().firstOrNull { it.iso6391 == "en" }
        val art = NxsTitleArt(
            logoUrl = logo?.filePath?.let { "$IMG/w500" + it.replace(".svg", ".png") },
            titledBackdropUrl = titled?.filePath?.let { "$IMG/w780$it" }
        )
        artCache[title.key] = art
        disk.writeArt(title.key, art)
        return art
    }

    suspend fun titleLogo(title: NxsTitle): String? = titleArt(title).logoUrl

    // ------------------------------------------------------------------ badges

    /** Which of NxS's services [title] streams on in this country (subscription), or null. */
    suspend fun serviceFor(title: NxsTitle): NxsService? {
        val all = services()
        val known = badgeCache[title.key] ?: disk.readBadge(title.key)?.also { badgeCache[title.key] = it }
        if (known != null) return all.firstOrNull { it.key == known }
        val providerIds = badgeLimit.withPermit {
            runCatching {
                tmdbApi.getTitleWatchProviders(if (title.isMovie) "movie" else "tv", title.tmdbId, key)
                    .body()?.results?.get(region)?.flatrate.orEmpty().map { it.providerId }
            }.getOrNull()
        } ?: return null
        val match = all.firstOrNull { service -> service.providerIds.any { it in providerIds } }
        badgeCache[title.key] = match?.key ?: ""
        disk.writeBadge(title.key, match?.key ?: "")
        return match
    }

    // ------------------------------------------------------------------ a service's own page

    suspend fun servicePage(service: NxsService): List<NxsRow> = cached("service:${service.key}") {
        // "|" means "on any of these" to TMDB.
        val p = service.providerIds.joinToString("|")
        val today = LocalDate.now().toString()
        coroutineScope {
            fun movies(sort: String, genres: String? = null, votes: Int? = null, released: Boolean = false, page: Int = 1) = async {
                load {
                    tmdbApi.discoverMovies(
                        apiKey = key, page = page, sortBy = sort, withGenres = genres, voteCountGte = votes,
                        releaseDateLte = if (released) today else null,
                        watchRegion = region, withWatchProviders = p, withWatchMonetizationTypes = "flatrate"
                    )
                }.map { it.toTitle(true) }
            }
            fun shows(sort: String, genres: String? = null, votes: Int? = null, released: Boolean = false, network: Int? = null, page: Int = 1) = async {
                load {
                    tmdbApi.discoverTv(
                        apiKey = key, page = page, sortBy = sort, withGenres = genres, voteCountGte = votes,
                        firstAirDateLte = if (released) today else null,
                        withNetworks = network?.toString(),
                        watchRegion = if (network == null) region else null,
                        withWatchProviders = if (network == null) p else null,
                        withWatchMonetizationTypes = if (network == null) "flatrate" else null
                    )
                }.map { it.toTitle(false) }
            }

            val popularShows = shows("popularity.desc")
            val popularMovies = movies("popularity.desc")
            val originals = service.networkId?.let { shows("popularity.desc", network = it) }
            val topShows = shows("vote_average.desc", votes = 300)
            val topMovies = movies("vote_average.desc", votes = 500)
            val newShows = shows("first_air_date.desc", votes = 5, released = true)
            val newMovies = movies("primary_release_date.desc", votes = 10, released = true)
            val genreRows = GENRES.map { g ->
                Triple(g.name, g.tv?.let { shows("popularity.desc", genres = it.toString()) },
                    g.movie?.let { movies("popularity.desc", genres = it.toString()) })
            }

            // Top 10s for this service. Netflix: its own official weekly Top 10. The others don't
            // publish one, so: what's trending right now (Trakt, or TMDB if chosen) that's on this
            // service in the chosen country, topped up with its most popular.
            val trendShows = async { trendingIds("tv") }
            val trendMovies = async { trendingIds("movie") }
            val official = if (service.key == "netflix") async { netflixWeek() } else null
            fun topTen(trending: List<Int>, pool: List<NxsTitle>): List<NxsTitle> =
                rankByTrending(pool, trending, { it.tmdbId }, { it.language }).filter { it.backdropUrl != null }.take(10)
            val showsPool = popularShows.await()
            val moviesPool = popularMovies.await()
            // Deeper lists (three pages) to find today's trending titles on this service.
            val showsDeep = (showsPool + listOf(shows("popularity.desc", page = 2), shows("popularity.desc", page = 3)).awaitAll().flatten()).distinctBy { it.tmdbId }
            val moviesDeep = (moviesPool + listOf(movies("popularity.desc", page = 2), movies("popularity.desc", page = 3)).awaitAll().flatten()).distinctBy { it.tmdbId }

            val rows = mutableListOf<NxsRow>()
            val place = if (region == "US") " in the US" else ""
            val week = official?.await()?.takeIf { it.shows.isNotEmpty() || it.movies.isNotEmpty() }
            if (week != null) {
                val shows = matchTitles(week.shows, false, showsDeep).filter { it.backdropUrl != null }.take(10)
                val movies = matchTitles(week.movies, true, moviesDeep).filter { it.backdropUrl != null }.take(10)
                val note = weekLabel(week)
                if (shows.isNotEmpty()) rows += NxsRow("Top 10 shows on Netflix$place this week", note, shows, ranked = true)
                if (movies.isNotEmpty()) rows += NxsRow("Top 10 movies on Netflix$place this week", note, movies, ranked = true)
            } else {
                val top10Shows = topTen(trendShows.await(), showsDeep)
                val top10Movies = topTen(trendMovies.await(), moviesDeep)
                val note = if (trendingSource() == "trakt") "what viewers are watching now (Trakt)" else "most popular right now (TMDB)"
                if (top10Shows.isNotEmpty()) rows += NxsRow("Trending shows on ${service.name}$place", note, top10Shows, ranked = true)
                if (top10Movies.isNotEmpty()) rows += NxsRow("Trending movies on ${service.name}$place", note, top10Movies, ranked = true)
            }
            rows += NxsRow("Popular on ${service.name}", "most watched right now",
                byPopularity(showsPool + moviesPool))
            originals?.await()?.let { rows += NxsRow("${service.name} Originals", "made by ${service.name}", it) }
            rows += NxsRow("Top shows", "highest rated", topShows.await())
            rows += NxsRow("Top movies", "highest rated", topMovies.await())
            rows += NxsRow("New on ${service.name}", "recently released",
                interleave(newShows.await(), newMovies.await()))
            genreRows.forEach { (name, tv, movie) ->
                rows += NxsRow(name, null, byPopularity(tv?.await().orEmpty() + movie?.await().orEmpty()))
            }
            rows.map { row -> row.copy(items = row.items.filter { it.backdropUrl != null }.distinctBy { it.key }) }
                .filter { it.items.isNotEmpty() }
        }
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun load(call: suspend () -> Response<TmdbDiscoverResponse>): List<TmdbDiscoverResult> {
        if (key.isBlank()) return emptyList()
        return runCatching {
            val response = kotlinx.coroutines.withTimeout(15_000) { call() }
            if (!response.isSuccessful) {
                lastError = when (response.code()) {
                    401 -> "TMDB didn't accept your key. Check it in Settings › TMDB."
                    429 -> "TMDB is busy right now (too many requests). Try again in a minute."
                    else -> "TMDB answered with error ${response.code()}."
                }
            }
            response.body()?.results.orEmpty()
        }.onFailure {
            Log.w(TAG, "TMDB request failed: ${it.message}")
            lastError = "Couldn't reach TMDB (${it.javaClass.simpleName}). Check the internet connection or VPN."
        }.getOrElse { emptyList() }
    }

    private fun TmdbDiscoverResult.toTitle(movie: Boolean) = NxsTitle(
        tmdbId = id,
        isMovie = movie,
        title = (if (movie) title else name) ?: title ?: name ?: originalTitle ?: originalName ?: "",
        overview = overview?.takeIf { it.isNotBlank() },
        backdropUrl = backdropPath?.let { "$IMG/w780$it" },
        heroUrl = backdropPath?.let { "$IMG/w1280$it" },
        year = (releaseDate ?: firstAirDate)?.take(4)?.takeIf { it.length == 4 },
        rating = voteAverage?.takeIf { (voteCount ?: 0) > 20 && it > 0.0 },
        genres = genreIds.orEmpty().mapNotNull { GENRE_NAMES[it] }.distinct().take(2),
        popularity = popularity ?: 0.0,
        released = (releaseDate ?: firstAirDate)?.takeIf { it.length == 10 },
        language = originalLanguage
    )

    private fun byPopularity(items: List<NxsTitle>) = items.sortedByDescending { it.popularity }

    private fun interleave(a: List<NxsTitle>, b: List<NxsTitle>): List<NxsTitle> {
        val out = ArrayList<NxsTitle>(a.size + b.size)
        for (i in 0 until maxOf(a.size, b.size)) {
            a.getOrNull(i)?.let(out::add)
            b.getOrNull(i)?.let(out::add)
        }
        return out
    }

    private data class Genre(val name: String, val tv: Int?, val movie: Int?)

    companion object {
        private const val TAG = "NxsCatalog"
        private const val IMG = "https://image.tmdb.org/t/p"
        private const val CACHE_MS = 30 * 60 * 1000L
        /** Netflix's official Top 10 (newest week, every country), copied daily by the repo's top10 job. */
        private const val NETFLIX_TOP10_URL = "https://github.com/knoebones/NxS/releases/download/top10/top10-netflix.json"

        private val GENRES = listOf(
            Genre("Crime", 80, 80),
            Genre("Action & Adventure", 10759, 28),
            Genre("Drama", 18, 18),
            Genre("Comedy", 35, 35),
            Genre("Sci-Fi & Fantasy", 10765, 878),
            Genre("Reality", 10764, null),
            Genre("Documentaries", 99, 99)
        )

        /** TMDB's standard genre ids, movies and shows together. */
        private val GENRE_NAMES = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
            99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
            27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance",
            878 to "Sci-Fi", 53 to "Thriller", 10752 to "War", 37 to "Western",
            10759 to "Action", 10762 to "Kids", 10763 to "News", 10764 to "Reality",
            10765 to "Sci-Fi", 10766 to "Soap", 10767 to "Talk", 10768 to "War"
        )
    }
}

/** Logo paths known to be right, used if TMDB can't be reached for one. */
private val KNOWN_WORDMARKS = mapOf(
    "netflix" to "/wwemzKWzjKYJFfCeiB57q3r4Bcm.png"
)
