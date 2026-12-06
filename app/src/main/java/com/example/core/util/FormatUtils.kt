package com.example.core.util

import java.util.Locale

object FormatUtils {
    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatWatchTimeHuman(ms: Long): String {
        if (ms <= 0L) return "0 min"
        val totalMinutes = ms / 60_000L
        if (totalMinutes < 1L) {
            val secs = (ms / 1000L).coerceAtLeast(1L)
            return "$secs s"
        }
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "$hours h $minutes min"
            hours > 0L -> "$hours h"
            else -> "$minutes min"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun cleanTitle(fileName: String): String {
        val withoutExt = fileName.substringBeforeLast('.')
        return withoutExt
            .replace('.', ' ')
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { fileName }
    }

    private val genericFolderNames = setOf(
        "descargas", "download", "downloads", "movies", "peliculas", "películas",
        "series", "anime", "animes", "camera", "whatsapp video", "demo",
        "archivos abiertos", "dispositivo", "videos", "video", "dcim",
        "ovas", "ova", "extras", "especiales", "specials", "capitulos", "capítulos",
        "episodios", "episodes",
    )

    private val seasonFolderRegex = Regex("""(?i)^(?:temporada|season|temp|s|t)\s*\d{1,2}$""")

    fun isGenericOrSeasonFolder(folderName: String?): Boolean {
        val normalized = folderName?.trim()?.lowercase().orEmpty()
        if (normalized.isBlank()) return true
        return normalized in genericFolderNames || seasonFolderRegex.matches(normalized)
    }

    fun extractSeriesBaseTitle(title: String, fallbackFolderName: String? = null): String {
        val stripped = title
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(
                Regex(
                    """(?i)\b(s\d{1,2}\s?[ex]\d{1,3}|\d{1,2}x\d{2,3}|e\d{2,3}|ep\.?\s?\d+|episode\s?\d+|episodio\s?\d+|cap\.?\s?\d+|cap[íi]tulo\s?\d+|temporada\s?\d+|season\s?\d+|ova\s?\d*)\b.*""",
                ),
                "",
            )
            .replace(Regex("""(?i)\s+#\d{1,4}(?:\s|$).*"""), "")
            .replace(Regex("""(?i)\s+[-–—]\s*\d{1,4}(?:\s|$).*"""), "")
            .replace(Regex("""(?i)\b(2160p|1080p|720p|480p|4k|uhd|hdr|x265|x264|hevc|av1|webrip|bluray|dual|latino|sub)\b.*"""), "")
            .replace(Regex("""\s+(?:0*\d{1,3}|1[0-8]\d{2})$"""), "")
            .replace(Regex("""[-–—:\s]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (stripped.isNotBlank() && !stripped.all { it.isDigit() }) {
            return stripped
        }

        val cleanFolder = fallbackFolderName
            ?.trim()
            ?.takeIf { !isGenericOrSeasonFolder(it) }
            ?.let { cleanTitle(it) }

        return cleanFolder ?: stripped.ifBlank { title }
    }
}
