package com.example

import com.example.core.model.AppBackdropMode
import com.example.core.model.BufferProfile
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.MotionProfile
import com.example.core.model.PlayerOrientationMode
import com.example.core.model.UserPlayerSettings
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxStatus
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.FormatUtils
import com.example.ui.theme.CrimsonLight
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletLight
import com.example.ui.theme.GlacialCyanLight
import com.example.ui.theme.NetflixRed
import com.example.ui.theme.resolveAccentColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SandboxSupervisorTest {

    @Test
    fun `isolated failure does not degrade sibling sandboxes`() = runTest {
        val supervisor = SandboxSupervisor()

        val failedResult = supervisor.runIsolated(
            sandboxId = SandboxId.THUMBNAIL,
            dispatcher = Dispatchers.Unconfined,
            fallbackMessage = "Corrupt frame",
        ) {
            error("Corrupt MKV header")
        }

        assertTrue(failedResult is SandboxResult.IsolatedFailure)
        val diagnostics = supervisor.diagnostics.value
        assertEquals(SandboxStatus.DEGRADED, diagnostics[SandboxId.THUMBNAIL]?.status)
        assertEquals(SandboxStatus.HEALTHY, diagnostics[SandboxId.PLAYER]?.status)
        assertEquals(SandboxStatus.HEALTHY, diagnostics[SandboxId.STORAGE]?.status)
    }

    @Test
    fun `formatUtils formats duration watch time and extracts series title`() {
        assertEquals("1:05:09", FormatUtils.formatDuration(3909_000L))
        assertEquals("04:30", FormatUtils.formatDuration(270_000L))
        assertEquals("1 h 5 min", FormatUtils.formatWatchTimeHuman(3_900_000L))
        assertEquals("Blade Runner 2049 4K", FormatUtils.cleanTitle("Blade.Runner_2049.4K.mkv"))
        assertEquals("Frieren", FormatUtils.extractSeriesBaseTitle("Frieren S01E08 1080p HEVC"))
        assertEquals("Dandadan", FormatUtils.extractSeriesBaseTitle("Dandadan Ep 04 [Sub Esp]"))
        assertEquals("Naruto Shippuden", FormatUtils.extractSeriesBaseTitle("Naruto Shippuden 045"))
        assertEquals("One Piece", FormatUtils.extractSeriesBaseTitle("One Piece 1085"))
        assertEquals("Blade Runner 2049", FormatUtils.extractSeriesBaseTitle("Blade Runner 2049"))
        assertTrue(FormatUtils.isGenericOrSeasonFolder("Temporada 1"))
    }

    @Test
    fun `settings profiles maintain valid buffer invariants and accent resolution`() {
        val defaults = UserPlayerSettings()
        assertEquals(AppBackdropMode.DYNAMIC_OBSIDIAN, defaults.backdropMode)
        assertEquals(MotionProfile.FLUID_120HZ, defaults.motionProfile)
        assertEquals(PlayerOrientationMode.LANDSCAPE_LOCK, defaults.orientationMode)
        assertEquals(10, defaults.seekStepSeconds)

        BufferProfile.entries.forEach { profile ->
            assertTrue(profile.startPlayMs < profile.minBufferMs)
            assertTrue(profile.minBufferMs < profile.maxBufferMs)
        }

        assertEquals(NetflixRed, resolveAccentColor(GlobalAccentPreset.NETFLIX_CRIMSON, isLight = false))
        assertEquals(ElectricViolet, resolveAccentColor(GlobalAccentPreset.ELECTRIC_VIOLET, isLight = false))
        assertEquals(GlacialCyanLight, resolveAccentColor(GlobalAccentPreset.GLACIAL_CYAN, isLight = true))
        assertEquals(CrimsonLight, resolveAccentColor(GlobalAccentPreset.NETFLIX_CRIMSON, isLight = true))
        assertEquals(ElectricVioletLight, resolveAccentColor(GlobalAccentPreset.ELECTRIC_VIOLET, isLight = true))
        assertTrue(AppBackdropMode.PEARL_LIGHT.isLight)
    }

    @Test
    fun `mediaClassifier automatically separates movies series and anime`() {
        val animeByNameAndAss = com.example.core.util.MediaClassifier.classify(
            title = "Frieren S01E08",
            fileName = "[SubsPlease] Sousou no Frieren - 08 (1080p) [10bit].mkv",
            folderName = "Descargas",
            durationMs = 1_440_000L,
            sidecarSubtitleMime = androidx.media3.common.MimeTypes.TEXT_SSA,
        )
        assertEquals(com.example.core.model.MediaCategory.ANIME, animeByNameAndAss)

        val animeByJapaneseAudio = com.example.core.util.MediaClassifier.refineFromPlaybackTracks(
            title = "Episodio 12",
            fileName = "Capitulo 12.mkv",
            folderName = "Temporada 1",
            durationMs = 1_420_000L,
            sidecarSubtitleMime = null,
            sidecarSubtitleUri = null,
            audioLanguages = listOf("jpn"),
            subtitleFormats = listOf("text/x-ssa"),
        )
        assertEquals(com.example.core.model.MediaCategory.ANIME, animeByJapaneseAudio)

        val series = com.example.core.util.MediaClassifier.classify(
            title = "Severance S02E03",
            fileName = "Severance.S02E03.1080p.WEB.mkv",
            folderName = "Series",
            durationMs = 2_900_000L,
            audioLanguages = listOf("en", "es"),
        )
        assertEquals(com.example.core.model.MediaCategory.SERIES, series)

        val movie = com.example.core.util.MediaClassifier.classify(
            title = "Dune Part Two",
            fileName = "Dune.Part.Two.2024.4K.HDR.mkv",
            folderName = "Peliculas",
            durationMs = 9_960_000L,
            audioLanguages = listOf("en", "es"),
        )
        assertEquals(com.example.core.model.MediaCategory.MOVIES, movie)
    }

    @Test
    fun `nfoMetadataCodec roundtrips anime and movie xml with xml escaping`() {
        val draft = com.example.core.model.VideoMetadataDraft(
            videoUri = "file:///Frieren_E08.mkv",
            title = "Frieren & Beyond <Test>",
            category = com.example.core.model.MediaCategory.ANIME,
            synopsis = "Maga elfa viaja al norte.",
            studioOrAuthor = "Madhouse",
            seasonNumber = 1,
            episodeNumber = 8,
            releaseYear = 2023,
            genres = "Fantasía, Aventura",
            posterRemoteUrl = "https://example.com/poster.jpg",
            customFileName = "Frieren_E08.mkv",
            source = com.example.core.model.MetadataSource.ANILIST,
            confidence = 0.92f,
        )
        val xml = com.example.sandbox.storage.NfoMetadataCodec.serialize(draft)
        val parsed = com.example.sandbox.storage.NfoMetadataCodec.parse(xml)!!
        assertEquals("Frieren & Beyond <Test>", parsed.title)
        assertEquals(com.example.core.model.MediaCategory.ANIME, parsed.category)
        assertEquals("Madhouse", parsed.studioOrAuthor)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(8, parsed.episodeNumber)
        assertEquals(2023, parsed.releaseYear)
        assertEquals("Fantasía, Aventura", parsed.genres)
        assertEquals("https://example.com/poster.jpg", parsed.posterRemoteUrl)
    }

    @Test
    fun `catalogGrouper merges multi-episode anime and keeps movies independent`() {
        val baseVideo = com.example.core.model.VideoItem(
            uri = "file:///ep1.mkv",
            folderUri = "content://anime",
            folderName = "Jujutsu Kaisen",
            title = "Cap 01",
            fileName = "Cap 01.mkv",
            containerFormat = "MKV",
            durationMs = 1_440_000L,
            sizeBytes = 350_000_000L,
            width = 1920,
            height = 1080,
            thumbnailPath = null,
            accentColorArgb = 0xFF0E293BL,
            sidecarSubtitleUri = null,
            sidecarSubtitleMime = null,
            lastPositionMs = 0L,
            lastPlayedAt = 0L,
            dateAddedMs = 1_700_000_000_000L,
            isPinnedDirectPick = false,
            detectedCategory = com.example.core.model.MediaCategory.ANIME,
            seasonNumber = 1,
            episodeNumber = 1,
        )
        val ep2 = baseVideo.copy(
            uri = "file:///ep2.mkv",
            title = "Cap 02",
            fileName = "Cap 02.mkv",
            episodeNumber = 2,
            lastPositionMs = 520_000L,
            lastPlayedAt = 1_700_000_500_000L,
            studioOrAuthor = "MAPPA",
            synopsis = "Hechiceros y maldiciones.",
            genres = "Acción, Fantasía",
            identificationConfidence = 0.9f,
        )
        val movie = baseVideo.copy(
            uri = "file:///dune2.mkv",
            folderName = "Peliculas",
            title = "Dune Part Two",
            fileName = "Dune.Part.Two.2024.mkv",
            durationMs = 9_900_000L,
            detectedCategory = com.example.core.model.MediaCategory.MOVIES,
            seasonNumber = null,
            episodeNumber = null,
            studioOrAuthor = "Denis Villeneuve",
        )

        val catalog = com.example.core.util.CatalogGrouper.buildCatalogTitles(listOf(ep2, baseVideo, movie))
        assertEquals(2, catalog.size)

        val animeGroup = catalog.first { it.category == com.example.core.model.MediaCategory.ANIME }
        assertEquals("Jujutsu Kaisen", animeGroup.displayTitle)
        assertEquals(2, animeGroup.episodes.size)
        assertEquals(1, animeGroup.episodes.first().episodeNumber)
        assertEquals("MAPPA", animeGroup.studioOrAuthor)
        assertEquals("file:///ep2.mkv", animeGroup.primaryPlayableVideo.uri)
    }

    @Test
    fun `catalogGrouper consolidates named episodes and deduplicates continue watching without leaking chapters`() {
        val frierenEp1 = com.example.core.model.VideoItem(
            uri = "file:///frieren_1.mkv",
            folderUri = "content://anime",
            folderName = "Frieren",
            title = "Frieren - El final del viaje",
            fileName = "Frieren - El final del viaje.mkv",
            containerFormat = "MKV",
            durationMs = 1_440_000L,
            sizeBytes = 350_000_000L,
            width = 1920,
            height = 1080,
            thumbnailPath = null,
            accentColorArgb = 0xFF0E293BL,
            sidecarSubtitleUri = null,
            sidecarSubtitleMime = null,
            lastPositionMs = 400_000L,
            lastPlayedAt = 1_700_000_100_000L,
            dateAddedMs = 1_700_000_000_000L,
            isPinnedDirectPick = false,
            detectedCategory = com.example.core.model.MediaCategory.ANIME,
            seasonNumber = 1,
            episodeNumber = 1,
        )
        val frierenEp2 = frierenEp1.copy(
            uri = "file:///frieren_2.mkv",
            title = "Frieren - Camino al norte",
            fileName = "Frieren - Camino al norte.mkv",
            episodeNumber = 2,
            lastPositionMs = 600_000L,
            lastPlayedAt = 1_700_000_900_000L,
        )
        val naruto45 = frierenEp1.copy(
            uri = "file:///naruto_45.mkv",
            folderName = "Descargas",
            title = "Naruto Shippuden 045",
            fileName = "Naruto Shippuden 045.mkv",
            seasonNumber = null,
            episodeNumber = 45,
            lastPositionMs = 0L,
            lastPlayedAt = 0L,
        )
        val naruto46 = naruto45.copy(
            uri = "file:///naruto_46.mkv",
            title = "Naruto Shippuden 046",
            fileName = "Naruto Shippuden 046.mkv",
            episodeNumber = 46,
        )

        val all = listOf(frierenEp1, frierenEp2, naruto45, naruto46)
        val catalog = com.example.core.util.CatalogGrouper.buildCatalogTitles(all)
        assertEquals(2, catalog.size)

        val frierenGroup = catalog.first { it.displayTitle == "Frieren" }
        assertEquals(2, frierenGroup.episodes.size)

        val narutoGroup = catalog.first { it.displayTitle == "Naruto Shippuden" }
        assertEquals(2, narutoGroup.episodes.size)

        val seriesGroups = com.example.core.util.CatalogGrouper.buildSeriesGroups(all)
        assertEquals(2, seriesGroups.size)

        val continueWatching = com.example.core.util.CatalogGrouper.buildContinueWatching(catalog)
        assertEquals(1, continueWatching.size)
        assertEquals("Frieren", continueWatching.first().catalogTitle.displayTitle)
        assertEquals("file:///frieren_2.mkv", continueWatching.first().activeVideo.uri)

        val featuredAll = com.example.core.util.CatalogGrouper.selectFeaturedTitle(
            catalogTitles = catalog,
            categoryFilter = com.example.core.model.MediaCategory.ALL,
        )
        assertEquals("Frieren", featuredAll?.displayTitle)
    }
}
