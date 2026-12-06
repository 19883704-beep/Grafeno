package com.example.data.repository

import android.net.Uri
import com.example.core.model.AiMetadataMode
import com.example.core.model.DailyWatchStat
import com.example.core.model.LinkedFolder
import com.example.core.model.LiveWatchSession
import com.example.core.model.MediaCategory
import com.example.core.model.MetadataSource
import com.example.core.model.SettingsPolicyResolver
import com.example.core.model.StatsPeriod
import com.example.core.model.SystemDiagnosticsReport
import com.example.core.model.TimeOfDaySlot
import com.example.core.model.TimeSlotStat
import com.example.core.model.TitleWatchStat
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoItem
import com.example.core.model.VideoMetadataDraft
import com.example.core.model.WatchStatistics
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.CatalogGrouper
import com.example.core.util.FormatUtils
import com.example.core.util.MediaClassifier
import com.example.data.local.HourlyWatchStatEntity
import com.example.data.local.LumaCineDao
import com.example.data.local.PlaybackStateEntity
import com.example.data.local.TitleWatchStatEntity
import com.example.data.local.VideoEntryEntity
import com.example.data.local.VideoWithProgressTuple
import com.example.data.local.WatchStatEntity
import com.example.sandbox.metadata.GeminiRestClient
import com.example.sandbox.metadata.MetadataAgentOrchestrator
import com.example.sandbox.storage.FolderScannerSandbox
import com.example.sandbox.storage.SafFileManagerSandbox
import com.example.sandbox.subtitles.ExternalSubtitleSpec
import com.example.sandbox.subtitles.SubtitleSandbox
import com.example.sandbox.thumbnail.ThumbnailSandbox
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max

data class SaveMetadataResult(
    val updatedUri: String,
    val message: String,
)

class MediaLibraryRepository(
    private val dao: LumaCineDao,
    private val folderScanner: FolderScannerSandbox,
    private val thumbnailSandbox: ThumbnailSandbox,
    private val subtitleSandbox: SubtitleSandbox,
    private val safFileManager: SafFileManagerSandbox,
    private val metadataOrchestrator: MetadataAgentOrchestrator,
    private val geminiClient: GeminiRestClient,
    private val supervisor: SandboxSupervisor,
) {
    private val _liveSession = MutableStateFlow<LiveWatchSession?>(null)
    val liveSession: StateFlow<LiveWatchSession?> = _liveSession.asStateFlow()

    val videos: Flow<List<VideoItem>> = dao.observeAllVideosWithProgress().combine(
        dao.observeLinkedFolders(),
    ) { rows, _ ->
        rows.map { it.toDomain() }
    }

    val linkedFolders: Flow<List<LinkedFolder>> = combine(
        dao.observeLinkedFolders(),
        dao.observeAllVideosWithProgress(),
    ) { folders, videos ->
        val grouped = videos.groupBy { it.folderUri }
        folders.map { entity ->
            val children = grouped[entity.treeUri].orEmpty()
            LinkedFolder(
                treeUri = entity.treeUri,
                displayName = entity.displayName,
                lastScannedAt = entity.lastScannedAt,
                videoCount = children.size,
                totalSizeBytes = children.sumOf { it.sizeBytes },
                isAccessible = entity.isAccessible,
            )
        }
    }

    private data class RawStatsBundle(
        val watchStats: List<WatchStatEntity>,
        val titleStats: List<TitleWatchStatEntity>,
        val hourlyStats: List<HourlyWatchStatEntity>,
    )

    fun observeWatchStatistics(
        periodFlow: Flow<StatsPeriod>,
        dailyGoalMinutesFlow: Flow<Int>,
    ): Flow<WatchStatistics> {
        val rawStatsBundle = combine(
            dao.observeWatchStats(),
            dao.observeTitleWatchStats(),
            dao.observeHourlyWatchStats(),
        ) { catStats, titleStats, hourlyStats ->
            RawStatsBundle(catStats, titleStats, hourlyStats)
        }

        val configBundle = combine(
            periodFlow,
            dailyGoalMinutesFlow,
            liveSession,
        ) { period, goalMinutes, live ->
            Triple(period, goalMinutes, live)
        }

        return combine(rawStatsBundle, videos, configBundle) { raw, videoItems, (period, goalMinutes, live) ->
            computeWatchStatistics(
                rawStats = raw.watchStats,
                titleStats = raw.titleStats,
                hourlyStats = raw.hourlyStats,
                videoItems = videoItems,
                period = period,
                dailyGoalMinutes = goalMinutes,
                liveSession = live,
            )
        }
    }

    fun updateLiveSession(session: LiveWatchSession?) {
        _liveSession.value = session
    }

    fun clearLiveSession() {
        _liveSession.value = null
    }

    suspend fun refineVideoCategoryIfNeeded(
        videoUri: String,
        audioLanguages: List<String>,
        subtitleFormats: List<String>,
    ): MediaCategory? {
        val existing = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getVideoByUri(videoUri)
        }.getOrNull() ?: return null

        val refined = MediaClassifier.refineFromPlaybackTracks(
            title = existing.title,
            fileName = existing.fileName,
            folderName = existing.folderName,
            durationMs = existing.durationMs,
            sidecarSubtitleMime = existing.sidecarSubtitleMime,
            sidecarSubtitleUri = existing.sidecarSubtitleUri,
            audioLanguages = audioLanguages,
            subtitleFormats = subtitleFormats,
        )

        if (existing.detectedCategory != refined.name) {
            supervisor.runIsolated(SandboxId.DATABASE) {
                dao.updateDetectedCategory(videoUri, refined.name)
            }
        }
        return refined
    }

    suspend fun recordWatchTime(
        videoUri: String,
        title: String,
        category: MediaCategory,
        deltaMs: Long,
        speed: Float = 1.0f,
    ) {
        if (deltaMs <= 0L) return
        val now = Calendar.getInstance()
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayIso = isoFormat.format(now.time)
        val hourOfDay = now.get(Calendar.HOUR_OF_DAY)
        val categoryKey = when (category) {
            MediaCategory.MOVIES -> MediaCategory.MOVIES.name
            MediaCategory.SERIES -> MediaCategory.SERIES.name
            MediaCategory.ANIME -> MediaCategory.ANIME.name
            MediaCategory.ALL -> MediaCategory.MOVIES.name
        }
        supervisor.runIsolated(SandboxId.DATABASE) {
            dao.addDetailedWatchTime(
                dateIso = todayIso,
                hourOfDay = hourOfDay,
                videoUri = videoUri,
                title = title,
                categoryKey = categoryKey,
                deltaMs = deltaMs,
                speed = speed,
            )
        }
    }

    suspend fun clearWatchStats() {
        supervisor.runIsolated(SandboxId.DATABASE) {
            dao.clearWatchStats()
        }
    }

    fun getThumbnailCacheStats(): Pair<Int, Long> = thumbnailSandbox.getCacheStats()

    suspend fun clearThumbnailCache(): SandboxResult<Long> {
        val result = thumbnailSandbox.clearCache()
        if (result is SandboxResult.Success) {
            supervisor.runIsolated(SandboxId.DATABASE) {
                dao.clearAllThumbnailPaths()
            }
        }
        return result
    }

    suspend fun pruneThumbnailCache(maxCacheMb: Int): Int =
        thumbnailSandbox.pruneCacheToLimit(maxCacheMb)

    suspend fun cleanOrphanedThumbnails(): Pair<Int, Long> {
        val referenced = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getAllVideosSnapshot().mapNotNull { it.thumbnailPath }.toSet()
        }.getOrNull().orEmpty()
        return thumbnailSandbox.cleanOrphanedThumbnails(referenced)
    }

    suspend fun runSystemDiagnosticsCheck(cleanOrphans: Boolean = false): SystemDiagnosticsReport {
        val folders = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getLinkedFoldersSnapshot()
        }.getOrNull().orEmpty()
        val diag = folderScanner.inspectStorageAndCodecs(folders)
        val orphanRemoved = if (cleanOrphans) cleanOrphanedThumbnails().first else 0
        val (cacheCount, cacheBytes) = thumbnailSandbox.getCacheStats()
        val summary = buildString {
            append("${diag.accessibleFolders}/${folders.size} carpetas legibles")
            if (diag.revokedFolders > 0) append(" (${diag.revokedFolders} sin permiso)")
            append(" • ${diag.hardwareVideoDecoderCount} códecs HW")
            if (diag.ffmpegReady) append(" • FFmpeg listo")
            if (orphanRemoved > 0) append(" • $orphanRemoved huérfanas limpiadas")
        }
        return SystemDiagnosticsReport(
            checkedAtMs = System.currentTimeMillis(),
            totalFolders = folders.size,
            accessibleFolders = diag.accessibleFolders,
            writableFolders = diag.writableFolders,
            revokedFolders = diag.revokedFolders,
            hardwareVideoDecoderCount = diag.hardwareVideoDecoderCount,
            ffmpegExtensionReady = diag.ffmpegReady,
            cacheFilesCount = cacheCount,
            cacheBytes = cacheBytes,
            orphanedCacheFilesRemoved = orphanRemoved,
            summaryMessage = summary,
        )
    }

    suspend fun getNextEpisodeFor(videoUri: String): VideoItem? {
        val allItems = runCatching { videos.first() }.getOrNull().orEmpty()
        if (allItems.isEmpty()) return null
        val catalog = CatalogGrouper.buildCatalogTitles(allItems)
        val group = catalog.firstOrNull { title -> title.episodes.any { it.uri == videoUri } } ?: return null
        val currentIdx = group.episodes.indexOfFirst { it.uri == videoUri }
        return if (currentIdx >= 0 && currentIdx + 1 < group.episodes.size) {
            group.episodes[currentIdx + 1]
        } else {
            null
        }
    }

    suspend fun regenerateAllThumbnails(settings: UserPlayerSettings = UserPlayerSettings()) {
        clearThumbnailCache()
        val snapshot = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getAllVideosSnapshot()
        }.getOrNull().orEmpty()
        if (snapshot.isNotEmpty()) {
            enrichVideosAsync(snapshot, SettingsPolicyResolver.resolve(settings).effective)
        }
    }

    suspend fun purgeBundledDemoIfPresent() {
        folderScanner.cleanupBundledDemoFiles()
        supervisor.runIsolated(SandboxId.DATABASE) {
            dao.deleteBundledDemoVideos()
        }
    }

    suspend fun ensureDevelopmentDemoVideo(
        settings: UserPlayerSettings = UserPlayerSettings(),
        forceRegenerate: Boolean = false,
    ): SandboxResult<VideoItem> {
        val effective = SettingsPolicyResolver.resolve(settings).effective
        return when (val res = folderScanner.ensureDevelopmentDemoVideo(forceRegenerate = forceRegenerate)) {
            is SandboxResult.Success -> {
                val existing = supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.getVideoByUri(res.data.uri)
                }.getOrNull()
                val merged = if (forceRegenerate) {
                    res.data
                } else {
                    mergePreservingMetadata(res.data, existing)
                }
                supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.upsertVideos(listOf(merged))
                }
                if (merged.thumbnailPath == null || forceRegenerate) {
                    enrichVideosAsync(listOf(merged), effective)
                }
                SandboxResult.Success(merged.toDomainStub())
            }

            is SandboxResult.IsolatedFailure -> res
        }
    }

    suspend fun syncAllSources(settings: UserPlayerSettings = UserPlayerSettings()) {
        val effective = SettingsPolicyResolver.resolve(settings).effective
        ensureDevelopmentDemoVideo(effective)

        val existingFolders = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getLinkedFoldersSnapshot()
        }.getOrNull().orEmpty()

        for (folder in existingFolders) {
            when (val res = folderScanner.rescanFolder(folder.treeUri)) {
                is SandboxResult.Success -> {
                    val existingVideos = supervisor.runIsolated(SandboxId.DATABASE) {
                        dao.getAllVideosSnapshot().filter { it.folderUri == folder.treeUri }
                    }.getOrNull().orEmpty().associateBy { it.uri }
                    val preserved = res.data.videos.map { fresh ->
                        mergePreservingMetadata(fresh, existingVideos[fresh.uri])
                    }
                    supervisor.runIsolated(SandboxId.DATABASE) {
                        dao.upsertLinkedFolder(res.data.folder)
                        dao.deleteNonPinnedVideosForFolder(folder.treeUri)
                        if (preserved.isNotEmpty()) {
                            dao.upsertVideos(preserved)
                        }
                    }
                    enrichVideosAsync(preserved.filter { it.thumbnailPath == null }, effective)
                }

                is SandboxResult.IsolatedFailure -> {
                    supervisor.runIsolated(SandboxId.DATABASE) {
                        dao.updateFolderAccess(
                            treeUri = folder.treeUri,
                            accessible = false,
                            scannedAt = System.currentTimeMillis(),
                        )
                    }
                }
            }
        }

        if (effective.scanMediaStoreVideos) {
            val minDurationMs = effective.minVideoDurationSeconds.toLong() * 1000L
            val mediaStoreVideos = folderScanner.scanAccessibleMediaStoreVideos()
                .getOrNull()
                .orEmpty()
                .filter { minDurationMs <= 0L || it.durationMs == 0L || it.durationMs >= minDurationMs }
            if (mediaStoreVideos.isNotEmpty()) {
                val merged = mediaStoreVideos.map { fresh ->
                    mergePreservingMetadata(fresh, dao.getVideoByUri(fresh.uri))
                }
                supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.upsertVideos(merged)
                }
                enrichVideosAsync(merged.filter { it.thumbnailPath == null }, effective)
            }
        }

        if (effective.autoIdentifyOnScan && effective.aiMetadataMode != AiMetadataMode.OFFLINE_ONLY) {
            batchIdentifyPending(effective)
        }
    }

    private fun mergePreservingMetadata(
        fresh: VideoEntryEntity,
        prev: VideoEntryEntity?,
    ): VideoEntryEntity {
        if (prev == null) return fresh
        val base = fresh.copy(
            thumbnailPath = prev.thumbnailPath ?: fresh.thumbnailPath,
            accentColorArgb = if (prev.thumbnailPath != null) prev.accentColorArgb else fresh.accentColorArgb,
            sidecarSubtitleUri = prev.sidecarSubtitleUri ?: fresh.sidecarSubtitleUri,
            sidecarSubtitleMime = prev.sidecarSubtitleMime ?: fresh.sidecarSubtitleMime,
            detectedCategory = prev.detectedCategory ?: fresh.detectedCategory,
        )
        val keepPrevRich = prev.isMetadataLocked ||
            (fresh.metadataSource != MetadataSource.NFO.name &&
                !prev.metadataSource.isNullOrBlank() &&
                prev.metadataSource != MetadataSource.LOCAL.name)
        return if (keepPrevRich) {
            base.copy(
                title = prev.title,
                detectedCategory = prev.detectedCategory ?: base.detectedCategory,
                synopsis = prev.synopsis,
                studioOrAuthor = prev.studioOrAuthor,
                seasonNumber = prev.seasonNumber,
                episodeNumber = prev.episodeNumber,
                releaseYear = prev.releaseYear,
                genres = prev.genres,
                posterRemoteUrl = prev.posterRemoteUrl,
                metadataSource = prev.metadataSource,
                identificationConfidence = prev.identificationConfidence,
                isMetadataLocked = prev.isMetadataLocked,
            )
        } else {
            base
        }
    }

    suspend fun hasSafWriteAccess(videoUri: String): Boolean {
        val entry = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getVideoByUri(videoUri)
        }.getOrNull() ?: return false
        return safFileManager.hasWriteAccessForVideo(entry)
    }

    suspend fun testGeminiConnection(
        apiKey: String,
        modelId: String,
    ): SandboxResult<String> = geminiClient.testConnection(apiKey, modelId)

    suspend fun identifyVideoMetadata(
        video: VideoItem,
        settings: UserPlayerSettings,
        allowAi: Boolean,
        onStage: (String) -> Unit = {},
    ): SandboxResult<VideoMetadataDraft> {
        return metadataOrchestrator.identifyVideo(
            video = video,
            settings = settings,
            allowAi = allowAi,
            audioLanguages = emptyList(),
            onStage = onStage,
        )
    }

    suspend fun saveEditedMetadata(
        draft: VideoMetadataDraft,
        syncNfo: Boolean,
    ): SandboxResult<SaveMetadataResult> {
        val entry = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getVideoByUri(draft.videoUri)
        }.getOrNull()
            ?: return SandboxResult.IsolatedFailure(SandboxId.DATABASE, "No se encontró el archivo en la biblioteca.")

        val cleanTitle = draft.title.trim().ifBlank { entry.title }
        val cleanSynopsis = draft.synopsis.trim().takeIf { it.isNotBlank() }
        val cleanStudio = draft.studioOrAuthor.trim().takeIf { it.isNotBlank() }
        val cleanGenres = draft.genres.trim().takeIf { it.isNotBlank() }
        val cleanPoster = draft.posterRemoteUrl?.trim()

        supervisor.runIsolated(SandboxId.DATABASE) {
            dao.updateVideoRichMetadata(
                uri = entry.uri,
                title = cleanTitle,
                categoryKey = draft.category.name,
                synopsis = cleanSynopsis,
                studioOrAuthor = cleanStudio,
                seasonNumber = draft.seasonNumber,
                episodeNumber = draft.episodeNumber,
                releaseYear = draft.releaseYear,
                genres = cleanGenres,
                posterRemoteUrl = cleanPoster,
                metadataSource = draft.source.name,
                confidence = draft.confidence.coerceIn(0f, 1f),
                isLocked = draft.lockManualEdits,
            )
        }

        val safResult = safFileManager.persistNfoAndOptionalRename(
            entry = entry,
            draft = draft.copy(title = cleanTitle),
            writeNfo = syncNfo,
        )

        return when (safResult) {
            is SandboxResult.Success -> {
                val saf = safResult.data
                if (saf.renamedPhysically || saf.updatedUri != entry.uri || saf.updatedSidecarSubtitleUri != entry.sidecarSubtitleUri) {
                    val refreshedEntry = entry.copy(
                        uri = saf.updatedUri,
                        fileName = saf.updatedFileName,
                        title = cleanTitle,
                        sidecarSubtitleUri = saf.updatedSidecarSubtitleUri,
                        detectedCategory = draft.category.name,
                        synopsis = cleanSynopsis,
                        studioOrAuthor = cleanStudio,
                        seasonNumber = draft.seasonNumber,
                        episodeNumber = draft.episodeNumber,
                        releaseYear = draft.releaseYear,
                        genres = cleanGenres,
                        posterRemoteUrl = cleanPoster ?: entry.posterRemoteUrl,
                        metadataSource = draft.source.name,
                        identificationConfidence = draft.confidence.coerceIn(0f, 1f),
                        isMetadataLocked = draft.lockManualEdits,
                    )
                    supervisor.runIsolated(SandboxId.DATABASE) {
                        dao.replaceRenamedVideoEntry(oldUri = entry.uri, updatedEntry = refreshedEntry)
                    }
                }
                SandboxResult.Success(
                    SaveMetadataResult(
                        updatedUri = saf.updatedUri,
                        message = saf.message,
                    ),
                )
            }

            is SandboxResult.IsolatedFailure -> SandboxResult.Success(
                SaveMetadataResult(
                    updatedUri = entry.uri,
                    message = "Metadatos guardados en catálogo (${safResult.message})",
                ),
            )
        }
    }

    fun getMetadataProviderHealth() = metadataOrchestrator.getProviderHealthSnapshots()

    fun getMetadataCacheSize(): Int = metadataOrchestrator.getCachedQueryCount()

    fun clearMetadataCache() = metadataOrchestrator.clearCatalogCache()

    suspend fun batchIdentifyPending(
        settings: UserPlayerSettings,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
    ): Pair<Int, Int> {
        if (settings.aiMetadataMode == AiMetadataMode.OFFLINE_ONLY) return 0 to 0
        val snapshot = supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getAllVideosSnapshot()
        }.getOrNull().orEmpty()

        val pending = snapshot.filter { entity ->
            val editedProtected = settings.protectEditedMetadata &&
                (entity.isMetadataLocked || entity.metadataSource == MetadataSource.MANUAL.name)
            !editedProtected &&
                (entity.metadataSource.isNullOrBlank() || entity.metadataSource == MetadataSource.LOCAL.name)
        }
        if (pending.isEmpty()) return 0 to 0

        val baseAllowAi = settings.aiMetadataMode == AiMetadataMode.AUTO_SMART && settings.geminiApiKey.isNotBlank()
        val aiBatchCap = settings.maxAiCallsPerBatch
        val minConf = settings.metadataMinConfidence.coerceIn(0.45f, 0.90f)
        var aiCallsUsed = 0
        var identified = 0
        var skipped = 0

        pending.forEachIndexed { index, entity ->
            val domainItem = entity.toDomainStub()
            onProgress(index + 1, pending.size, domainItem.title)
            val allowAiForItem = baseAllowAi && (aiBatchCap == 0 || aiCallsUsed < aiBatchCap)
            val res = identifyVideoMetadata(
                video = domainItem,
                settings = settings,
                allowAi = allowAiForItem,
            )
            if (res is SandboxResult.Success) {
                if (res.data.source == MetadataSource.GEMINI_TEXT || res.data.source == MetadataSource.GEMINI_VISION) {
                    aiCallsUsed++
                }
                if (res.data.confidence >= minConf) {
                    saveEditedMetadata(
                        draft = res.data.copy(lockManualEdits = false),
                        syncNfo = settings.syncNfoSidecarFiles,
                    )
                    identified++
                } else {
                    skipped++
                }
            } else {
                skipped++
            }
            if (index < pending.lastIndex) {
                delay(if (allowAiForItem) 350L else 140L)
            }
        }
        return identified to skipped
    }

    suspend fun linkFolder(treeUri: Uri): SandboxResult<Int> {
        return when (val scanResult = folderScanner.linkAndScanFolder(treeUri)) {
            is SandboxResult.Success -> {
                val payload = scanResult.data
                supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.upsertLinkedFolder(payload.folder)
                    dao.deleteNonPinnedVideosForFolder(payload.folder.treeUri)
                    if (payload.videos.isNotEmpty()) {
                        dao.upsertVideos(payload.videos)
                    }
                }
                enrichVideosAsync(payload.videos)
                SandboxResult.Success(payload.videos.size)
            }

            is SandboxResult.IsolatedFailure -> scanResult
        }
    }

    suspend fun unlinkFolder(treeUri: String) {
        supervisor.runIsolated(SandboxId.DATABASE) {
            dao.deleteNonPinnedVideosForFolder(treeUri)
            dao.deleteLinkedFolder(treeUri)
        }
    }

    suspend fun importDirectVideos(uris: List<Uri>): SandboxResult<List<VideoItem>> {
        return when (val res = folderScanner.importPickedVideos(uris)) {
            is SandboxResult.Success -> {
                val list = res.data
                if (list.isNotEmpty()) {
                    supervisor.runIsolated(SandboxId.DATABASE) {
                        dao.upsertVideos(list)
                    }
                    enrichVideosAsync(list)
                }
                SandboxResult.Success(list.map { it.toDomainStub() })
            }

            is SandboxResult.IsolatedFailure -> res
        }
    }

    suspend fun attachExternalSubtitle(videoUri: String, subUri: Uri): SandboxResult<ExternalSubtitleSpec> {
        return when (val res = subtitleSandbox.validateAndBuildExternalSubtitle(subUri)) {
            is SandboxResult.Success -> {
                supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.attachExternalSubtitle(videoUri, res.data.uri, res.data.mimeType)
                    val existingState = dao.getPlaybackState(videoUri)
                    dao.upsertPlaybackState(
                        (existingState ?: PlaybackStateEntity(
                            videoUri = videoUri,
                            lastPositionMs = 0L,
                            durationMs = 0L,
                            lastPlayedAt = System.currentTimeMillis(),
                            preferredAudioLang = null,
                            preferredSubtitleUri = null,
                            preferredSubtitleMime = null,
                            playbackSpeed = 1.0f,
                        )).copy(
                            preferredSubtitleUri = res.data.uri,
                            preferredSubtitleMime = res.data.mimeType,
                        ),
                    )
                }
                res
            }

            is SandboxResult.IsolatedFailure -> res
        }
    }

    suspend fun getVideoItem(videoUri: String): VideoItem? {
        val entity = dao.getVideoByUri(videoUri) ?: return null
        val state = dao.getPlaybackState(videoUri)
        return VideoItem(
            uri = entity.uri,
            folderUri = entity.folderUri,
            folderName = entity.folderName,
            title = entity.title,
            fileName = entity.fileName,
            containerFormat = entity.containerFormat,
            durationMs = entity.durationMs,
            sizeBytes = entity.sizeBytes,
            width = entity.width,
            height = entity.height,
            thumbnailPath = entity.thumbnailPath,
            accentColorArgb = entity.accentColorArgb,
            sidecarSubtitleUri = state?.preferredSubtitleUri ?: entity.sidecarSubtitleUri,
            sidecarSubtitleMime = state?.preferredSubtitleMime ?: entity.sidecarSubtitleMime,
            lastPositionMs = state?.lastPositionMs ?: 0L,
            lastPlayedAt = state?.lastPlayedAt ?: 0L,
            dateAddedMs = entity.dateAddedMs,
            isPinnedDirectPick = entity.isPinnedDirectPick,
            detectedCategory = parseCategory(entity.detectedCategory),
            synopsis = entity.synopsis,
            studioOrAuthor = entity.studioOrAuthor,
            seasonNumber = entity.seasonNumber,
            episodeNumber = entity.episodeNumber,
            releaseYear = entity.releaseYear,
            genres = entity.genres,
            posterRemoteUrl = entity.posterRemoteUrl?.takeIf { it.isNotBlank() },
            metadataSource = parseMetadataSource(entity.metadataSource),
            identificationConfidence = entity.identificationConfidence,
            isMetadataLocked = entity.isMetadataLocked,
        )
    }

    suspend fun getPlaybackState(videoUri: String): PlaybackStateEntity? {
        return supervisor.runIsolated(SandboxId.DATABASE) {
            dao.getPlaybackState(videoUri)
        }.getOrNull()
    }

    suspend fun savePlaybackProgress(
        videoUri: String,
        positionMs: Long,
        durationMs: Long,
        speed: Float,
        audioLang: String?,
        subtitleUri: String? = null,
        subtitleMime: String? = null,
    ) {
        supervisor.runIsolated(SandboxId.DATABASE) {
            val prev = dao.getPlaybackState(videoUri)
            dao.upsertPlaybackState(
                PlaybackStateEntity(
                    videoUri = videoUri,
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    lastPlayedAt = System.currentTimeMillis(),
                    preferredAudioLang = audioLang ?: prev?.preferredAudioLang,
                    preferredSubtitleUri = subtitleUri ?: prev?.preferredSubtitleUri,
                    preferredSubtitleMime = subtitleMime ?: prev?.preferredSubtitleMime,
                    playbackSpeed = speed,
                ),
            )
            if (durationMs > 0L) {
                val current = dao.getVideoByUri(videoUri)
                if (current != null && current.durationMs <= 0L) {
                    dao.updateVideoMetadata(
                        uri = videoUri,
                        durationMs = durationMs,
                        width = current.width,
                        height = current.height,
                        thumbnailPath = current.thumbnailPath,
                        accentColorArgb = current.accentColorArgb,
                    )
                }
            }
        }
    }

    private fun enrichVideosAsync(
        videos: List<VideoEntryEntity>,
        settings: UserPlayerSettings = UserPlayerSettings(),
    ) {
        val effective = SettingsPolicyResolver.resolve(settings).effective
        videos.forEach { video ->
            supervisor.isolatedScope.launch {
                val meta = thumbnailSandbox.extractMetadataAndThumbnail(
                    uriString = video.uri,
                    qualityMode = effective.thumbnailQualityMode,
                    powerMode = effective.resourcePowerMode,
                    maxCacheMb = effective.maxThumbnailCacheMb,
                    pauseDuringPlayback = effective.pauseThumbnailsDuringPlayback,
                ).getOrNull() ?: return@launch
                supervisor.runIsolated(SandboxId.DATABASE) {
                    dao.updateVideoMetadata(
                        uri = video.uri,
                        durationMs = meta.durationMs,
                        width = meta.width,
                        height = meta.height,
                        thumbnailPath = meta.thumbnailPath,
                        accentColorArgb = meta.accentColorArgb,
                    )
                }
            }
        }
    }

    private fun computeWatchStatistics(
        rawStats: List<WatchStatEntity>,
        titleStats: List<TitleWatchStatEntity>,
        hourlyStats: List<HourlyWatchStatEntity>,
        videoItems: List<VideoItem>,
        period: StatsPeriod,
        dailyGoalMinutes: Int,
        liveSession: LiveWatchSession?,
    ): WatchStatistics {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val esLocale = Locale.forLanguageTag("es-ES")
        val dayLabelFormat = SimpleDateFormat("EEE", esLocale)
        val monthLabelFormat = SimpleDateFormat("MMM", esLocale)
        val todayCal = Calendar.getInstance()
        val todayIso = isoFormat.format(todayCal.time)
        val yesterdayIso = isoFormat.format(
            (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }.time,
        )

        val minDateIso = period.daysCount?.let { days ->
            val startCal = (todayCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -(days - 1))
            }
            isoFormat.format(startCal.time)
        }

        fun inPeriod(dateIso: String): Boolean = minDateIso == null || dateIso >= minDateIso

        val statsByDate = rawStats.groupBy { it.dateIso }
        val filteredStats = rawStats.filter { inPeriod(it.dateIso) }
        val filteredTitles = titleStats.filter { inPeriod(it.dateIso) }
        val filteredHourly = hourlyStats.filter { inPeriod(it.dateIso) }

        val todayMs = statsByDate[todayIso].orEmpty().sumOf { it.watchedMs }
        val moviesMs = filteredStats.filter { normalizeCategory(it.categoryKey) == MediaCategory.MOVIES }.sumOf { it.watchedMs }
        val seriesMs = filteredStats.filter { normalizeCategory(it.categoryKey) == MediaCategory.SERIES }.sumOf { it.watchedMs }
        val animeMs = filteredStats.filter { normalizeCategory(it.categoryKey) == MediaCategory.ANIME }.sumOf { it.watchedMs }
        val totalMs = moviesMs + seriesMs + animeMs

        val (currentStreak, bestStreak) = computeStreaks(
            activeDates = rawStats.filter { it.watchedMs > 0L }.map { it.dateIso }.toSet(),
            todayIso = todayIso,
            yesterdayIso = yesterdayIso,
            isoFormat = isoFormat,
        )

        val dailyBreakdown = buildDailyBreakdown(
            period = period,
            todayCal = todayCal,
            todayIso = todayIso,
            isoFormat = isoFormat,
            dayLabelFormat = dayLabelFormat,
            monthLabelFormat = monthLabelFormat,
            statsByDate = statsByDate,
            esLocale = esLocale,
        )

        val hourTotals = filteredHourly.groupBy { slotForHour(it.hourOfDay) }
        val timeOfDayBreakdown = TimeOfDaySlot.entries.map { slot ->
            TimeSlotStat(
                slot = slot,
                watchedMs = hourTotals[slot].orEmpty().sumOf { it.watchedMs },
            )
        }
        val peakTimeSlot = timeOfDayBreakdown.maxByOrNull { it.watchedMs }?.takeIf { it.watchedMs > 0L }?.slot

        val titleTotalMs = filteredTitles.sumOf { it.watchedMs }
        val weightedSpeed = if (titleTotalMs > 0L) {
            (filteredTitles.sumOf { it.weightedSpeedSumMs } / titleTotalMs.toDouble()).toFloat()
        } else {
            1.0f
        }

        val catalogTitles = CatalogGrouper.buildCatalogTitles(videoItems)
        val catalogByVideoUri = buildMap {
            catalogTitles.forEach { group ->
                group.episodes.forEach { ep -> put(ep.uri, group) }
            }
        }
        val topTitles = filteredTitles
            .groupBy { row -> catalogByVideoUri[row.videoUri]?.groupKey ?: "raw_${row.videoUri}" }
            .map { (_, rows) ->
                val groupedTitle = rows.firstNotNullOfOrNull { catalogByVideoUri[it.videoUri] }
                val latest = rows.maxByOrNull { it.dateIso }
                val watchedMs = rows.sumOf { it.watchedMs }
                val category = groupedTitle?.category ?: normalizeCategory(latest?.categoryKey ?: "")
                val progress = groupedTitle?.overallProgress ?: 0f
                val isCompleted = groupedTitle != null &&
                    groupedTitle.episodes.isNotEmpty() &&
                    groupedTitle.episodes.all { it.durationMs > 0L && it.progressFraction >= 0.90f }
                TitleWatchStat(
                    videoUri = groupedTitle?.primaryPlayableVideo?.uri ?: latest?.videoUri ?: rows.first().videoUri,
                    title = groupedTitle?.displayTitle ?: latest?.title ?: "Video",
                    category = category,
                    watchedMs = watchedMs,
                    progressFraction = progress,
                    isCompleted = isCompleted,
                )
            }
            .sortedByDescending { it.watchedMs }
            .take(5)

        val completedVideos = videoItems.filter { it.durationMs > 0L && it.progressFraction >= 0.90f }
        val moviesCompleted = completedVideos.count { it.inferredCategory == MediaCategory.MOVIES }
        val seriesCompleted = completedVideos.count { it.inferredCategory == MediaCategory.SERIES }
        val animeCompleted = completedVideos.count { it.inferredCategory == MediaCategory.ANIME }

        return WatchStatistics(
            period = period,
            totalWatchTimeMs = totalMs,
            todayWatchTimeMs = todayMs,
            dailyGoalMinutes = dailyGoalMinutes.coerceIn(15, 480),
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            moviesWatchTimeMs = moviesMs,
            seriesWatchTimeMs = seriesMs,
            animeWatchTimeMs = animeMs,
            moviesCompletedCount = moviesCompleted,
            seriesCompletedCount = seriesCompleted,
            animeCompletedCount = animeCompleted,
            completedTitlesCount = completedVideos.size,
            watchedTitlesCount = videoItems.count { it.lastPlayedAt > 0L },
            totalLibraryTitlesCount = videoItems.size,
            totalLibraryDurationMs = videoItems.sumOf { it.durationMs.coerceAtLeast(0L) },
            weightedAverageSpeed = weightedSpeed,
            dailyBreakdown = dailyBreakdown,
            timeOfDayBreakdown = timeOfDayBreakdown,
            peakTimeSlot = peakTimeSlot,
            topTitles = topTitles,
            liveSession = liveSession,
        )
    }

    private fun buildDailyBreakdown(
        period: StatsPeriod,
        todayCal: Calendar,
        todayIso: String,
        isoFormat: SimpleDateFormat,
        dayLabelFormat: SimpleDateFormat,
        monthLabelFormat: SimpleDateFormat,
        statsByDate: Map<String, List<WatchStatEntity>>,
        esLocale: Locale,
    ): List<DailyWatchStat> {
        fun categoryTotalsForDates(dates: List<String>): Triple<Long, Long, Long> {
            var m = 0L
            var s = 0L
            var a = 0L
            dates.forEach { iso ->
                statsByDate[iso].orEmpty().forEach { row ->
                    when (normalizeCategory(row.categoryKey)) {
                        MediaCategory.MOVIES -> m += row.watchedMs
                        MediaCategory.SERIES -> s += row.watchedMs
                        MediaCategory.ANIME -> a += row.watchedMs
                        MediaCategory.ALL -> Unit
                    }
                }
            }
            return Triple(m, s, a)
        }

        return when (period) {
            StatsPeriod.TODAY -> {
                val (todayM, todayS, todayA) = categoryTotalsForDates(listOf(todayIso))
                val last7Isos = (6 downTo 0).map { offset ->
                    val cal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                    isoFormat.format(cal.time)
                }
                val activeCount = last7Isos.count { statsByDate[it].orEmpty().sumOf { r -> r.watchedMs } > 0L }.coerceAtLeast(1)
                val (sumM, sumS, sumA) = categoryTotalsForDates(last7Isos)
                listOf(
                    DailyWatchStat(
                        key = todayIso,
                        dayLabel = "Hoy",
                        moviesMs = todayM,
                        seriesMs = todayS,
                        animeMs = todayA,
                    ),
                    DailyWatchStat(
                        key = "avg_7d",
                        dayLabel = "Prom. 7D",
                        moviesMs = sumM / activeCount,
                        seriesMs = sumS / activeCount,
                        animeMs = sumA / activeCount,
                    ),
                )
            }

            StatsPeriod.WEEK -> {
                (6 downTo 0).map { offset ->
                    val dayCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                    val iso = isoFormat.format(dayCal.time)
                    val label = if (offset == 0) {
                        "Hoy"
                    } else {
                        dayLabelFormat.format(dayCal.time)
                            .replace(".", "")
                            .replaceFirstChar { it.titlecase(esLocale) }
                    }
                    val (m, s, a) = categoryTotalsForDates(listOf(iso))
                    DailyWatchStat(key = iso, dayLabel = label, moviesMs = m, seriesMs = s, animeMs = a)
                }
            }

            StatsPeriod.MONTH -> {
                // 6 consecutive 5-day buckets covering the last 30 days
                (5 downTo 0).map { bucketIndex ->
                    val endOffset = bucketIndex * 5
                    val startOffset = endOffset + 4
                    val bucketIsos = (startOffset downTo endOffset).map { offset ->
                        val cal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
                        isoFormat.format(cal.time)
                    }
                    val endCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -endOffset) }
                    val label = if (bucketIndex == 0) {
                        "Hoy"
                    } else {
                        "${endCal.get(Calendar.DAY_OF_MONTH)}"
                    }
                    val (m, s, a) = categoryTotalsForDates(bucketIsos)
                    DailyWatchStat(
                        key = "b_$bucketIndex",
                        dayLabel = label,
                        moviesMs = m,
                        seriesMs = s,
                        animeMs = a,
                    )
                }
            }

            StatsPeriod.ALL_TIME -> {
                val monthPrefixFormat = SimpleDateFormat("yyyy-MM", Locale.US)
                (5 downTo 0).map { offset ->
                    val cal = (todayCal.clone() as Calendar).apply {
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, -offset)
                    }
                    val prefix = monthPrefixFormat.format(cal.time)
                    val label = monthLabelFormat.format(cal.time)
                        .replace(".", "")
                        .replaceFirstChar { it.titlecase(esLocale) }
                    val monthDates = statsByDate.keys.filter { it.startsWith(prefix) }
                    val (m, s, a) = categoryTotalsForDates(monthDates)
                    DailyWatchStat(key = prefix, dayLabel = label, moviesMs = m, seriesMs = s, animeMs = a)
                }
            }
        }
    }

    private fun computeStreaks(
        activeDates: Set<String>,
        todayIso: String,
        yesterdayIso: String,
        isoFormat: SimpleDateFormat,
    ): Pair<Int, Int> {
        if (activeDates.isEmpty()) return 0 to 0

        val dayNumbers = activeDates.mapNotNull { iso ->
            runCatching {
                val parsed = isoFormat.parse(iso) ?: return@mapNotNull null
                val cal = Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                (cal.timeInMillis / 86_400_000L)
            }.getOrNull()
        }.distinct().sorted()

        var best = 0
        var run = 0
        var prevDay: Long? = null
        for (day in dayNumbers) {
            run = if (prevDay != null && day == prevDay + 1L) run + 1 else 1
            best = max(best, run)
            prevDay = day
        }

        val anchorIso = when {
            todayIso in activeDates -> todayIso
            yesterdayIso in activeDates -> yesterdayIso
            else -> null
        }
        val current = if (anchorIso == null) {
            0
        } else {
            val anchorCal = Calendar.getInstance().apply {
                time = isoFormat.parse(anchorIso)!!
            }
            var count = 0
            while (true) {
                val iso = isoFormat.format(anchorCal.time)
                if (iso in activeDates) {
                    count++
                    anchorCal.add(Calendar.DAY_OF_YEAR, -1)
                } else {
                    break
                }
            }
            count
        }
        return current to max(best, current)
    }

    private fun slotForHour(hourOfDay: Int): TimeOfDaySlot = when (hourOfDay) {
        in 6..11 -> TimeOfDaySlot.MORNING
        in 12..17 -> TimeOfDaySlot.AFTERNOON
        in 18..23 -> TimeOfDaySlot.NIGHT
        else -> TimeOfDaySlot.LATE_NIGHT
    }

    private fun normalizeCategory(key: String): MediaCategory = when (key) {
        MediaCategory.MOVIES.name -> MediaCategory.MOVIES
        MediaCategory.ANIME.name -> MediaCategory.ANIME
        MediaCategory.SERIES.name, "SERIES_ANIME" -> MediaCategory.SERIES
        else -> MediaCategory.SERIES
    }

    private fun parseCategory(raw: String?): MediaCategory? = when (raw) {
        MediaCategory.MOVIES.name -> MediaCategory.MOVIES
        MediaCategory.SERIES.name -> MediaCategory.SERIES
        MediaCategory.ANIME.name -> MediaCategory.ANIME
        else -> null
    }

    private fun parseMetadataSource(raw: String?): MetadataSource =
        MetadataSource.entries.firstOrNull { it.name == raw } ?: MetadataSource.LOCAL

    private fun VideoWithProgressTuple.toDomain(): VideoItem {
        return VideoItem(
            uri = uri,
            folderUri = folderUri,
            folderName = folderName,
            title = title,
            fileName = fileName,
            containerFormat = containerFormat,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            thumbnailPath = thumbnailPath,
            accentColorArgb = accentColorArgb,
            sidecarSubtitleUri = sidecarSubtitleUri,
            sidecarSubtitleMime = sidecarSubtitleMime,
            lastPositionMs = lastPositionMs ?: 0L,
            lastPlayedAt = lastPlayedAt ?: 0L,
            dateAddedMs = dateAddedMs,
            isPinnedDirectPick = isPinnedDirectPick,
            detectedCategory = parseCategory(detectedCategory),
            synopsis = synopsis,
            studioOrAuthor = studioOrAuthor,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            releaseYear = releaseYear,
            genres = genres,
            posterRemoteUrl = posterRemoteUrl?.takeIf { it.isNotBlank() },
            metadataSource = parseMetadataSource(metadataSource),
            identificationConfidence = identificationConfidence,
            isMetadataLocked = isMetadataLocked,
        )
    }

    private fun VideoEntryEntity.toDomainStub(): VideoItem {
        return VideoItem(
            uri = uri,
            folderUri = folderUri,
            folderName = folderName,
            title = title,
            fileName = fileName,
            containerFormat = containerFormat,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            width = width,
            height = height,
            thumbnailPath = thumbnailPath,
            accentColorArgb = accentColorArgb,
            sidecarSubtitleUri = sidecarSubtitleUri,
            sidecarSubtitleMime = sidecarSubtitleMime,
            lastPositionMs = 0L,
            lastPlayedAt = 0L,
            dateAddedMs = dateAddedMs,
            isPinnedDirectPick = isPinnedDirectPick,
            detectedCategory = parseCategory(detectedCategory),
            synopsis = synopsis,
            studioOrAuthor = studioOrAuthor,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            releaseYear = releaseYear,
            genres = genres,
            posterRemoteUrl = posterRemoteUrl?.takeIf { it.isNotBlank() },
            metadataSource = parseMetadataSource(metadataSource),
            identificationConfidence = identificationConfidence,
            isMetadataLocked = isMetadataLocked,
        )
    }
}
