package com.example.sandbox.plugins

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

data class KinoPluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val apiVersion: Int,
    val entry: String,
    val description: String,
    val author: String?,
    val hosts: List<String>,
    val capabilities: Set<String>,
    val settings: List<KinoPluginSetting>,
    val manifestUrl: String,
    val entryUrl: String,
    val rawJson: String,
)

data class KinoPluginSetting(
    val key: String,
    val label: String,
    val type: String,
    val hint: String?,
    val defaultValue: String?,
    val options: List<KinoPluginSettingOption> = emptyList(),
)

data class KinoPluginSettingOption(
    val value: String,
    val label: String,
)

data class KinoPluginListing(
    val id: String,
    val address: String,
    val name: String,
    val description: String,
    val author: String?,
    val iconUrl: String?,
    val version: String?,
    val source: KinoPluginListingSource,
)

enum class KinoPluginListingSource {
    KINO,
    COMMUNITY,
}
data class KinoPluginMovie(
    val pluginId: String,
    val id: String,
    val ref: String,
    val title: String,
    val year: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val quality: String? = null,
    val genres: List<String> = emptyList(),
    val kind: String = "movie",
)

data class KinoPluginEpisode(
    val id: String,
    val ref: String,
    val title: String,
    val season: Int?,
    val number: Int?,
    val posterUrl: String?,
)

data class KinoPluginStream(
    val url: String,
    val mime: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<KinoPluginSubtitle> = emptyList(),
)

data class KinoPluginSubtitle(
    val language: String,
    val url: String,
    val format: String?,
    val label: String?,
)

data class KinoPluginSource(
    val address: String,
    val manifestUrl: String,
)

object KinoPluginManifestParser {
    private const val MAX_MANIFEST_BYTES = 16 * 1024
    private val supportedCapabilities = setOf(
        "search",
        "home",
        "browse",
        "resolve",
        "episodes",
        "download",
    )

    fun parse(
        rawJson: String,
        manifestUrl: String,
        supportedApiVersion: Int = 7,
    ): KinoPluginManifest {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES) {
            "El manifiesto supera el límite de 16 KB."
        }

        val root = try {
            Json.parseToJsonElement(rawJson).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException("El manifiesto no contiene JSON válido.", e)
        }

        val id = root.requiredString("id")
        val name = root.requiredString("name")
        val version = root.requiredString("version")
        val apiVersion = root.int("apiVersion")
        val entry = root.requiredString("entry")
        val description = root.string("description", required = false).orEmpty()
        val author = root.string("author", required = false)
        val hosts = root.stringArray("hosts")
        val capabilities = root.stringArray("capabilities").toSet()
        val settings = root.settings()

        require(id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}"))) {
            "El id del plugin no tiene un formato permitido."
        }
        require(name.length <= 80 && name.isNotBlank()) { "El nombre del plugin no es válido." }
        require(version.matches(Regex("\\d+\\.\\d+\\.\\d+"))) { "La versión del plugin no es válida." }
        require(apiVersion in 1..supportedApiVersion) {
            "Este plugin necesita apiVersion $apiVersion; LumaCine soporta hasta $supportedApiVersion."
        }
        require(entry.isNotBlank() && entry.length <= 200 && !entry.startsWith("/")) {
            "La ruta entry del plugin no es válida."
        }
        require(capabilities.isNotEmpty() && capabilities.all { it in supportedCapabilities }) {
            "El plugin declara capacidades que LumaCine aún no admite para video."
        }
        require("resolve" in capabilities && capabilities.any { it == "search" || it == "home" }) {
            "El plugin debe declarar resolve y search o home."
        }
        require(hosts.isNotEmpty() && hosts.size <= 32) {
            "El manifiesto debe declarar entre 1 y 32 hosts."
        }
        hosts.forEach(::validateHostPattern)
        require(root["browser"] == null || root["browser"] == JsonPrimitive(false)) {
            "Este plugin requiere navegador web oculto, que LumaCine aún no soporta."
        }

        val manifestUri = KinoPluginAddressParser.requirePublicHttpsUri(manifestUrl)
        val entryPath = try {
            java.net.URI(entry)
        } catch (e: Exception) {
            throw IllegalArgumentException("La ruta entry del plugin no es válida.", e)
        }
        require(!entryPath.isAbsolute && entryPath.rawQuery == null && entryPath.rawFragment == null &&
            entryPath.path.split('/').none { it == ".." }
        ) {
            "La ruta entry debe ser relativa al manifiesto y no puede salir de su carpeta."
        }
        val entryUri = manifestUri.resolve(entryPath)
        require(entryUri.scheme == "https" && entryUri.host.equals(manifestUri.host, ignoreCase = true)) {
            "El archivo entry debe estar alojado junto al manifiesto, en el mismo host HTTPS."
        }

        return KinoPluginManifest(
            id = id,
            name = name,
            version = version,
            apiVersion = apiVersion,
            entry = entry,
            description = description.take(300),
            author = author?.takeIf(String::isNotBlank)?.take(100),
            hosts = hosts,
            capabilities = capabilities,
            settings = settings,
            manifestUrl = manifestUri.toString(),
            entryUrl = entryUri.toString(),
            rawJson = rawJson,
        )
    }

    private fun JsonObject.string(key: String, required: Boolean = true): String? {
        val value = this[key]?.jsonPrimitive?.contentOrNull
        if (required) require(!value.isNullOrBlank()) { "Falta el campo obligatorio '$key'." }
        return value
    }

    private fun JsonObject.requiredString(key: String): String =
        string(key) ?: error("Falta el campo obligatorio '$key'.")

    private fun JsonObject.int(key: String): Int {
        val value = (this[key] as? JsonPrimitive)?.intOrNull
        require(value != null) { "El campo '$key' debe ser un número entero." }
        return value
    }

    private fun JsonObject.stringArray(key: String): List<String> {
        val array = this[key] as? JsonArray
        require(array != null) { "El campo '$key' debe ser una lista." }
        val values = array.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        require(values.size == array.size && values.none(String::isBlank)) {
            "El campo '$key' contiene valores no válidos."
        }
        return values
    }

    private fun JsonObject.settings(): List<KinoPluginSetting> {
        val values = this["settings"] as? JsonArray ?: return emptyList()
        require(values.size <= 32) { "El manifiesto declara demasiados ajustes." }
        return values.map { entry ->
            val setting = entry as? JsonObject
                ?: throw IllegalArgumentException("Un ajuste del plugin no es un objeto válido.")
            val key = setting.string("key") ?: ""
            val label = setting.string("label") ?: ""
            val type = setting.string("type") ?: ""
            require(key.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,63}"))) {
                "La clave de un ajuste del plugin no es válida."
            }
            require(label.isNotBlank() && label.length <= 100) {
                "La etiqueta de un ajuste del plugin no es válida."
            }
            require(type in setOf("text", "password", "select")) {
                "LumaCine admite ajustes de texto, contraseña y selección."
            }
            val options = setting.options()
            require(type == "select" || options.isEmpty()) {
                "Las opciones solo se admiten en ajustes de selección."
            }
            require(type != "select" || options.isNotEmpty()) {
                "Un ajuste de selección debe declarar sus opciones."
            }
            val defaultValue = setting.string("default")?.take(500)
            require(defaultValue == null || type != "select" ||
                options.any { it.value == defaultValue }
            ) {
                "El valor predeterminado del ajuste '${key}' no está entre sus opciones."
            }
            KinoPluginSetting(
                key = key,
                label = label,
                type = type,
                hint = setting.string("hint")?.take(200),
                defaultValue = defaultValue,
                options = options,
            )
        }.distinctBy { it.key }.also { parsed ->
            require(parsed.size == values.size) { "El manifiesto repite claves de ajustes." }
        }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.options(): List<KinoPluginSettingOption> {
        val rawValues = this["options"] ?: return emptyList()
        val values = rawValues as? JsonArray
            ?: throw IllegalArgumentException("Las opciones de selección deben ser una lista.")
        require(values.size in 1..100) { "Un ajuste de selección debe tener entre 1 y 100 opciones." }
        return values.map { entry ->
            val option = entry as? JsonObject
                ?: throw IllegalArgumentException("Una opción de selección no es válida.")
            val value = option.string("value")
            val label = option.string("label")
            require(!value.isNullOrBlank() && value.length <= 200 &&
                !label.isNullOrBlank() && label.length <= 100
            ) {
                "Una opción de selección no tiene un valor o etiqueta válidos."
            }
            KinoPluginSettingOption(value, label)
        }.distinctBy(KinoPluginSettingOption::value).also { parsed ->
            require(parsed.size == values.size) { "El ajuste de selección repite opciones." }
        }
    }

    private fun validateHostPattern(value: String) {
        val host = value.removePrefix("*.")
        require(host.length <= 253 && host.contains('.') && !host.endsWith('.')) {
            "El host '$value' no es válido."
        }
        require(!host.equals("localhost", ignoreCase = true) && !host.endsWith(".local", true) &&
            !host.endsWith(".lan", true) && !host.contains(':') &&
            !host.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}"))
        ) {
            "El host '$value' no es público."
        }
        require(host.none { it.isWhitespace() || it == '/' || it == '\\' || it == '@' }) {
            "El host '$value' no es válido."
        }
    }
}
