package com.example

import com.example.data.repository.InstalledKinoPlugin
import com.example.sandbox.plugins.KinoPluginAddressParser
import com.example.sandbox.plugins.KinoPluginManifestParser
import com.example.sandbox.plugins.KinoPluginNetwork
import com.example.sandbox.plugins.KinoPluginResultParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class KinoPluginAddressParserTest {
    @Test
    fun repositoryAddressUsesRawManifest() {
        val source = KinoPluginAddressParser.parse("owner/repo")

        assertEquals("owner/repo", source.address)
        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/HEAD/kino-plugin.json",
            source.manifestUrl,
        )
    }

    @Test
    fun rejectsNonPublicOrInsecureManifestUrls() {
        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginAddressParser.parse("http://example.org/kino-plugin.json")
        }
        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginAddressParser.parse("https://127.0.0.1/kino-plugin.json")
        }
        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginAddressParser.parse("https://example.org/not-a-plugin.json")
        }
    }

    @Test
    fun manifestParserEnforcesSupportedApiAndRelativeEntry() {
        val manifest = """
            {
              "id": "public-domain",
              "name": "Public Domain",
              "version": "1.0.0",
              "apiVersion": 1,
              "entry": "plugin.js",
              "description": "Películas clásicas",
              "hosts": ["archive.org", "*.archive.org"],
              "capabilities": ["search", "resolve"]
            }
        """.trimIndent()

        val parsed = KinoPluginManifestParser.parse(
            rawJson = manifest,
            manifestUrl = "https://example.org/kino-plugin.json",
        )
        assertEquals("https://example.org/plugin.js", parsed.entryUrl)

        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginManifestParser.parse(
                rawJson = manifest.replace("\"apiVersion\": 1", "\"apiVersion\": 8"),
                manifestUrl = "https://example.org/kino-plugin.json",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginManifestParser.parse(
                rawJson = manifest.replace("\"plugin.js\"", "\"../plugin.js\""),
                manifestUrl = "https://example.org/kino-plugin.json",
            )
        }
    }

    @Test
    fun manifestParserAcceptsFrameXApiSixMovieCapabilitiesAndTextSettings() {
        val manifest = """
            {
              "id": "framextv",
              "name": "FrameXTV",
              "version": "0.1.0",
              "apiVersion": 6,
              "entry": "plugin.js",
              "hosts": ["api.example.org"],
              "capabilities": ["search", "home", "browse", "episodes", "resolve", "download"],
              "settings": [
                {"key":"tmdbKey","label":"Tu llave de TMDB","type":"text","hint":"Opcional"}
              ]
            }
        """.trimIndent()

        val parsed = KinoPluginManifestParser.parse(
            rawJson = manifest,
            manifestUrl = "https://example.org/kino-plugin.json",
        )

        assertEquals(6, parsed.apiVersion)
        assertEquals(setOf("search", "home", "browse", "episodes", "resolve", "download"), parsed.capabilities)
        assertEquals("tmdbKey", parsed.settings.single().key)
        assertEquals("text", parsed.settings.single().type)
        assertEquals("Opcional", parsed.settings.single().hint)
    }

    @Test
    fun manifestParserAcceptsApiSevenAnimeSelectSettings() {
        val manifest = """
            {
              "id": "anime-source",
              "name": "Anime Source",
              "version": "1.0.0",
              "apiVersion": 7,
              "entry": "plugin.js",
              "hosts": ["anime.example.org"],
              "capabilities": ["home", "search", "episodes", "resolve"],
              "settings": [
                {
                  "key": "idioma",
                  "label": "Idioma",
                  "type": "select",
                  "default": "dub",
                  "options": [
                    {"value": "dub", "label": "Latino"},
                    {"value": "sub", "label": "Subtitulado"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = KinoPluginManifestParser.parse(
            rawJson = manifest,
            manifestUrl = "https://anime.example.org/kino-plugin.json",
        )

        assertEquals(7, parsed.apiVersion)
        assertEquals("dub", parsed.settings.single().defaultValue)
        assertEquals(listOf("dub", "sub"), parsed.settings.single().options.map { it.value })
    }

    @Test
    fun manifestParserRejectsSelectSettingsWithoutChoicesOrValidDefault() {
        val manifest = """
            {
              "id": "anime-source",
              "name": "Anime Source",
              "version": "1.0.0",
              "apiVersion": 7,
              "entry": "plugin.js",
              "hosts": ["anime.example.org"],
              "capabilities": ["home", "resolve"],
              "settings": [
                {"key":"language","label":"Language","type":"select","default":"other",
                 "options":[{"value":"dub","label":"Dubbed"}]}
              ]
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginManifestParser.parse(
                rawJson = manifest,
                manifestUrl = "https://anime.example.org/kino-plugin.json",
            )
        }
    }

    @Test
    fun resultParserKeepsAnimeSeriesAndParsesPlayableEpisodes() {
        val manifest = KinoPluginManifestParser.parse(
            rawJson = """
                {
                  "id": "anime-source",
                  "name": "Anime Source",
                  "version": "1.0.0",
                  "apiVersion": 7,
                  "entry": "plugin.js",
                  "hosts": ["anime.example.org"],
                  "capabilities": ["home", "search", "episodes", "resolve"]
                }
            """.trimIndent(),
            manifestUrl = "https://anime.example.org/kino-plugin.json",
        )
        val plugin = InstalledKinoPlugin(
            manifest = manifest,
            address = "owner/repo",
            entryCode = "",
            approvedHosts = setOf("anime.example.org"),
            settings = emptyMap(),
            enabled = true,
            installedAtMs = 0,
        )
        val network = KinoPluginNetwork()
        val videos = KinoPluginResultParser.movies(
            plugin,
            Json.parseToJsonElement(
                """[{"id":"anime-1","ref":"anime-1","title":"Anime","kind":"series"}]""",
            ),
            network,
        )

        assertEquals(1, videos.size)
        assertEquals("series", videos.single().kind)

        val episodes = KinoPluginResultParser.episodes(
            plugin,
            Json.parseToJsonElement(
                """{"episodes":[{"season":1,"number":2,"ref":"anime-1/2"}]}""",
            ),
            network,
        )
        assertEquals("anime-1/2", episodes.single().ref)
        assertEquals("Temporada 1 · Episodio 2", episodes.single().title)
    }

    @Test
    fun manifestParserRejectsPluginsRequiringTheHiddenBrowser() {
        val manifest = """
            {
              "id": "browser-plugin",
              "name": "Browser Plugin",
              "version": "1.0.0",
              "apiVersion": 6,
              "entry": "plugin.js",
              "hosts": ["example.org"],
              "capabilities": ["search", "resolve"],
              "browser": true
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginManifestParser.parse(
                rawJson = manifest,
                manifestUrl = "https://example.org/kino-plugin.json",
            )
        }
    }

    @Test
    fun streamParserRestrictsHostsAndTransportHeaders() {
        val manifest = KinoPluginManifestParser.parse(
            rawJson = """
                {
                  "id": "public-domain",
                  "name": "Public Domain",
                  "version": "1.0.0",
                  "apiVersion": 1,
                  "entry": "plugin.js",
                  "hosts": ["video.example.org"],
                  "capabilities": ["home", "resolve"]
                }
            """.trimIndent(),
            manifestUrl = "https://example.org/kino-plugin.json",
        )
        val plugin = InstalledKinoPlugin(
            manifest = manifest,
            address = "owner/repo",
            entryCode = "",
            approvedHosts = setOf("video.example.org"),
            settings = emptyMap(),
            enabled = true,
            installedAtMs = 0,
        )
        val network = KinoPluginNetwork()

        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginResultParser.stream(
                plugin,
                Json.parseToJsonElement("""{"url":"https://unapproved.example.org/movie.mp4"}"""),
                network,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            KinoPluginResultParser.stream(
                plugin,
                Json.parseToJsonElement(
                    """{"url":"https://video.example.org/movie.mp4","headers":{"Host":"other.example.org"}}""",
                ),
                network,
            )
        }
    }
}
