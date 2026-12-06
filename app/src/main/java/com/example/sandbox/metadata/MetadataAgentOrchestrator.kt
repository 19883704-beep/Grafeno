package com.example.sandbox.metadata

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Base64
import com.example.core.model.AiMetadataMode
import com.example.core.model.MediaCategory
import com.example.core.model.MetadataLanguagePreference
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.MetadataSource
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoItem
import com.example.core.model.VideoMetadataDraft
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class FilenameHints(
    val cleanQuery: String,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val releaseYear: Int?,
    val isIncoherent: Boolean,
)

/**
 * Cascading 4-level hardened metadata identifier with Spanish-first open catalogs,
 * fuzzy matching, query cache, connectivity pre-check, circuit breaking, and Gemini fallback:
 * Level 0: Local filename normalization & heuristics
 * Level 1: Zero-key Spanish & international catalogs (Wikipedia ES, iTunes ES, TVMaze, AniList, Jikan MAL)
 * Level 2: User-keyed Gemini REST (Text + sanitized Subtitle excerpt)
 * Level 3: User-keyed Gemini REST Vision (2 memory-safe <=512px keyframes for incoherent names)
 */
class MetadataAgentOrchestrator(
    private val context: Context,
    private val openCatalog: OpenCatalogClient,
    private val geminiClient: GeminiRestClient,
    private val supervisor: SandboxSupervisor,
) {

    fun getProviderHealthSnapshots(): List<ProviderHealthSnapshot> {
        val openMap = openCatalog.circuitBreaker.snapshots().associateBy { it.provider }
        val gemMap = geminiClient.circuitBreaker.snapshots().associateBy { it.provider }
        return MetadataProviderKey.entries.map { key ->
            if (key == MetadataProviderKey.GEMINI) {
                gemMap[key] ?: ProviderHealthSnapshot(key, true, 0L)
            } else {
                openMap[key] ?: ProviderHealthSnapshot(key, true, 0L)
            }
        }
    }

    fun getCachedQueryCount(): Int = openCatalog.queryCache.size()

    fun clearCatalogCache() {
        openCatalog.queryCache.clear()
        openCatalog.circuitBreaker.reset()
        geminiClient.circuitBreaker.reset()
    }

    fun extractFilenameHints(
        fileName: String,
        title: String,
        folderName: String,
    ): FilenameHints {
        val raw = fileName.substringBeforeLast('.').ifBlank { title }
        val seasonEpRegex = Regex("""(?i)\bs(\d{1,2})[\s._-]?e(\d{1,3})\b|\b(\d{1,2})x(\d{2,3})\b""")
        val epOnlyRegex = Regex("""(?i)(?:\bep?|\bcap|\bepisodio|\bcap[íi]tulo)[\s._-]*(\d{1,3})\b|\s-\s(\d{2,3})(?:\s|\[|$)""")
        val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

        val sMatch = seasonEpRegex.find(raw)
        val season = sMatch?.let { (it.groupValues[1].ifBlank { it.groupValues[3] }).toIntOrNull() }
        val episodeFromSE = sMatch?.let { (it.groupValues[2].ifBlank { it.groupValues[4] }).toIntOrNull() }
        val epOnlyMatch = epOnlyRegex.find(raw)
        val episode = episodeFromSE ?: epOnlyMatch?.let { (it.groupValues[1].ifBlank { it.groupValues[2] }).toIntOrNull() }
        val year = yearRegex.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val cleanedA = MetadataTitleMatcher.cleanSearchTitle(raw)
        val strippedBase = if (cleanedA.isNotBlank()) cleanedA else FormatUtils.extractSeriesBaseTitle(FormatUtils.cleanTitle(raw))
        val stripped = strippedBase
            .replace(yearRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val lowerBase = raw.lowercase()
        val incoherentPrefix = lowerBase.startsWith("vid_") ||
            lowerBase.startsWith("mov_") ||
            lowerBase.startsWith("img_") ||
            lowerBase.startsWith("pxl_") ||
            lowerBase.startsWith("whatsapp") ||
            lowerBase.startsWith("screen") ||
            lowerBase.startsWith("video") ||
            lowerBase.startsWith("descarga") ||
            lowerBase.startsWith("download")
        val lettersOnly = stripped.filter { it.isLetter() }
        val looksHexOrDigits = stripped.replace(" ", "").length >= 6 &&
            stripped.count { it.isDigit() } > lettersOnly.length
        val isIncoherent = incoherentPrefix || looksHexOrDigits || lettersOnly.length < 3

        val query = if (isIncoherent && folderName.isNotBlank() && !FormatUtils.isGenericOrSeasonFolder(folderName)) {
            MetadataTitleMatcher.cleanSearchTitle(folderName).ifBlank { FormatUtils.cleanTitle(folderName) }
        } else {
            stripped
        }

        return FilenameHints(
            cleanQuery = query,
            seasonNumber = season,
            episodeNumber = episode,
            releaseYear = year,
            isIncoherent = isIncoherent && query == stripped,
        )
    }

    suspend fun identifyVideo(
        video: VideoItem,
        settings: UserPlayerSettings,
        allowAi: Boolean,
        audioLanguages: List<String> = emptyList(),
        onStage: (String) -> Unit = {},
    ): SandboxResult<VideoMetadataDraft> {
        val hints = extractFilenameHints(video.fileName, video.title, video.folderName)
        val preliminaryCategory = video.inferredCategory

        if (settings.aiMetadataMode == AiMetadataMode.OFFLINE_ONLY) {
            return SandboxResult.Success(
                VideoMetadataDraft(
                    videoUri = video.uri,
                    title = hints.cleanQuery.ifBlank { video.title },
                    category = preliminaryCategory,
                    synopsis = video.synopsis.orEmpty(),
                    studioOrAuthor = video.studioOrAuthor.orEmpty(),
                    seasonNumber = video.seasonNumber ?: hints.seasonNumber,
                    episodeNumber = video.episodeNumber ?: hints.episodeNumber,
                    releaseYear = video.releaseYear ?: hints.releaseYear,
                    genres = video.genres.orEmpty(),
                    posterRemoteUrl = video.posterRemoteUrl,
                    customFileName = video.fileName,
                    source = MetadataSource.LOCAL,
                    confidence = if (hints.isIncoherent) 0.25f else 0.65f,
                ),
            )
        }

        if (!isNetworkAvailable()) {
            return SandboxResult.IsolatedFailure(
                SandboxId.METADATA_AGENT,
                "Sin conexión a internet. Cambia a Solo offline o conéctate para consultar catálogos.",
            )
        }

        val minConfidence = settings.metadataMinConfidence.coerceIn(0.45f, 0.90f)

        // Level 1: Zero-key public catalogs in Spanish & international databases
        if (!hints.isIncoherent && hints.cleanQuery.isNotBlank()) {
            onStage("Buscando en catálogos gratuitos en español…")
            val catalogHit = withContext(Dispatchers.IO) {
                queryOpenCatalogs(
                    video = video,
                    query = hints.cleanQuery,
                    preferredCategory = preliminaryCategory,
                    hints = hints,
                    settings = settings,
                    minConfidence = minConfidence,
                )
            }
            if (catalogHit != null) {
                supervisor.markHealthy(SandboxId.METADATA_AGENT)
                return SandboxResult.Success(catalogHit)
            }
        }

        // Level 2 & 3: Gemini REST Agent (User API Key from Settings)
        val canUseGemini = allowAi && settings.geminiApiKey.isNotBlank()
        if (!canUseGemini) {
            val reason = if (settings.geminiApiKey.isBlank()) {
                "Sin coincidencia suficiente (≥${(minConfidence * 100).toInt()}%) en catálogos gratis. Configura tu Gemini API Key para nombres difíciles o fotogramas."
            } else {
                "Sin coincidencia (≥${(minConfidence * 100).toInt()}%) en catálogos gratis y Gemini está en modo manual."
            }
            return SandboxResult.IsolatedFailure(SandboxId.METADATA_AGENT, reason)
        }

        onStage(
            if (hints.isIncoherent && settings.enableVisualFrameFallback) {
                "Nombre incoherente: extrayendo fotogramas seguros para Gemini…"
            } else {
                "Consultando Agente Gemini…"
            },
        )

        val subtitleSample = withContext(Dispatchers.IO) {
            readSubtitleSample(video.sidecarSubtitleUri)
        }
        val framesBase64 = if (hints.isIncoherent && settings.enableVisualFrameFallback) {
            withContext(Dispatchers.IO) {
                extractCompressedFramesBase64(video.uri, video.durationMs)
            }
        } else {
            emptyList()
        }

        val geminiRes = geminiClient.identifyMedia(
            apiKey = settings.geminiApiKey,
            primaryModelId = settings.geminiModelId,
            fileName = video.fileName,
            folderName = video.folderName,
            durationMs = video.durationMs,
            audioLanguages = audioLanguages,
            subtitleExcerpt = subtitleSample,
            frameJpegsBase64 = framesBase64,
            languagePref = settings.metadataLanguagePreference,
            networkProfile = settings.metadataNetworkProfile,
        )

        return when (geminiRes) {
            is SandboxResult.IsolatedFailure -> geminiRes
            is SandboxResult.Success -> {
                val ai = geminiRes.data
                onStage("Cruzando carátula oficial HD…")
                val officialOverlay = withContext(Dispatchers.IO) {
                    queryOpenCatalogs(
                        video = video,
                        query = ai.searchQueryForCatalog,
                        preferredCategory = ai.category,
                        hints = FilenameHints(
                            cleanQuery = ai.searchQueryForCatalog,
                            seasonNumber = ai.seasonNumber ?: hints.seasonNumber,
                            episodeNumber = ai.episodeNumber ?: hints.episodeNumber,
                            releaseYear = ai.releaseYear ?: hints.releaseYear,
                            isIncoherent = false,
                        ),
                        settings = settings,
                        minConfidence = 0.55f,
                    )
                }

                val effectiveConfidence = maxOf(ai.confidence, officialOverlay?.confidence ?: 0f)
                if (effectiveConfidence < minConfidence && officialOverlay == null) {
                    return SandboxResult.IsolatedFailure(
                        SandboxId.METADATA_AGENT,
                        "Coincidencia descartada por umbral (${(effectiveConfidence * 100).toInt()}% < ${(minConfidence * 100).toInt()}%).",
                    )
                }

                val usedVision = framesBase64.isNotEmpty()
                val preferredTitle = when {
                    settings.metadataLanguagePreference == MetadataLanguagePreference.SPANISH_FIRST ->
                        ai.title.ifBlank { officialOverlay?.title.orEmpty() }
                    officialOverlay != null && ai.confidence >= 0.5f -> officialOverlay.title
                    else -> ai.title
                }
                val preferredSynopsis = when {
                    settings.metadataLanguagePreference != MetadataLanguagePreference.ORIGINAL_FIRST ->
                        ai.synopsis.ifBlank { officialOverlay?.synopsis.orEmpty() }
                    else -> officialOverlay?.synopsis?.ifBlank { ai.synopsis } ?: ai.synopsis
                }

                SandboxResult.Success(
                    VideoMetadataDraft(
                        videoUri = video.uri,
                        title = preferredTitle,
                        category = ai.category,
                        synopsis = preferredSynopsis,
                        studioOrAuthor = ai.studioOrAuthor.ifBlank { officialOverlay?.studioOrAuthor.orEmpty() },
                        seasonNumber = ai.seasonNumber ?: officialOverlay?.seasonNumber ?: hints.seasonNumber,
                        episodeNumber = ai.episodeNumber ?: officialOverlay?.episodeNumber ?: hints.episodeNumber,
                        releaseYear = ai.releaseYear ?: officialOverlay?.releaseYear ?: hints.releaseYear,
                        genres = ai.genres.ifBlank { officialOverlay?.genres.orEmpty() },
                        posterRemoteUrl = officialOverlay?.posterRemoteUrl ?: video.posterRemoteUrl,
                        customFileName = buildSuggestedFileName(
                            title = preferredTitle,
                            category = ai.category,
                            season = ai.seasonNumber ?: hints.seasonNumber,
                            episode = ai.episodeNumber ?: hints.episodeNumber,
                            originalFileName = video.fileName,
                            confidence = effectiveConfidence,
                        ),
                        source = if (usedVision) MetadataSource.GEMINI_VISION else MetadataSource.GEMINI_TEXT,
                        confidence = effectiveConfidence,
                    ),
                )
            }
        }
    }

    private fun queryOpenCatalogs(
        video: VideoItem,
        query: String,
        preferredCategory: MediaCategory,
        hints: FilenameHints,
        settings: UserPlayerSettings,
        minConfidence: Float,
    ): VideoMetadataDraft? {
        val lang = settings.metadataLanguagePreference
        val netProfile = settings.metadataNetworkProfile
        val enrichWikiEs = settings.enableWikipediaEsSource

        return when (preferredCategory) {
            MediaCategory.ANIME -> {
                val ani = if (settings.enableAniListSource) {
                    openCatalog.searchAniListAnime(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
                val jikan = ani ?: if (settings.enableJikanSource) {
                    openCatalog.searchJikanAnime(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
                val wikiEs = jikan ?: if (settings.enableWikipediaEsSource && lang != MetadataLanguagePreference.ORIGINAL_FIRST) {
                    openCatalog.searchWikipediaSpanish(
                        videoUri = video.uri,
                        query = query,
                        preferredCategory = MediaCategory.ANIME,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        yearHint = hints.releaseYear,
                        originalFileName = video.fileName,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                    )
                } else null
                wikiEs ?: if (settings.enableTvMazeSource) {
                    openCatalog.searchTvMazeSeries(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
            }

            MediaCategory.SERIES -> {
                val tv = if (settings.enableTvMazeSource) {
                    openCatalog.searchTvMazeSeries(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
                val wikiEs = tv ?: if (settings.enableWikipediaEsSource) {
                    openCatalog.searchWikipediaSpanish(
                        videoUri = video.uri,
                        query = query,
                        preferredCategory = MediaCategory.SERIES,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        yearHint = hints.releaseYear,
                        originalFileName = video.fileName,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                    )
                } else null
                wikiEs ?: if (settings.enableJikanSource && hints.episodeNumber != null) {
                    openCatalog.searchJikanAnime(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
            }

            else -> {
                val movie = if (settings.enableOpenMovieSource) {
                    openCatalog.searchOpenMovieCatalog(
                        videoUri = video.uri,
                        query = query,
                        yearHint = hints.releaseYear,
                        originalFileName = video.fileName,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                    )
                } else null
                val wikiEs = movie ?: if (settings.enableWikipediaEsSource) {
                    openCatalog.searchWikipediaSpanish(
                        videoUri = video.uri,
                        query = query,
                        preferredCategory = MediaCategory.MOVIES,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        yearHint = hints.releaseYear,
                        originalFileName = video.fileName,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                    )
                } else null
                wikiEs ?: if (settings.enableTvMazeSource && hints.episodeNumber != null) {
                    openCatalog.searchTvMazeSeries(
                        videoUri = video.uri,
                        query = query,
                        season = hints.seasonNumber,
                        episode = hints.episodeNumber,
                        originalFileName = video.fileName,
                        yearHint = hints.releaseYear,
                        languagePref = lang,
                        minConfidence = minConfidence,
                        networkProfile = netProfile,
                        enrichWithWikipediaEs = enrichWikiEs,
                    )
                } else null
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun buildSuggestedFileName(
        title: String,
        category: MediaCategory,
        season: Int?,
        episode: Int?,
        originalFileName: String,
        confidence: Float,
    ): String {
        if (confidence < 0.55f) return originalFileName
        val ext = originalFileName.substringAfterLast('.', "mp4").lowercase()
        val cleanBase = title.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("""\s+"""), " ").trim()
        if (cleanBase.isBlank()) return originalFileName
        return when {
            category != MediaCategory.MOVIES && episode != null -> {
                val s = season ?: 1
                "$cleanBase - S%02dE%02d.$ext".format(s, episode)
            }
            else -> "$cleanBase.$ext"
        }
    }

    private fun readSubtitleSample(subUriString: String?): String? {
        if (subUriString.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(subUriString)
            val lines = if (uri.scheme == "file") {
                uri.path?.let { File(it).takeIf { f -> f.exists() && f.length() < 4_000_000L }?.bufferedReader()?.use { r -> r.readLines() } }
            } else {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readLines() }
            } ?: return null

            lines.asSequence()
                .map { it.trim() }
                .filter { line ->
                    line.isNotBlank() &&
                        !line.all { c -> c.isDigit() } &&
                        !line.contains("-->") &&
                        !line.startsWith("[") &&
                        !line.startsWith("Dialogue:", ignoreCase = true) &&
                        !line.startsWith("WEBVTT")
                }
                .take(10)
                .joinToString(" | ")
                .take(420)
                .takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun extractCompressedFramesBase64(videoUriString: String, durationMs: Long): List<String> {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(videoUriString)
            if (uri.scheme == "file") {
                val path = uri.path ?: return emptyList()
                if (!File(path).exists()) return emptyList()
                retriever.setDataSource(path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val actualDurationUs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.times(1000L)
                ?: (durationMs.coerceAtLeast(10_000L) * 1000L)

            val samplePointsUs = listOf(
                (actualDurationUs * 0.12).toLong().coerceAtLeast(1_000_000L),
                (actualDurationUs * 0.36).toLong().coerceAtLeast(3_000_000L),
            )
            samplePointsUs.mapNotNull { timeUs ->
                var rawBitmap: Bitmap? = null
                var scaled: Bitmap? = null
                try {
                    rawBitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: return@mapNotNull null
                    scaled = scaleBitmapForVision(rawBitmap, maxWidth = 512)
                    if (scaled !== rawBitmap) {
                        rawBitmap.recycle()
                        rawBitmap = null
                    }
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                } catch (_: OutOfMemoryError) {
                    null
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { scaled?.recycle() }
                    runCatching { rawBitmap?.recycle() }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleBitmapForVision(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    }
}
