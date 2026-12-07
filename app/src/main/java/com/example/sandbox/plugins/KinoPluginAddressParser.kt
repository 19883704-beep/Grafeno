package com.example.sandbox.plugins

import java.net.URI

object KinoPluginAddressParser {
    private val repoPattern = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:@([A-Za-z0-9_.-]+))?$")

    fun parse(input: String): KinoPluginSource {
        val value = input.trim()
        require(value.isNotEmpty() && value.length <= 2048) { "Escribe un repositorio o URL de manifiesto." }

        repoPattern.matchEntire(value)?.let { match ->
            val owner = match.groupValues[1]
            val repo = match.groupValues[2]
            val ref = match.groupValues[3].ifBlank { "HEAD" }
            val manifestUrl = "https://raw.githubusercontent.com/$owner/$repo/$ref/kino-plugin.json"
            return KinoPluginSource("$owner/$repo${if (match.groupValues[3].isBlank()) "" else "@$ref"}", manifestUrl)
        }
        val uri = requirePublicHttpsUri(value)
        val path = uri.path.trimEnd('/')
        if (uri.host.equals("github.com", ignoreCase = true)) {
            val segments = path.split('/').filter(String::isNotBlank)
            require(segments.size == 2) {
                "Para GitHub, usa owner/repo o la URL raíz del repositorio."
            }
            val owner = segments[0]
            val repo = segments[1].removeSuffix(".git")
            return parse("$owner/$repo")
        }

        require(path.substringAfterLast('/') == "kino-plugin.json") {
            "La URL debe terminar exactamente en kino-plugin.json."
        }
        val canonical = URI(
            "https",
            null,
            uri.host.lowercase(),
            if (uri.port == 443) -1 else uri.port,
            path,
            null,
            null,
        )
        return KinoPluginSource(
            address = canonical.toString(),
            manifestUrl = canonical.toString(),
        )
    }

    fun requirePublicHttpsUri(value: String): URI {
        val uri = try {
            URI(value)
        } catch (e: Exception) {
            throw IllegalArgumentException("La URL del plugin no es válida.", e)
        }
        require(uri.scheme.equals("https", ignoreCase = true)) { "Solo se aceptan direcciones HTTPS." }
        require(uri.userInfo == null && uri.host != null && uri.port in listOf(-1, 443)) {
            "La URL debe usar un host HTTPS público y el puerto 443."
        }
        val host = uri.host.lowercase()
        require(host != "localhost" && !host.endsWith(".local") && !host.endsWith(".lan")) {
            "No se permiten hosts locales."
        }
        require(!host.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) && !host.contains(':')) {
            "No se permiten direcciones IP directas."
        }
        return uri
    }
}
