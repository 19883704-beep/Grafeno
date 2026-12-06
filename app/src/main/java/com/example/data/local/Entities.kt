package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "linked_folders")
data class LinkedFolderEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val lastScannedAt: Long,
    val isAccessible: Boolean,
)

@Entity(tableName = "video_entries")
data class VideoEntryEntity(
    @PrimaryKey val uri: String,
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
    val detectedCategory: String? = null,
    val synopsis: String? = null,
    val studioOrAuthor: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val releaseYear: Int? = null,
    val genres: String? = null,
    val posterRemoteUrl: String? = null,
    val metadataSource: String? = null,
    val identificationConfidence: Float = 0f,
    val isMetadataLocked: Boolean = false,
)

@Entity(tableName = "playback_states")
data class PlaybackStateEntity(
    @PrimaryKey val videoUri: String,
    val lastPositionMs: Long,
    val durationMs: Long,
    val lastPlayedAt: Long,
    val preferredAudioLang: String?,
    val preferredSubtitleUri: String?,
    val preferredSubtitleMime: String?,
    val playbackSpeed: Float,
)

@Entity(tableName = "watch_stats", primaryKeys = ["dateIso", "categoryKey"])
data class WatchStatEntity(
    val dateIso: String,
    val categoryKey: String,
    val watchedMs: Long,
)

@Entity(tableName = "title_watch_stats", primaryKeys = ["dateIso", "videoUri"])
data class TitleWatchStatEntity(
    val dateIso: String,
    val videoUri: String,
    val categoryKey: String,
    val title: String,
    val watchedMs: Long,
    val weightedSpeedSumMs: Double,
)

@Entity(tableName = "hourly_watch_stats", primaryKeys = ["dateIso", "hourOfDay"])
data class HourlyWatchStatEntity(
    val dateIso: String,
    val hourOfDay: Int,
    val watchedMs: Long,
)
