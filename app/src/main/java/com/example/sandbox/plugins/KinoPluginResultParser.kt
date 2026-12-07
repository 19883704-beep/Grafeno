package com.example.sandbox.plugins

import android.util.Log
import com.example.data.repository.InstalledKinoPlugin
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object KinoPluginResultParser {
    fun movies(
        plugin: InstalledKinoPlugin,
        result: JsonElement,
        network: KinoPluginNetwork,
    ): List<KinoPluginMovie> {
        val candidates = when (result) {
            is JsonArray -> result
            is JsonObject -> result["items"] as? JsonArray
                ?: (result["rows"] as? JsonArray)?.flatMap { row ->
                    ((row as? JsonObject)?.get("items") as? JsonArray).orEmpty()
                }?.let(::JsonArray)
                ?: throw IllegalArgumentException("La respuesta del plugin no contiene items.")
            else -> throw IllegalArgumentException("El plugin devolvió un catálogo con formato no válido.")
        }
        return candidates.mapNotNull { item ->
            val obj = item as? JsonObject
                ?: throw IllegalArgumentException("Un elemento del catálogo del plugin no es un objeto.")
            val kind = obj.string("kind")?.lowercase() ?: "movie"
            if (kind !in SUPPORTED_VIDEO_KINDS) return@mapNotNull null
            val id = obj.string("id")?.take(200)?.takeIf(String::isNotBlank)
                ?: throw IllegalArgumentException("Una película del plugin no tiene id.")
            val ref = obj.string("ref")?.take(2_000)?.takeIf(String::isNotBlank)
                ?: throw IllegalArgumentException("Una película del plugin no tiene ref.")
            val title = obj.string("title")?.take(300)?.takeIf(String::isNotBlank)
                ?: throw IllegalArgumentException("Una película del plugin no tiene título.")
            val poster = obj.string("poster")?.takeIf { isApprovedUrl(plugin, it, network) }
            val backdrop = obj.string("backdrop")?.takeIf { isApprovedUrl(plugin, it, network) }
            KinoPluginMovie(
                pluginId = plugin.manifest.id,
                id = id,
                ref = ref,
                title = title,
                year = obj.string("year")?.take(12),
                posterUrl = poster,
                backdropUrl = backdrop,
                overview = obj.string("overview")?.take(2_000),
                quality = obj.string("quality")?.take(32),
                genres = obj.stringArray("genres").take(12).map { it.take(50) },
                kind = if (kind == "anime") "series" else kind,
            )
        }.distinctBy(KinoPluginMovie::id)
    }

    fun episodes(
        plugin: InstalledKinoPlugin,
        result: JsonElement,
        network: KinoPluginNetwork,
    ): List<KinoPluginEpisode> {
        val obj = result as? JsonObject
            ?: throw IllegalArgumentException("El plugin no devolvió una lista de episodios válida.")
        val entries = obj["episodes"] as? JsonArray
            ?: throw IllegalArgumentException("La respuesta del plugin no contiene episodios.")
        return entries.mapNotNull { value ->
            val episode = value as? JsonObject
                ?: throw IllegalArgumentException("Un episodio del plugin no es válido.")
            val ref = episode.string("ref")?.take(2_000)?.takeIf(String::isNotBlank)
                ?: throw IllegalArgumentException("Un episodio del plugin no tiene referencia.")
            val season = episode.int("season")
            val number = episode.int("number")
            val title = episode.string("title")?.take(300)?.takeIf(String::isNotBlank)
                ?: buildString {
                    if (season != null) append("Temporada $season · ")
                    if (number != null) append("Episodio $number") else append("Episodio")
                }
            val still = episode.string("still")?.takeIf { isApprovedUrl(plugin, it, network) }
            KinoPluginEpisode(
                id = episode.string("id")?.take(200) ?: ref,
                ref = ref,
                title = title,
                season = season,
                number = number,
                posterUrl = still,
            )
        }.distinctBy(KinoPluginEpisode::id)
    }

    fun stream(
        plugin: InstalledKinoPlugin,
        result: JsonElement,
        network: KinoPluginNetwork,
    ): KinoPluginStream {
        val obj = result as? JsonObject
            ?: throw IllegalArgumentException("El plugin no devolvió un stream válido.")
        val url = obj.string("url")
            ?: throw IllegalArgumentException("El plugin no incluyó una URL de reproducción.")
        network.requireAllowedUrl(url, plugin.approvedHosts)

        val headersObject = obj["headers"] as? JsonObject
        val normalizedHeaderNames = mutableSetOf<String>()
        val headers = headersObject?.map { (name, value) ->
            val text = (value as? JsonPrimitive)?.contentOrNull
                ?: throw IllegalArgumentException("El plugin devolvió un header no válido.")
            require(name.isNotBlank() && name.length <= 128 &&
                name.all { it.isLetterOrDigit() || it in "!#$%&'*+-.^_`|~" }
            ) {
                "El plugin devolvió un nombre de header no válido."
            }
            require(name.lowercase() !in BLOCKED_HEADERS) {
                "El plugin no puede establecer el header '$name'."
            }
            require(normalizedHeaderNames.add(name.lowercase())) {
                "El plugin devolvió headers duplicados."
            }
            require(text.length <= 8 * 1024 && text.none {
                it == '\r' || it == '\n' || (it < ' ' && it != '\t') || it == '\u007f'
            }) {
                "El plugin devolvió un header demasiado largo."
            }
            name to text
        }?.toMap().orEmpty()

        val subtitles = (obj["subtitles"] as? JsonArray).orEmpty().mapNotNull { value ->
            val subtitle = value as? JsonObject ?: return@mapNotNull null
            val subtitleUrl = subtitle.string("url") ?: return@mapNotNull null
            network.requireAllowedUrl(subtitleUrl, plugin.approvedHosts)
            KinoPluginSubtitle(
                language = subtitle.string("lang")?.take(35) ?: "und",
                url = subtitleUrl,
                format = subtitle.string("format")?.takeIf { it == "srt" || it == "vtt" },
                label = subtitle.string("label")?.take(80),
            )
        }.take(8)

        return KinoPluginStream(
            url = url,
            mime = obj.string("mime")?.take(100),
            headers = headers,
            subtitles = subtitles,
        )
    }

    private fun isApprovedUrl(
        plugin: InstalledKinoPlugin,
        value: String,
        network: KinoPluginNetwork,
    ): Boolean = try {
        network.requireAllowedUrl(value, plugin.approvedHosts)
        true
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Omitiendo imagen de host no aprobado para ${plugin.manifest.id}", e)
        false
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.takeIf { it >= 0 }

    private fun JsonObject.stringArray(key: String): List<String> {
        val values = this[key] as? JsonArray ?: return emptyList()
        return values.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    }

    private val BLOCKED_HEADERS = setOf(
        "connection",
        "content-length",
        "host",
        "keep-alive",
        "proxy-authenticate",
        "proxy-authorization",
        "te",
        "trailer",
        "transfer-encoding",
        "upgrade",
    )

    private const val TAG = "KinoPluginResultParser"
    private val SUPPORTED_VIDEO_KINDS = setOf("movie", "series", "anime")
}
