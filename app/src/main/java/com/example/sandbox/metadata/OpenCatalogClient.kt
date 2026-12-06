package com.example.sandbox.metadata

import com.example.core.model.MediaCategory
import com.example.core.model.MetadataLanguagePreference
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.MetadataSource
import com.example.core.model.VideoMetadataDraft
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Free, zero-API-key metadata catalog client querying:
 * - Wikipedia ES & Wikidata ES (Movies, Series, Anime natively in Spanish)
 * - AniList GraphQL (Anime, multi-candidate fuzzy ranking)
 * - Jikan v4 / MyAnimeList REST (Anime & episode titles)
 * - TVMaze REST (Series & Episodes, multi-candidate fuzzy ranking)
 * - iTunes Search ES API (Movies localized in Spanish)
 */
class OpenCatalogClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .build(),
    val circuitBreaker: SourceCircuitBreaker = SourceCircuitBreaker(),
    val queryCache: MetadataQueryCache = MetadataQueryCache(),
) {

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun searchAniListAnime(
        videoUri: String,
        query: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        yearHint: Int? = null,
        languagePref: MetadataLanguagePreference = MetadataLanguagePreference.SPANISH_FIRST,
        minConfidence: Float = 0.65f,
        networkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
        enrichWithWikipediaEs: Boolean = false,
    ): VideoMetadataDraft? {
        if (query.isBlank() || !circuitBreaker.isAvailable(MetadataProviderKey.ANILIST)) return null

        val cached = queryCache.get(query, MediaCategory.ANIME, "${languagePref.name}:ani", videoUri, season, episode, originalFileName)
        if (cached != null) return cached

        val graphQuery = """
            query (${"$"}search: String) {
              Page(page: 1, perPage: 5) {
                media(search: ${"$"}search, type: ANIME, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                  title { romaji english native }
                  synonyms
                  description(asHtml: false)
                  seasonYear
                  episodes
                  genres
                  coverImage { extraLarge large }
                  studios(isMain: true) { nodes { name } }
                }
              }
            }
        """.trimIndent()

        for (variant in MetadataTitleMatcher.buildQueryVariants(query)) {
            val payload = buildJsonObject {
                put("query", graphQuery)
                put("variables", buildJsonObject { put("search", variant) })
            }
            val body = executePostJsonWithRetry(
                provider = MetadataProviderKey.ANILIST,
                url = "https://graphql.anilist.co",
                payload = payload,
                profile = networkProfile,
            ) ?: continue

            val parsed = parseAniListPageResponse(
                body = body,
                searchQuery = variant,
                yearHint = yearHint,
                videoUri = videoUri,
                season = season,
                episode = episode,
                originalFileName = originalFileName,
                languagePref = languagePref,
                minConfidence = minConfidence,
            ) ?: continue

            val finalDraft = if (
                enrichWithWikipediaEs &&
                languagePref != MetadataLanguagePreference.ORIGINAL_FIRST
            ) {
                enrichSpanishSynopsisFromWikipedia(parsed, parsed.title.substringBefore(" S0").substringBefore(" E0"), networkProfile)
            } else {
                parsed
            }

            queryCache.put(query, MediaCategory.ANIME, "${languagePref.name}:ani", season, episode, finalDraft)
            return finalDraft
        }
        return null
    }

    fun searchJikanAnime(
        videoUri: String,
        query: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        yearHint: Int? = null,
        languagePref: MetadataLanguagePreference = MetadataLanguagePreference.SPANISH_FIRST,
        minConfidence: Float = 0.65f,
        networkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
        enrichWithWikipediaEs: Boolean = false,
    ): VideoMetadataDraft? {
        if (query.isBlank() || !circuitBreaker.isAvailable(MetadataProviderKey.JIKAN)) return null

        val cached = queryCache.get(query, MediaCategory.ANIME, "${languagePref.name}:jikan", videoUri, season, episode, originalFileName)
        if (cached != null) return cached

        for (variant in MetadataTitleMatcher.buildQueryVariants(query)) {
            val encoded = URLEncoder.encode(variant, "UTF-8")
            val body = executeGetWithRetry(
                provider = MetadataProviderKey.JIKAN,
                url = "https://api.jikan.moe/v4/anime?q=$encoded&limit=5&sfw=true",
                profile = networkProfile,
            ) ?: continue

            val candidate = parseJikanResponse(
                body = body,
                searchQuery = variant,
                yearHint = yearHint,
                videoUri = videoUri,
                season = season,
                episode = episode,
                originalFileName = originalFileName,
                languagePref = languagePref,
                minConfidence = minConfidence,
            ) ?: continue

            val (draft, malId) = candidate
            var enrichedDraft = draft
            if (malId > 0 && episode != null && circuitBreaker.isAvailable(MetadataProviderKey.JIKAN)) {
                val epBody = executeGetWithRetry(
                    provider = MetadataProviderKey.JIKAN,
                    url = "https://api.jikan.moe/v4/anime/$malId/episodes/$episode",
                    profile = networkProfile.copyOrFastest(),
                )
                val epTitle = epBody?.let {
                    runCatching {
                        parseObj(it)?.obj("data")?.str("title")?.takeIf { t -> t.isNotBlank() }
                    }.getOrNull()
                }
                if (!epTitle.isNullOrBlank()) {
                    val baseOnly = draft.title.substringBefore(" S0").substringBefore(" E0")
                    val seasonPrefix = season?.let { "S%02d".format(it) } ?: "S01"
                    enrichedDraft = enrichedDraft.copy(
                        title = "$baseOnly ${seasonPrefix}E%02d - $epTitle".format(episode),
                    )
                }
            }

            if (enrichWithWikipediaEs && languagePref != MetadataLanguagePreference.ORIGINAL_FIRST) {
                val baseTitle = enrichedDraft.title.substringBefore(" S0").substringBefore(" E0").substringBefore(" - ")
                enrichedDraft = enrichSpanishSynopsisFromWikipedia(enrichedDraft, baseTitle, networkProfile)
            }

            queryCache.put(query, MediaCategory.ANIME, "${languagePref.name}:jikan", season, episode, enrichedDraft)
            return enrichedDraft
        }
        return null
    }

    fun searchTvMazeSeries(
        videoUri: String,
        query: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        yearHint: Int? = null,
        languagePref: MetadataLanguagePreference = MetadataLanguagePreference.SPANISH_FIRST,
        minConfidence: Float = 0.65f,
        networkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
        enrichWithWikipediaEs: Boolean = false,
    ): VideoMetadataDraft? {
        if (query.isBlank() || !circuitBreaker.isAvailable(MetadataProviderKey.TVMAZE)) return null

        val cached = queryCache.get(query, MediaCategory.SERIES, "${languagePref.name}:tvm", videoUri, season, episode, originalFileName)
        if (cached != null) return cached

        for (variant in MetadataTitleMatcher.buildQueryVariants(query)) {
            val encoded = URLEncoder.encode(variant, "UTF-8")
            val searchBody = executeGetWithRetry(
                provider = MetadataProviderKey.TVMAZE,
                url = "https://api.tvmaze.com/search/shows?q=$encoded",
                profile = networkProfile,
            ) ?: continue

            val showJson = selectBestTvMazeShow(
                searchArrayBody = searchBody,
                searchQuery = variant,
                yearHint = yearHint,
                minConfidence = minConfidence,
            ) ?: continue

            val showId = showJson.intOrNull("id") ?: -1
            val showName = showJson.str("name").takeIf { it.isNotBlank() } ?: continue
            val showSummary = stripHtml(showJson.str("summary"))
            val networkName = showJson.obj("network")?.str("name")?.takeIf { it.isNotBlank() }
                ?: showJson.obj("webChannel")?.str("name")?.takeIf { it.isNotBlank() }
                ?: ""
            val year = showJson.str("premiered").take(4).toIntOrNull()
            val rawGenres = showJson.arr("genres")?.mapNotNull {
                (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content?.takeIf { s -> s.isNotBlank() }
            }.orEmpty()
            val genres = localizeGenres(rawGenres, languagePref)
            val poster = showJson.obj("image")?.let { img ->
                img.str("original").takeIf { it.isNotBlank() }
                    ?: img.str("medium").takeIf { it.isNotBlank() }
            }

            var episodeTitleSuffix = ""
            var finalSummary = showSummary
            if (showId > 0 && season != null && episode != null) {
                val epBody = executeGetWithRetry(
                    provider = MetadataProviderKey.TVMAZE,
                    url = "https://api.tvmaze.com/shows/$showId/episodebynumber?season=$season&number=$episode",
                    profile = networkProfile,
                )
                if (!epBody.isNullOrBlank()) {
                    parseObj(epBody)?.let { epJson ->
                        val epName = epJson.str("name").takeIf { it.isNotBlank() }
                        val epSummary = stripHtml(epJson.str("summary"))
                        if (epName != null) {
                            val code = "S%02dE%02d".format(season, episode)
                            episodeTitleSuffix = " $code - $epName"
                        }
                        if (epSummary.isNotBlank()) {
                            finalSummary = epSummary
                        }
                    }
                }
            }

            val isAnimeTag = rawGenres.any { it.contains("Anime", ignoreCase = true) }
            val matchScore = MetadataTitleMatcher.scoreCandidate(
                query = variant,
                candidateTitles = listOf(showName),
                queryYear = yearHint,
                candidateYear = year,
            ).coerceIn(0.65f, 0.96f)

            val finalTitle = if (episodeTitleSuffix.isNotBlank()) {
                "$showName$episodeTitleSuffix"
            } else if (season != null && episode != null) {
                "$showName S%02dE%02d".format(season, episode)
            } else {
                showName
            }

            var draft = VideoMetadataDraft(
                videoUri = videoUri,
                title = finalTitle,
                category = if (isAnimeTag) MediaCategory.ANIME else MediaCategory.SERIES,
                synopsis = finalSummary,
                studioOrAuthor = networkName,
                seasonNumber = season,
                episodeNumber = episode,
                releaseYear = year,
                genres = genres,
                posterRemoteUrl = poster,
                customFileName = originalFileName,
                source = MetadataSource.TVMAZE,
                confidence = matchScore,
            )

            if (enrichWithWikipediaEs && languagePref != MetadataLanguagePreference.ORIGINAL_FIRST) {
                draft = enrichSpanishSynopsisFromWikipedia(draft, showName, networkProfile)
            }

            queryCache.put(query, MediaCategory.SERIES, "${languagePref.name}:tvm", season, episode, draft)
            return draft
        }
        return null
    }

    fun searchOpenMovieCatalog(
        videoUri: String,
        query: String,
        yearHint: Int?,
        originalFileName: String,
        languagePref: MetadataLanguagePreference = MetadataLanguagePreference.SPANISH_FIRST,
        minConfidence: Float = 0.65f,
        networkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
    ): VideoMetadataDraft? {
        if (query.isBlank() || !circuitBreaker.isAvailable(MetadataProviderKey.ITUNES_ES)) return null

        val cached = queryCache.get(query, MediaCategory.MOVIES, "${languagePref.name}:itunes", videoUri, null, null, originalFileName)
        if (cached != null) return cached

        val countryCodes = if (languagePref == MetadataLanguagePreference.ORIGINAL_FIRST) {
            listOf("us", "es")
        } else {
            listOf("es", "mx", "us")
        }

        for (variant in MetadataTitleMatcher.buildQueryVariants(query)) {
            val encoded = URLEncoder.encode(variant, "UTF-8")
            for (country in countryCodes) {
                val langParam = if (country == "us") "en_us" else "es_es"
                val body = executeGetWithRetry(
                    provider = MetadataProviderKey.ITUNES_ES,
                    url = "https://itunes.apple.com/search?media=movie&entity=movie&country=$country&lang=$langParam&limit=6&term=$encoded",
                    profile = networkProfile,
                ) ?: continue

                val parsed = parseItunesMovieResponse(
                    body = body,
                    videoUri = videoUri,
                    yearHint = yearHint,
                    originalFileName = originalFileName,
                    searchQuery = variant,
                    minConfidence = minConfidence,
                )
                if (parsed != null) {
                    queryCache.put(query, MediaCategory.MOVIES, "${languagePref.name}:itunes", null, null, parsed)
                    return parsed
                }
            }
        }
        return null
    }

    fun searchWikipediaSpanish(
        videoUri: String,
        query: String,
        preferredCategory: MediaCategory,
        season: Int?,
        episode: Int?,
        yearHint: Int?,
        originalFileName: String,
        minConfidence: Float = 0.65f,
        networkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
    ): VideoMetadataDraft? {
        if (query.isBlank() || !circuitBreaker.isAvailable(MetadataProviderKey.WIKIPEDIA_ES)) return null

        val cached = queryCache.get(query, preferredCategory, "es:wiki", videoUri, season, episode, originalFileName)
        if (cached != null) return cached

        val categoryHintKeyword = when (preferredCategory) {
            MediaCategory.ANIME -> "anime"
            MediaCategory.SERIES -> "serie"
            else -> "película"
        }

        for (variant in MetadataTitleMatcher.buildQueryVariants(query)) {
            val candidates = linkedSetOf<String>()
            val wikiSearchUrl = "https://es.wikipedia.org/w/api.php?action=query&list=search&srsearch=" +
                URLEncoder.encode("$variant $categoryHintKeyword", "UTF-8") +
                "&format=json&utf8=1&srlimit=5"
            executeGetWithRetry(MetadataProviderKey.WIKIPEDIA_ES, wikiSearchUrl, networkProfile)?.let { body ->
                parseObj(body)?.obj("query")?.arr("search")?.forEach { elem ->
                    (elem as? JsonObject)?.str("title")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
                }
            }

            val wikiPlainUrl = "https://es.wikipedia.org/w/api.php?action=query&list=search&srsearch=" +
                URLEncoder.encode(variant, "UTF-8") +
                "&format=json&utf8=1&srlimit=4"
            executeGetWithRetry(MetadataProviderKey.WIKIPEDIA_ES, wikiPlainUrl, networkProfile)?.let { body ->
                parseObj(body)?.obj("query")?.arr("search")?.forEach { elem ->
                    (elem as? JsonObject)?.str("title")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
                }
            }

            if (candidates.isEmpty()) continue

            var bestDraft: VideoMetadataDraft? = null
            var bestScore = 0f

            for (pageTitle in candidates.take(4)) {
                val slug = URLEncoder.encode(pageTitle.replace(' ', '_'), "UTF-8")
                val summaryBody = executeGetWithRetry(
                    provider = MetadataProviderKey.WIKIPEDIA_ES,
                    url = "https://es.wikipedia.org/api/rest_v1/page/summary/$slug",
                    profile = networkProfile,
                ) ?: continue

                val candidateDraft = parseWikipediaSummaryResponse(
                    body = summaryBody,
                    searchQuery = variant,
                    preferredCategory = preferredCategory,
                    season = season,
                    episode = episode,
                    yearHint = yearHint,
                    videoUri = videoUri,
                    originalFileName = originalFileName,
                ) ?: continue

                if (candidateDraft.confidence > bestScore) {
                    bestScore = candidateDraft.confidence
                    bestDraft = candidateDraft
                }
                if (bestScore >= 0.92f) break
            }

            if (bestDraft != null && bestDraft.confidence >= minConfidence) {
                queryCache.put(query, preferredCategory, "es:wiki", season, episode, bestDraft)
                return bestDraft
            }
        }
        return null
    }

    private fun enrichSpanishSynopsisFromWikipedia(
        baseDraft: VideoMetadataDraft,
        lookupTitle: String,
        networkProfile: MetadataNetworkProfile,
    ): VideoMetadataDraft {
        if (!circuitBreaker.isAvailable(MetadataProviderKey.WIKIPEDIA_ES)) return baseDraft
        val wikiHit = searchWikipediaSpanish(
            videoUri = baseDraft.videoUri,
            query = lookupTitle,
            preferredCategory = baseDraft.category,
            season = baseDraft.seasonNumber,
            episode = baseDraft.episodeNumber,
            yearHint = baseDraft.releaseYear,
            originalFileName = baseDraft.customFileName,
            minConfidence = 0.72f,
            networkProfile = networkProfile,
        ) ?: return baseDraft

        return baseDraft.copy(
            synopsis = wikiHit.synopsis.takeIf { it.length > 35 } ?: baseDraft.synopsis,
            posterRemoteUrl = baseDraft.posterRemoteUrl ?: wikiHit.posterRemoteUrl,
            releaseYear = baseDraft.releaseYear ?: wikiHit.releaseYear,
        )
    }

    internal fun parseAniListResponse(
        body: String,
        videoUri: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
    ): VideoMetadataDraft? {
        val media = parseObj(body)?.obj("data")?.obj("Media") ?: return null
        return parseAniListMediaObject(
            media = media,
            videoUri = videoUri,
            season = season,
            episode = episode,
            originalFileName = originalFileName,
            languagePref = MetadataLanguagePreference.ORIGINAL_FIRST,
            confidence = 0.90f,
        )
    }

    internal fun parseAniListPageResponse(
        body: String,
        searchQuery: String,
        yearHint: Int?,
        videoUri: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        languagePref: MetadataLanguagePreference,
        minConfidence: Float,
    ): VideoMetadataDraft? {
        val data = parseObj(body)?.obj("data") ?: return null
        data.obj("Media")?.let { single ->
            return parseAniListMediaObject(single, videoUri, season, episode, originalFileName, languagePref, 0.90f)
        }
        val mediaArr = data.obj("Page")?.arr("media") ?: return null
        if (mediaArr.isEmpty()) return null

        var bestObj: JsonObject? = null
        var bestScore = 0f
        for (elem in mediaArr) {
            val obj = elem as? JsonObject ?: continue
            val titlesObj = obj.obj("title")
            val syns = obj.arr("synonyms")?.mapNotNull {
                (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content?.takeIf { s -> s.isNotBlank() }
            }.orEmpty()
            val candidates = listOfNotNull(
                titlesObj?.str("english")?.takeIf { it.isNotBlank() },
                titlesObj?.str("romaji")?.takeIf { it.isNotBlank() },
                titlesObj?.str("native")?.takeIf { it.isNotBlank() },
            ) + syns
            val cYear = obj.intOrNull("seasonYear")?.takeIf { it > 1950 }
            val score = MetadataTitleMatcher.scoreCandidate(searchQuery, candidates, yearHint, cYear)
            if (score > bestScore) {
                bestScore = score
                bestObj = obj
            }
        }
        val chosen = bestObj ?: return null
        if (bestScore < minConfidence) return null
        return parseAniListMediaObject(
            media = chosen,
            videoUri = videoUri,
            season = season,
            episode = episode,
            originalFileName = originalFileName,
            languagePref = languagePref,
            confidence = bestScore.coerceIn(0.65f, 0.97f),
        )
    }

    private fun parseAniListMediaObject(
        media: JsonObject,
        videoUri: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        languagePref: MetadataLanguagePreference,
        confidence: Float,
    ): VideoMetadataDraft? {
        val titles = media.obj("title")
        val english = titles?.str("english")?.takeIf { it.isNotBlank() }
        val romaji = titles?.str("romaji")?.takeIf { it.isNotBlank() }
        val baseTitle = if (languagePref == MetadataLanguagePreference.ORIGINAL_FIRST) {
            romaji ?: english
        } else {
            english ?: romaji
        } ?: return null

        val synopsis = stripHtml(media.str("description"))
        val year = media.intOrNull("seasonYear")?.takeIf { it > 1950 }
        val rawGenres = media.arr("genres")?.mapNotNull {
            (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content?.takeIf { g -> g.isNotBlank() }
        }.orEmpty()
        val genres = localizeGenres(rawGenres, languagePref)
        val studio = (media.obj("studios")?.arr("nodes")?.firstOrNull() as? JsonObject)
            ?.str("name")
            ?.takeIf { it.isNotBlank() }
            .orEmpty()
        val poster = media.obj("coverImage")?.let { img ->
            img.str("extraLarge").takeIf { it.isNotBlank() }
                ?: img.str("large").takeIf { it.isNotBlank() }
        }
        val formattedTitle = if (episode != null) {
            val seasonPrefix = season?.let { "S%02d".format(it) } ?: ""
            "$baseTitle ${seasonPrefix}E%02d".format(episode).trim()
        } else {
            baseTitle
        }

        return VideoMetadataDraft(
            videoUri = videoUri,
            title = formattedTitle,
            category = MediaCategory.ANIME,
            synopsis = synopsis,
            studioOrAuthor = studio,
            seasonNumber = season ?: if (episode != null) 1 else null,
            episodeNumber = episode,
            releaseYear = year,
            genres = genres,
            posterRemoteUrl = poster,
            customFileName = originalFileName,
            source = MetadataSource.ANILIST,
            confidence = confidence,
        )
    }

    internal fun parseJikanResponse(
        body: String,
        searchQuery: String,
        yearHint: Int?,
        videoUri: String,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        languagePref: MetadataLanguagePreference,
        minConfidence: Float,
    ): Pair<VideoMetadataDraft, Int>? {
        val dataArr = parseObj(body)?.arr("data") ?: return null
        if (dataArr.isEmpty()) return null

        var bestObj: JsonObject? = null
        var bestScore = 0f

        for (elem in dataArr) {
            val obj = elem as? JsonObject ?: continue
            val titles = linkedListOfTitlesFromJikan(obj)
            val year = obj.intOrNull("year")?.takeIf { it > 1950 }
                ?: obj.obj("aired")?.str("from")?.take(4)?.toIntOrNull()
            val score = MetadataTitleMatcher.scoreCandidate(searchQuery, titles, yearHint, year)
            if (score > bestScore) {
                bestScore = score
                bestObj = obj
            }
        }

        val chosen = bestObj ?: return null
        if (bestScore < minConfidence) return null

        val spanishTitle = chosen.arr("titles")
            ?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { it.str("type").equals("Spanish", ignoreCase = true) }
            ?.str("title")
            ?.takeIf { it.isNotBlank() }
        val englishTitle = chosen.str("title_english").takeIf { it.isNotBlank() }
        val defaultTitle = chosen.str("title").takeIf { it.isNotBlank() }
        val baseTitle = when (languagePref) {
            MetadataLanguagePreference.SPANISH_FIRST -> spanishTitle ?: englishTitle ?: defaultTitle
            MetadataLanguagePreference.SMART_BILINGUAL -> spanishTitle ?: englishTitle ?: defaultTitle
            MetadataLanguagePreference.ORIGINAL_FIRST -> defaultTitle ?: englishTitle ?: spanishTitle
        } ?: return null

        val synopsis = stripHtml(chosen.str("synopsis"))
        val year = chosen.intOrNull("year")?.takeIf { it > 1950 }
            ?: chosen.obj("aired")?.str("from")?.take(4)?.toIntOrNull()
        val rawGenres = chosen.arr("genres")?.mapNotNull {
            (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() }
        }.orEmpty()
        val genres = localizeGenres(rawGenres, languagePref)
        val studio = (chosen.arr("studios")?.firstOrNull() as? JsonObject)?.str("name").orEmpty()
        val poster = chosen.obj("images")?.obj("jpg")?.let { jpg ->
            jpg.str("large_image_url").takeIf { it.isNotBlank() }
                ?: jpg.str("image_url").takeIf { it.isNotBlank() }
        }
        val malId = chosen.intOrNull("mal_id") ?: -1

        val formattedTitle = if (episode != null) {
            val seasonPrefix = season?.let { "S%02d".format(it) } ?: "S01"
            "$baseTitle ${seasonPrefix}E%02d".format(episode)
        } else {
            baseTitle
        }

        val draft = VideoMetadataDraft(
            videoUri = videoUri,
            title = formattedTitle,
            category = MediaCategory.ANIME,
            synopsis = synopsis,
            studioOrAuthor = studio,
            seasonNumber = season ?: if (episode != null) 1 else null,
            episodeNumber = episode,
            releaseYear = year,
            genres = genres,
            posterRemoteUrl = poster,
            customFileName = originalFileName,
            source = MetadataSource.JIKAN,
            confidence = bestScore.coerceIn(0.65f, 0.96f),
        )
        return draft to malId
    }

    internal fun parseWikipediaSummaryResponse(
        body: String,
        searchQuery: String,
        preferredCategory: MediaCategory,
        season: Int?,
        episode: Int?,
        yearHint: Int?,
        videoUri: String,
        originalFileName: String,
    ): VideoMetadataDraft? {
        val obj = parseObj(body) ?: return null
        if (obj.str("type") == "disambiguation") return null

        val rawTitle = obj.str("title").takeIf { it.isNotBlank() } ?: return null
        val description = obj.str("description").trim()
        val extract = stripHtml(obj.str("extract"))
        val combinedText = "$description $extract".lowercase()

        val mediaIndicators = listOf(
            "película", "pelicula", "film", "cine", "serie de televisión", "serie televisiva",
            "anime", "manga", "animación", "animacion", "miniserie", "temporada", "episodio", "director",
        )
        if (!mediaIndicators.any { combinedText.contains(it) }) return null

        val cleanWikiTitle = rawTitle
            .replace(Regex("""\s*\([^)]*(?:película|serie|anime|film|manga)[^)]*\)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val extractedYear = Regex("""\b(19\d{2}|20\d{2})\b""").find("$description $extract")?.groupValues?.getOrNull(1)?.toIntOrNull()
        val score = MetadataTitleMatcher.scoreCandidate(
            query = searchQuery,
            candidateTitles = listOf(cleanWikiTitle, rawTitle),
            queryYear = yearHint,
            candidateYear = extractedYear,
        )
        if (score < 0.55f) return null

        val resolvedCategory = when {
            combinedText.contains("anime") || combinedText.contains("manga") -> MediaCategory.ANIME
            combinedText.contains("serie") || combinedText.contains("miniserie") || episode != null -> MediaCategory.SERIES
            combinedText.contains("película") || combinedText.contains("film") -> MediaCategory.MOVIES
            else -> preferredCategory
        }

        val poster = obj.obj("originalimage")?.str("source")?.takeIf { it.isNotBlank() }
            ?: obj.obj("thumbnail")?.str("source")?.takeIf { it.isNotBlank() }

        val formattedTitle = if (resolvedCategory != MediaCategory.MOVIES && episode != null) {
            val sPrefix = season?.let { "S%02d".format(it) } ?: "S01"
            "$cleanWikiTitle ${sPrefix}E%02d".format(episode)
        } else {
            cleanWikiTitle
        }

        val genreHint = when {
            combinedText.contains("ciencia ficción") -> "Ciencia ficción"
            combinedText.contains("fantasía") -> "Fantasía"
            combinedText.contains("terror") -> "Terror"
            combinedText.contains("comedia") -> "Comedia"
            combinedText.contains("acción") -> "Acción"
            combinedText.contains("animación") || resolvedCategory == MediaCategory.ANIME -> "Animación"
            else -> if (description.isNotBlank()) description.replaceFirstChar { it.uppercase() } else ""
        }

        return VideoMetadataDraft(
            videoUri = videoUri,
            title = formattedTitle,
            category = resolvedCategory,
            synopsis = extract,
            studioOrAuthor = "",
            seasonNumber = season ?: if (resolvedCategory != MediaCategory.MOVIES && episode != null) 1 else null,
            episodeNumber = episode,
            releaseYear = extractedYear ?: yearHint,
            genres = genreHint,
            posterRemoteUrl = poster,
            customFileName = originalFileName,
            source = MetadataSource.WIKIPEDIA_ES,
            confidence = (score * 0.95f).coerceIn(0.55f, 0.94f),
        )
    }

    internal fun parseItunesMovieResponse(
        body: String,
        videoUri: String,
        yearHint: Int?,
        originalFileName: String,
        searchQuery: String? = null,
        minConfidence: Float = 0.55f,
    ): VideoMetadataDraft? {
        val results = parseObj(body)?.arr("results") ?: return null
        if (results.isEmpty()) return null

        val items = results.mapNotNull { it as? JsonObject }
        if (items.isEmpty()) return null

        var bestObj = items.first()
        var bestScore = 0.85f

        if (!searchQuery.isNullOrBlank()) {
            bestScore = 0f
            for (item in items) {
                val track = item.str("trackName").takeIf { it.isNotBlank() } ?: continue
                val cYear = item.str("releaseDate").take(4).toIntOrNull()
                val score = MetadataTitleMatcher.scoreCandidate(
                    query = searchQuery,
                    candidateTitles = listOf(track),
                    queryYear = yearHint,
                    candidateYear = cYear,
                )
                if (score > bestScore) {
                    bestScore = score
                    bestObj = item
                }
            }
            if (bestScore < minConfidence) return null
        } else if (yearHint != null) {
            bestObj = items.firstOrNull { it.str("releaseDate").startsWith(yearHint.toString()) } ?: items.first()
        }

        val title = bestObj.str("trackName").takeIf { it.isNotBlank() } ?: return null
        val synopsis = bestObj.str("longDescription").takeIf { it.isNotBlank() }
            ?: bestObj.str("shortDescription")
        val director = bestObj.str("artistName")
        val year = bestObj.str("releaseDate").take(4).toIntOrNull()
        val genre = bestObj.str("primaryGenreName")
        val poster = bestObj.str("artworkUrl100")
            .takeIf { it.isNotBlank() }
            ?.replace("100x100bb", "600x600bb")

        return VideoMetadataDraft(
            videoUri = videoUri,
            title = title,
            category = MediaCategory.MOVIES,
            synopsis = synopsis,
            studioOrAuthor = director,
            seasonNumber = null,
            episodeNumber = null,
            releaseYear = year,
            genres = genre,
            posterRemoteUrl = poster,
            customFileName = originalFileName,
            source = MetadataSource.OPEN_MOVIE,
            confidence = bestScore.coerceIn(0.60f, 0.96f),
        )
    }

    private fun selectBestTvMazeShow(
        searchArrayBody: String,
        searchQuery: String,
        yearHint: Int?,
        minConfidence: Float,
    ): JsonObject? {
        val arr = parseArr(searchArrayBody) ?: return null
        if (arr.isEmpty()) return null
        var bestShow: JsonObject? = null
        var bestScore = 0f

        for (elem in arr) {
            val show = (elem as? JsonObject)?.obj("show") ?: continue
            val name = show.str("name").takeIf { it.isNotBlank() } ?: continue
            val year = show.str("premiered").take(4).toIntOrNull()
            val score = MetadataTitleMatcher.scoreCandidate(searchQuery, listOf(name), yearHint, year)
            if (score > bestScore) {
                bestScore = score
                bestShow = show
            }
        }
        return if (bestScore >= minConfidence) bestShow else null
    }

    private fun linkedListOfTitlesFromJikan(obj: JsonObject): List<String> {
        val list = mutableListOf<String>()
        obj.str("title").takeIf { it.isNotBlank() }?.let(list::add)
        obj.str("title_english").takeIf { it.isNotBlank() }?.let(list::add)
        obj.arr("titles")?.forEach { elem ->
            (elem as? JsonObject)?.str("title")?.takeIf { it.isNotBlank() }?.let(list::add)
        }
        return list.distinct()
    }

    private fun executeGetWithRetry(
        provider: MetadataProviderKey,
        url: String,
        profile: MetadataNetworkProfile,
    ): String? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "LumaCine/1.0 (Android Media Cataloger)")
            .get()
            .build()
        return executeWithRetry(provider, req, profile)
    }

    private fun executePostJsonWithRetry(
        provider: MetadataProviderKey,
        url: String,
        payload: JsonObject,
        profile: MetadataNetworkProfile,
    ): String? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "LumaCine/1.0 (Android Media Cataloger)")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return executeWithRetry(provider, req, profile)
    }

    private fun executeWithRetry(
        provider: MetadataProviderKey,
        request: Request,
        profile: MetadataNetworkProfile,
    ): String? {
        if (!circuitBreaker.isAvailable(provider)) return null
        val client = httpClient.newBuilder()
            .connectTimeout(profile.connectTimeoutSec.toLong(), TimeUnit.SECONDS)
            .readTimeout(profile.readTimeoutSec.toLong(), TimeUnit.SECONDS)
            .build()

        var attempt = 0
        while (attempt <= profile.maxRetries) {
            try {
                client.newCall(request).execute().use { resp ->
                    val code = resp.code
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        circuitBreaker.recordSuccess(provider)
                        return body
                    }
                    val retryAfter = resp.header("Retry-After")?.toLongOrNull()
                    if (code == 429 || code == 401 || code == 403 || code == 400) {
                        circuitBreaker.recordFailure(provider, code, retryAfter, profile)
                        return null
                    }
                    if (code in 500..599) {
                        if (attempt == profile.maxRetries) {
                            circuitBreaker.recordFailure(provider, code, retryAfter, profile)
                            return null
                        }
                    } else {
                        return null
                    }
                }
            } catch (_: IOException) {
                if (attempt == profile.maxRetries) {
                    circuitBreaker.recordFailure(provider, null, null, profile, "Tiempo de espera agotado")
                    return null
                }
            } catch (_: Throwable) {
                return null
            }

            attempt++
            if (attempt <= profile.maxRetries) {
                val backoffMs = (350L * (1 shl attempt)).coerceAtMost(2800L)
                runCatching { Thread.sleep(backoffMs) }
            }
        }
        return null
    }

    private fun localizeGenres(
        rawGenres: List<String>,
        languagePref: MetadataLanguagePreference,
    ): String {
        if (rawGenres.isEmpty()) return ""
        if (languagePref == MetadataLanguagePreference.ORIGINAL_FIRST) {
            return rawGenres.joinToString(", ")
        }
        return rawGenres.map { genre -> genreEsMap[genre.lowercase()] ?: genre }.distinct().joinToString(", ")
    }

    private fun MetadataNetworkProfile.copyOrFastest(): MetadataNetworkProfile =
        if (this == MetadataNetworkProfile.RESILIENT) MetadataNetworkProfile.BALANCED else MetadataNetworkProfile.FAST

    private fun parseObj(raw: String): JsonObject? =
        runCatching { jsonParser.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun parseArr(raw: String): JsonArray? =
        runCatching { jsonParser.parseToJsonElement(raw) as? JsonArray }.getOrNull()

    private fun JsonObject.str(key: String): String {
        val prim = this[key] as? JsonPrimitive ?: return ""
        return if (prim is JsonNull) "" else prim.content
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.intOrNull(key: String): Int? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim is JsonNull) null else prim.intOrNull
    }

    internal fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }

    private val genreEsMap = mapOf(
        "action" to "Acción",
        "adventure" to "Aventura",
        "comedy" to "Comedia",
        "drama" to "Drama",
        "fantasy" to "Fantasía",
        "horror" to "Terror",
        "mystery" to "Misterio",
        "psychological" to "Psicológico",
        "romance" to "Romance",
        "sci-fi" to "Ciencia ficción",
        "science-fiction" to "Ciencia ficción",
        "slice of life" to "Recuentos de la vida",
        "sports" to "Deportes",
        "supernatural" to "Sobrenatural",
        "thriller" to "Suspense",
        "crime" to "Crimen",
        "animation" to "Animación",
        "music" to "Música",
        "mecha" to "Mecha",
        "anime" to "Anime",
    )
}
