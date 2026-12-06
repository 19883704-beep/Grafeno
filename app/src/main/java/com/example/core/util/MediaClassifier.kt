package com.example.core.util

import androidx.media3.common.MimeTypes
import com.example.core.model.MediaCategory

/**
 * Multi-signal automatic media classifier distinguishing Películas, Series, and Anime
 * from file/folder patterns, subtitle formats, duration, and real Media3 audio tracks.
 */
object MediaClassifier {

    private val animeKeywordRegex = Regex(
        """(?i)(\banime\b|\banimes\b|\bcrunchy\b|\bfansub\b|\bsubsplease\b|\berai-raws\b|\bhorriblesubs\b|\bjudas\b|\bova\b|\bona\b|\boad\b|\bncop\b|\bnced\b|\b10bit\b|\bdual[\s._-]?audio\b|\bsub[\s._-]?esp\b|\bjpn\b|\bjap\b)""",
    )
    private val fansubBracketPrefixRegex = Regex("""^\s*\[[^\]]{2,24}\]""")
    private val episodeRegex = Regex(
        """(?i)(\bs\d{1,2}\s?e\d{1,3}\b|\b\d{1,2}x\d{2,3}\b|\be\d{2,3}\b|\bep[\s._-]?\d+\b|\bcap[\s._-]?\d+\b|\bepisodio[\s._-]?\d+\b|\bcapitulo[\s._-]?\d+\b|\btemporada\b|\bseason\b|\s-\s\d{2,3}(\s|\[|$))""",
    )
    private val movieExplicitRegex = Regex(
        """(?i)(\bpelicula\b|\bpelícula\b|\bmovie\b|\bfilm\b|\bdirector'?s[\s._-]?cut\b|\bimax\b|\bextended\b)""",
    )
    private val japaneseLangCodes = setOf("ja", "jpn", "japanese", "japonés", "japones")

    fun classify(
        title: String,
        fileName: String,
        folderName: String,
        durationMs: Long,
        sidecarSubtitleMime: String? = null,
        sidecarSubtitleUri: String? = null,
        audioLanguages: List<String> = emptyList(),
        subtitleFormats: List<String> = emptyList(),
    ): MediaCategory {
        val combined = "$title $fileName $folderName"
        val hasEpisodeToken = episodeRegex.containsMatchIn(combined)
        val hasExplicitMovie = movieExplicitRegex.containsMatchIn(combined)
        val hasAnimeKeyword = animeKeywordRegex.containsMatchIn(combined)
        val hasFansubTag = fansubBracketPrefixRegex.containsMatchIn(fileName)

        val hasJapaneseAudio = audioLanguages.any { lang ->
            val normalized = lang.trim().lowercase()
            normalized in japaneseLangCodes || normalized.startsWith("ja-")
        }

        val hasStyledAssSub = sidecarSubtitleMime == MimeTypes.TEXT_SSA ||
            sidecarSubtitleUri?.lowercase()?.let { it.endsWith(".ass") || it.endsWith(".ssa") } == true ||
            subtitleFormats.any { fmt ->
                val f = fmt.lowercase()
                f.contains("ssa") || f.contains("ass")
            }

        // Anime signal score: strong automatic identification via release tags, folder, Japanese audio, or ASS/SSA subs
        val animeScore = buildIntScore {
            if (hasAnimeKeyword) add(3)
            if (hasJapaneseAudio) add(3)
            if (hasStyledAssSub && !hasExplicitMovie) add(2)
            if (hasFansubTag && hasEpisodeToken) add(2)
            if (hasFansubTag && durationMs in 1L..3_300_000L) add(1)
        }

        if (animeScore >= 3) {
            return MediaCategory.ANIME
        }

        if (hasExplicitMovie && !hasEpisodeToken) {
            return MediaCategory.MOVIES
        }

        if (hasEpisodeToken) {
            return if (animeScore >= 2) MediaCategory.ANIME else MediaCategory.SERIES
        }

        if (durationMs in 1L..3_300_000L) {
            return if (animeScore >= 2) MediaCategory.ANIME else MediaCategory.SERIES
        }

        return if (hasJapaneseAudio && hasStyledAssSub) MediaCategory.ANIME else MediaCategory.MOVIES
    }

    fun refineFromPlaybackTracks(
        title: String,
        fileName: String,
        folderName: String,
        durationMs: Long,
        sidecarSubtitleMime: String?,
        sidecarSubtitleUri: String?,
        audioLanguages: List<String>,
        subtitleFormats: List<String>,
    ): MediaCategory {
        return classify(
            title = title,
            fileName = fileName,
            folderName = folderName,
            durationMs = durationMs,
            sidecarSubtitleMime = sidecarSubtitleMime,
            sidecarSubtitleUri = sidecarSubtitleUri,
            audioLanguages = audioLanguages,
            subtitleFormats = subtitleFormats,
        )
    }

    private inline fun buildIntScore(block: ScoreBuilder.() -> Unit): Int {
        return ScoreBuilder().apply(block).value
    }

    private class ScoreBuilder {
        var value: Int = 0
        fun add(points: Int) {
            value += points
        }
    }
}
