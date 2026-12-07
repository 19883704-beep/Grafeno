package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class VideoWithProgressTuple(
    val uri: String,
    val folderUri: String,
    val folderName: String,
    val title: String,
    val fileName: String,
    val containerFormat: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val accentColorArgb: Long,
    val sidecarSubtitleUri: String?,
    val sidecarSubtitleMime: String?,
    val dateAddedMs: Long,
    val isPinnedDirectPick: Boolean,
    val detectedCategory: String?,
    val synopsis: String?,
    val studioOrAuthor: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val releaseYear: Int?,
    val genres: String?,
    val posterRemoteUrl: String?,
    val metadataSource: String?,
    val identificationConfidence: Float,
    val isMetadataLocked: Boolean,
    val lastPositionMs: Long?,
    val lastPlayedAt: Long?,
)

@Dao
interface LumaCineDao {
    @Query("SELECT * FROM kino_plugins ORDER BY installedAtMs DESC")
    fun observeKinoPlugins(): Flow<List<KinoPluginEntity>>

    @Query("SELECT * FROM kino_plugins WHERE id = :pluginId LIMIT 1")
    suspend fun getKinoPlugin(pluginId: String): KinoPluginEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKinoPlugin(plugin: KinoPluginEntity)

    @Query("UPDATE kino_plugins SET enabled = :enabled WHERE id = :pluginId")
    suspend fun setKinoPluginEnabled(pluginId: String, enabled: Boolean)

    @Query("DELETE FROM kino_plugins WHERE id = :pluginId")
    suspend fun deleteKinoPlugin(pluginId: String)

    @Query("SELECT * FROM linked_folders ORDER BY displayName ASC")
    fun observeLinkedFolders(): Flow<List<LinkedFolderEntity>>

    @Query("SELECT * FROM linked_folders")
    suspend fun getLinkedFoldersSnapshot(): List<LinkedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinkedFolder(folder: LinkedFolderEntity)

    @Query("UPDATE linked_folders SET isAccessible = :accessible, lastScannedAt = :scannedAt WHERE treeUri = :treeUri")
    suspend fun updateFolderAccess(treeUri: String, accessible: Boolean, scannedAt: Long)

    @Query("DELETE FROM linked_folders WHERE treeUri = :treeUri")
    suspend fun deleteLinkedFolder(treeUri: String)

    @Query(
        """
        SELECT v.*, p.lastPositionMs, p.lastPlayedAt
        FROM video_entries v
        LEFT JOIN playback_states p ON v.uri = p.videoUri
        ORDER BY v.dateAddedMs DESC
        """,
    )
    fun observeAllVideosWithProgress(): Flow<List<VideoWithProgressTuple>>

    @Query("SELECT * FROM video_entries WHERE uri = :uri LIMIT 1")
    suspend fun getVideoByUri(uri: String): VideoEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideos(videos: List<VideoEntryEntity>)

    @Query("DELETE FROM video_entries WHERE folderUri = :folderUri AND isPinnedDirectPick = 0")
    suspend fun deleteNonPinnedVideosForFolder(folderUri: String)

    @Query("DELETE FROM video_entries WHERE uri = :uri")
    suspend fun deleteVideoByUri(uri: String)

    @Query("DELETE FROM video_entries WHERE folderUri = 'demo://bundled'")
    suspend fun deleteBundledDemoVideos()

    @Query(
        """
        UPDATE video_entries
        SET durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            width = CASE WHEN :width > 0 THEN :width ELSE width END,
            height = CASE WHEN :height > 0 THEN :height ELSE height END,
            thumbnailPath = COALESCE(:thumbnailPath, thumbnailPath),
            accentColorArgb = :accentColorArgb
        WHERE uri = :uri
        """,
    )
    suspend fun updateVideoMetadata(
        uri: String,
        durationMs: Long,
        width: Int,
        height: Int,
        thumbnailPath: String?,
        accentColorArgb: Long,
    )

    @Query("SELECT * FROM video_entries")
    suspend fun getAllVideosSnapshot(): List<VideoEntryEntity>

    @Query("UPDATE video_entries SET thumbnailPath = NULL")
    suspend fun clearAllThumbnailPaths()

    @Query("UPDATE video_entries SET sidecarSubtitleUri = :subUri, sidecarSubtitleMime = :subMime WHERE uri = :videoUri")
    suspend fun attachExternalSubtitle(videoUri: String, subUri: String, subMime: String)

    @Query("SELECT * FROM playback_states WHERE videoUri = :videoUri LIMIT 1")
    suspend fun getPlaybackState(videoUri: String): PlaybackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaybackState(state: PlaybackStateEntity)

    @Query("UPDATE video_entries SET detectedCategory = :categoryKey WHERE uri = :uri")
    suspend fun updateDetectedCategory(uri: String, categoryKey: String)

    @Query(
        """
        UPDATE video_entries
        SET title = :title,
            detectedCategory = :categoryKey,
            synopsis = :synopsis,
            studioOrAuthor = :studioOrAuthor,
            seasonNumber = :seasonNumber,
            episodeNumber = :episodeNumber,
            releaseYear = :releaseYear,
            genres = :genres,
            posterRemoteUrl = COALESCE(:posterRemoteUrl, posterRemoteUrl),
            metadataSource = :metadataSource,
            identificationConfidence = :confidence,
            isMetadataLocked = :isLocked
        WHERE uri = :uri
        """,
    )
    suspend fun updateVideoRichMetadata(
        uri: String,
        title: String,
        categoryKey: String,
        synopsis: String?,
        studioOrAuthor: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        releaseYear: Int?,
        genres: String?,
        posterRemoteUrl: String?,
        metadataSource: String,
        confidence: Float,
        isLocked: Boolean,
    )

    @Query("UPDATE video_entries SET sidecarSubtitleUri = :subUri, sidecarSubtitleMime = :subMime WHERE uri = :videoUri")
    suspend fun updateSidecarSubtitle(videoUri: String, subUri: String?, subMime: String?)

    @Query("UPDATE playback_states SET videoUri = :newUri WHERE videoUri = :oldUri")
    suspend fun migratePlaybackStateUri(oldUri: String, newUri: String)

    @Query("UPDATE title_watch_stats SET videoUri = :newUri, title = :newTitle WHERE videoUri = :oldUri")
    suspend fun migrateTitleWatchStatUri(oldUri: String, newUri: String, newTitle: String)

    @Transaction
    suspend fun replaceRenamedVideoEntry(
        oldUri: String,
        updatedEntry: VideoEntryEntity,
    ) {
        if (oldUri != updatedEntry.uri) {
            deleteVideoByUri(oldUri)
            upsertVideos(listOf(updatedEntry))
            migratePlaybackStateUri(oldUri, updatedEntry.uri)
            migrateTitleWatchStatUri(oldUri, updatedEntry.uri, updatedEntry.title)
        } else {
            upsertVideos(listOf(updatedEntry))
        }
    }

    @Query("SELECT * FROM watch_stats ORDER BY dateIso DESC")
    fun observeWatchStats(): Flow<List<WatchStatEntity>>

    @Query("SELECT * FROM title_watch_stats ORDER BY dateIso DESC")
    fun observeTitleWatchStats(): Flow<List<TitleWatchStatEntity>>

    @Query("SELECT * FROM hourly_watch_stats ORDER BY dateIso DESC")
    fun observeHourlyWatchStats(): Flow<List<HourlyWatchStatEntity>>

    @Query("SELECT * FROM watch_stats WHERE dateIso = :dateIso AND categoryKey = :categoryKey LIMIT 1")
    suspend fun getWatchStat(dateIso: String, categoryKey: String): WatchStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchStat(stat: WatchStatEntity)

    @Query("SELECT * FROM title_watch_stats WHERE dateIso = :dateIso AND videoUri = :videoUri LIMIT 1")
    suspend fun getTitleWatchStat(dateIso: String, videoUri: String): TitleWatchStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTitleWatchStat(stat: TitleWatchStatEntity)

    @Query("SELECT * FROM hourly_watch_stats WHERE dateIso = :dateIso AND hourOfDay = :hourOfDay LIMIT 1")
    suspend fun getHourlyWatchStat(dateIso: String, hourOfDay: Int): HourlyWatchStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHourlyWatchStat(stat: HourlyWatchStatEntity)

    @Transaction
    suspend fun addDetailedWatchTime(
        dateIso: String,
        hourOfDay: Int,
        videoUri: String,
        title: String,
        categoryKey: String,
        deltaMs: Long,
        speed: Float,
    ) {
        if (deltaMs <= 0L) return
        val existingCat = getWatchStat(dateIso, categoryKey)
        upsertWatchStat(
            WatchStatEntity(
                dateIso = dateIso,
                categoryKey = categoryKey,
                watchedMs = (existingCat?.watchedMs ?: 0L) + deltaMs,
            ),
        )

        val safeSpeed = speed.coerceIn(0.25f, 4.0f).toDouble()
        val existingTitle = getTitleWatchStat(dateIso, videoUri)
        upsertTitleWatchStat(
            TitleWatchStatEntity(
                dateIso = dateIso,
                videoUri = videoUri,
                categoryKey = categoryKey,
                title = title.ifBlank { existingTitle?.title ?: "Video" },
                watchedMs = (existingTitle?.watchedMs ?: 0L) + deltaMs,
                weightedSpeedSumMs = (existingTitle?.weightedSpeedSumMs ?: 0.0) + (deltaMs * safeSpeed),
            ),
        )

        val safeHour = hourOfDay.coerceIn(0, 23)
        val existingHour = getHourlyWatchStat(dateIso, safeHour)
        upsertHourlyWatchStat(
            HourlyWatchStatEntity(
                dateIso = dateIso,
                hourOfDay = safeHour,
                watchedMs = (existingHour?.watchedMs ?: 0L) + deltaMs,
            ),
        )
    }

    @Query("DELETE FROM watch_stats")
    suspend fun deleteAllWatchStats()

    @Query("DELETE FROM title_watch_stats")
    suspend fun deleteAllTitleWatchStats()

    @Query("DELETE FROM hourly_watch_stats")
    suspend fun deleteAllHourlyWatchStats()

    @Transaction
    suspend fun clearWatchStats() {
        deleteAllWatchStats()
        deleteAllTitleWatchStats()
        deleteAllHourlyWatchStats()
    }
}
