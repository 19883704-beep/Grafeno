package com.example.core.util

import com.example.core.model.CatalogTitle
import com.example.core.model.ContinueWatchingEntry
import com.example.core.model.MediaCategory
import com.example.core.model.SeriesGroup
import com.example.core.model.VideoItem

object CatalogGrouper {

    private val dashSeparators = listOf(" - ", " – ", " — ", ": ")
    private val genericEpisodeOnlyTitleRegex = Regex(
        """(?i)^(?:cap(?:[íi]tulo)?\.?|ep(?:isodio)?\.?|episode|ova|especial|special)?\s*\d{1,4}$""",
    )

    fun buildCatalogTitles(videos: List<VideoItem>): List<CatalogTitle> {
        if (videos.isEmpty()) return emptyList()

        val canonicalBaseByUri = resolveCanonicalBases(videos)
        val baseCounts = canonicalBaseByUri.values
            .map { it.lowercase() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()

        return videos
            .groupBy { item ->
                val base = canonicalBaseByUri[item.uri].orEmpty()
                val normalized = base.lowercase()
                val isEpisodic = isVideoEpisodic(item) ||
                    (normalized.isNotBlank() && (baseCounts[normalized] ?: 0) > 1)

                if (isEpisodic && normalized.isNotBlank()) {
                    "series_$normalized"
                } else {
                    "movie_${item.uri}"
                }
            }
            .map { (groupKey, rawItems) ->
                val ordered = rawItems.sortedWith(
                    compareBy<VideoItem>(
                        { it.seasonNumber ?: Int.MAX_VALUE },
                        { it.episodeNumber ?: Int.MAX_VALUE },
                        { it.title.lowercase() },
                        { it.fileName.lowercase() },
                    ),
                )
                val first = ordered.first()
                val dominantCategory = resolveGroupCategory(ordered)
                val baseTitle = canonicalBaseByUri[first.uri].orEmpty()
                val displayTitle = if (ordered.size == 1 && dominantCategory == MediaCategory.MOVIES) {
                    first.title
                } else {
                    baseTitle.ifBlank { first.folderName }
                }

                val coverItem = ordered.firstOrNull { !it.posterRemoteUrl.isNullOrBlank() }
                    ?: ordered.firstOrNull { !it.thumbnailPath.isNullOrBlank() }
                    ?: first

                val prioritized = ordered.sortedByDescending { it.identificationConfidence }
                val synopsis = prioritized.firstNotNullOfOrNull { it.synopsis?.takeIf(String::isNotBlank) }
                val studioOrAuthor = prioritized.firstNotNullOfOrNull { it.studioOrAuthor?.takeIf(String::isNotBlank) }
                val genres = prioritized.firstNotNullOfOrNull { it.genres?.takeIf(String::isNotBlank) }
                val releaseYear = prioritized.firstNotNullOfOrNull { it.releaseYear }

                val totalDuration = ordered.sumOf { it.durationMs.coerceAtLeast(0L) }
                val overallProgress = ordered.map { it.progressFraction }.average().toFloat().coerceIn(0f, 1f)
                val lastActivityMs = ordered.maxOf { maxOf(it.lastPlayedAt, it.dateAddedMs) }

                CatalogTitle(
                    groupKey = groupKey,
                    displayTitle = displayTitle,
                    category = dominantCategory,
                    episodes = ordered,
                    synopsis = synopsis,
                    studioOrAuthor = studioOrAuthor,
                    genres = genres,
                    releaseYear = releaseYear,
                    coverThumbnailPath = coverItem.thumbnailPath,
                    coverPosterRemoteUrl = coverItem.posterRemoteUrl,
                    accentColorArgb = coverItem.accentColorArgb,
                    totalDurationMs = totalDuration,
                    overallProgress = overallProgress,
                    lastActivityMs = lastActivityMs,
                )
            }
            .sortedByDescending { it.lastActivityMs }
    }

    fun buildSeriesGroups(candidates: List<VideoItem>): List<SeriesGroup> {
        if (candidates.isEmpty()) return emptyList()
        return buildCatalogTitles(candidates)
            .filter { it.category == MediaCategory.SERIES || it.category == MediaCategory.ANIME }
            .map { title ->
                SeriesGroup(
                    groupKey = title.groupKey,
                    displayTitle = title.displayTitle,
                    episodes = title.episodes,
                    coverThumbnailPath = title.coverThumbnailPath,
                    coverPosterRemoteUrl = title.coverPosterRemoteUrl,
                    accentColorArgb = title.accentColorArgb,
                    totalDurationMs = title.totalDurationMs,
                    overallProgress = title.overallProgress,
                )
            }
            .sortedBy { it.displayTitle.lowercase() }
    }

    fun buildContinueWatching(catalogTitles: List<CatalogTitle>): List<ContinueWatchingEntry> {
        return catalogTitles
            .mapNotNull { title ->
                val activeEpisode = title.episodes
                    .filter { it.lastPlayedAt > 0L && it.lastPositionMs > 3_000L && it.progressFraction < 0.96f }
                    .maxByOrNull { it.lastPlayedAt }
                    ?: return@mapNotNull null
                ContinueWatchingEntry(
                    catalogTitle = title,
                    activeVideo = activeEpisode,
                )
            }
            .sortedByDescending { it.activeVideo.lastPlayedAt }
    }

    fun selectFeaturedTitle(
        catalogTitles: List<CatalogTitle>,
        categoryFilter: MediaCategory,
    ): CatalogTitle? {
        val pool = if (categoryFilter == MediaCategory.ALL) {
            catalogTitles
        } else {
            catalogTitles.filter { it.category == categoryFilter }
        }
        if (pool.isEmpty()) return null

        val inProgress = pool
            .filter { title ->
                title.episodes.any { it.lastPlayedAt > 0L && it.lastPositionMs > 3_000L && it.progressFraction < 0.96f }
            }
            .maxByOrNull { title -> title.episodes.maxOf { it.lastPlayedAt } }
        if (inProgress != null) return inProgress

        return pool.maxByOrNull { title ->
            val hasPoster = if (!title.coverPosterRemoteUrl.isNullOrBlank()) 4_000_000_000_000L else 0L
            val hasThumb = if (!title.coverThumbnailPath.isNullOrBlank()) 1_500_000_000_000L else 0L
            val hasSynopsis = if (!title.synopsis.isNullOrBlank()) 2_000_000_000_000L else 0L
            val hasStudio = if (!title.studioOrAuthor.isNullOrBlank()) 1_000_000_000_000L else 0L
            hasPoster + hasThumb + hasSynopsis + hasStudio + title.lastActivityMs
        }
    }

    private fun resolveCanonicalBases(videos: List<VideoItem>): Map<String, String> {
        val rawBaseByUri = videos.associate { item ->
            item.uri to FormatUtils.extractSeriesBaseTitle(item.title, item.folderName)
        }
        val episodicRawBases = videos
            .filter { isVideoEpisodic(it) }
            .mapNotNull { rawBaseByUri[it.uri]?.trim()?.takeIf(String::isNotBlank) }
            .map { it.lowercase() }
            .toSet()

        val prefixCounts = videos
            .filter { isVideoEpisodic(it) }
            .mapNotNull { item ->
                extractPrefixBeforeSeparator(rawBaseByUri[item.uri].orEmpty())?.lowercase()
            }
            .groupingBy { it }
            .eachCount()

        val folderHasMatchingShow = videos
            .filter { isVideoEpisodic(it) && !FormatUtils.isGenericOrSeasonFolder(it.folderName) }
            .groupBy { "${it.folderUri}::${it.folderName.trim().lowercase()}" }
            .mapValues { (_, items) ->
                val folderClean = FormatUtils.cleanTitle(items.first().folderName).trim()
                val folderLower = folderClean.lowercase()
                items.any { item ->
                    val raw = rawBaseByUri[item.uri].orEmpty().lowercase()
                    raw == folderLower || raw.startsWith("$folderLower ") || raw.startsWith("$folderLower -")
                }
            }

        return videos.associate { item ->
            val rawBase = rawBaseByUri[item.uri].orEmpty()
            if (!isVideoEpisodic(item)) {
                return@associate item.uri to rawBase
            }

            val folderIsDedicated = !FormatUtils.isGenericOrSeasonFolder(item.folderName)
            val folderClean = if (folderIsDedicated) FormatUtils.cleanTitle(item.folderName).trim() else ""
            val folderKey = "${item.folderUri}::${item.folderName.trim().lowercase()}"
            val dashPrefix = extractPrefixBeforeSeparator(rawBase)

            val consolidated = when {
                folderIsDedicated &&
                    dashPrefix != null &&
                    dashPrefix.equals(folderClean, ignoreCase = true) -> folderClean

                dashPrefix != null &&
                    (dashPrefix.lowercase() in episodicRawBases || (prefixCounts[dashPrefix.lowercase()] ?: 0) >= 2) ->
                    dashPrefix

                folderIsDedicated &&
                    (folderHasMatchingShow[folderKey] == true || genericEpisodeOnlyTitleRegex.matches(item.title.trim())) ->
                    folderClean

                else -> rawBase
            }

            item.uri to consolidated
        }
    }

    private fun extractPrefixBeforeSeparator(base: String): String? {
        for (sep in dashSeparators) {
            val idx = base.indexOf(sep)
            if (idx >= 2) {
                val prefix = base.substring(0, idx).trim()
                if (prefix.length >= 2 && !prefix.all { it.isDigit() }) {
                    return prefix
                }
            }
        }
        return null
    }

    private fun isVideoEpisodic(item: VideoItem): Boolean {
        return item.inferredCategory == MediaCategory.SERIES ||
            item.inferredCategory == MediaCategory.ANIME ||
            item.seasonNumber != null ||
            item.episodeNumber != null
    }

    private fun resolveGroupCategory(items: List<VideoItem>): MediaCategory {
        val categories = items.map { it.inferredCategory }
        val animeCount = categories.count { it == MediaCategory.ANIME }
        val seriesCount = categories.count { it == MediaCategory.SERIES }
        return when {
            animeCount > 0 && animeCount >= seriesCount -> MediaCategory.ANIME
            seriesCount > 0 || items.size > 1 -> MediaCategory.SERIES
            else -> MediaCategory.MOVIES
        }
    }
}
