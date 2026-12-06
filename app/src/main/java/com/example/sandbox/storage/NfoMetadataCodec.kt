package com.example.sandbox.storage

import com.example.core.model.MediaCategory
import com.example.core.model.MetadataSource
import com.example.core.model.VideoMetadataDraft

data class ParsedNfoMetadata(
    val title: String? = null,
    val category: MediaCategory? = null,
    val synopsis: String? = null,
    val studioOrAuthor: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val releaseYear: Int? = null,
    val genres: String? = null,
    val posterRemoteUrl: String? = null,
    val source: MetadataSource = MetadataSource.NFO,
)

/**
 * Portable XML .nfo codec compatible with Kodi / Jellyfin sidecar conventions
 * plus LumaCine category/source attributes for zero-loss offline persistence.
 */
object NfoMetadataCodec {

    fun serialize(draft: VideoMetadataDraft): String {
        val rootTag = if (draft.category == MediaCategory.MOVIES) "movie" else "episodedetails"
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<").append(rootTag).append(">\n")
        sb.append("  <title>").append(escapeXml(draft.title)).append("</title>\n")
        if (draft.synopsis.isNotBlank()) {
            sb.append("  <plot>").append(escapeXml(draft.synopsis)).append("</plot>\n")
        }
        if (draft.studioOrAuthor.isNotBlank()) {
            sb.append("  <studio>").append(escapeXml(draft.studioOrAuthor)).append("</studio>\n")
        }
        draft.seasonNumber?.let {
            sb.append("  <season>").append(it).append("</season>\n")
        }
        draft.episodeNumber?.let {
            sb.append("  <episode>").append(it).append("</episode>\n")
        }
        draft.releaseYear?.let {
            sb.append("  <year>").append(it).append("</year>\n")
        }
        draft.genres.split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .forEach { genre ->
                sb.append("  <genre>").append(escapeXml(genre)).append("</genre>\n")
            }
        draft.posterRemoteUrl?.takeIf { it.isNotBlank() }?.let { thumb ->
            sb.append("  <thumb>").append(escapeXml(thumb)).append("</thumb>\n")
        }
        sb.append("  <lumacine_category>").append(draft.category.name).append("</lumacine_category>\n")
        sb.append("  <lumacine_source>").append(draft.source.name).append("</lumacine_source>\n")
        sb.append("</").append(rootTag).append(">\n")
        return sb.toString()
    }

    fun parse(xml: String): ParsedNfoMetadata? {
        if (xml.isBlank()) return null
        val isEpisode = xml.contains("<episodedetails", ignoreCase = true)
        val title = extractTag(xml, "title")
        val plot = extractTag(xml, "plot") ?: extractTag(xml, "outline")
        val studio = extractTag(xml, "studio") ?: extractTag(xml, "director")
        val season = extractTag(xml, "season")?.toIntOrNull()
        val episode = extractTag(xml, "episode")?.toIntOrNull()
        val year = extractTag(xml, "year")?.toIntOrNull()
        val thumb = extractTag(xml, "thumb")
        val genres = extractAllTags(xml, "genre").joinToString(", ").takeIf { it.isNotBlank() }

        val explicitCategory = extractTag(xml, "lumacine_category")?.let { raw ->
            MediaCategory.entries.firstOrNull { it.name == raw && it != MediaCategory.ALL }
        }
        val category = explicitCategory ?: when {
            isEpisode -> MediaCategory.SERIES
            xml.contains("<movie", ignoreCase = true) -> MediaCategory.MOVIES
            else -> null
        }

        if (title == null && plot == null && studio == null && season == null && episode == null) {
            return null
        }

        return ParsedNfoMetadata(
            title = title,
            category = category,
            synopsis = plot,
            studioOrAuthor = studio,
            seasonNumber = season,
            episodeNumber = episode,
            releaseYear = year,
            genres = genres,
            posterRemoteUrl = thumb,
            source = MetadataSource.NFO,
        )
    }

    private fun extractTag(xml: String, tag: String): String? {
        val regex = Regex("""<$tag(?:\s+[^>]*)?>(.*?)</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val raw = regex.find(xml)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return unescapeXml(raw).takeIf { it.isNotBlank() }
    }

    private fun extractAllTags(xml: String, tag: String): List<String> {
        val regex = Regex("""<$tag(?:\s+[^>]*)?>(.*?)</$tag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.findAll(xml)
            .mapNotNull { unescapeXml(it.groupValues[1].trim()).takeIf { s -> s.isNotBlank() } }
            .distinct()
            .toList()
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun unescapeXml(input: String): String = input
        .replace("&apos;", "'")
        .replace("&quot;", "\"")
        .replace("&gt;", ">")
        .replace("&lt;", "<")
        .replace("&amp;", "&")
}
