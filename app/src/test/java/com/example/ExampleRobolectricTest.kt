package com.example

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.AppBackdropMode
import com.example.core.model.DailyWatchStat
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.LiveWatchSession
import com.example.core.model.MediaCategory
import com.example.core.model.StatsPeriod
import com.example.core.model.TimeOfDaySlot
import com.example.core.model.TimeSlotStat
import com.example.core.model.TitleWatchStat
import com.example.core.model.UserPlayerSettings
import com.example.core.model.WatchStatistics
import com.example.ui.components.DynamicAmbientBackdrop
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.library.StatsDashboardScreen
import com.example.ui.theme.CrimsonLight
import com.example.ui.theme.InkDarkPrimary
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaCineTheme
import com.example.ui.theme.NetflixRed
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("LumaCine", appName)
  }

  @Test
  fun `lumaCineTheme provides LocalLumaVisualConfig and renders DynamicAmbientBackdrop`() {
    val customSettings = UserPlayerSettings(
      backdropMode = AppBackdropMode.AMOLED_PURE,
      accentPreset = GlobalAccentPreset.NETFLIX_CRIMSON,
    )
    composeTestRule.setContent {
      LumaCineTheme(settings = customSettings) {
        val visual = LocalLumaVisualConfig.current
        DynamicAmbientBackdrop(
          accentColor = visual.accentColor,
          blurIntensity = customSettings.glassBlurIntensity,
        )
        Text(
          text = if (visual.accentColor == NetflixRed) "accent_ok" else "accent_mismatch",
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("accent_ok").assertExists()
  }

  @Test
  fun `pearlLight mode adapts accent ink and glass surface without conflict`() {
    val lightSettings = UserPlayerSettings(
      backdropMode = AppBackdropMode.PEARL_LIGHT,
      accentPreset = GlobalAccentPreset.NETFLIX_CRIMSON,
      glassCardOpacity = 0.25f,
    )
    composeTestRule.setContent {
      LumaCineTheme(settings = lightSettings) {
        val visual = LocalLumaVisualConfig.current
        DynamicAmbientBackdrop(
          accentColor = visual.accentColor,
          blurIntensity = lightSettings.glassBlurIntensity,
        )
        FrostedGlassSurface {
          val ok = visual.isLight &&
            visual.accentColor == CrimsonLight &&
            visual.inkPrimary == InkDarkPrimary
          Text(text = if (ok) "light_mode_ok" else "light_mode_fail")
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("light_mode_ok").assertExists()
  }

  @Test
  fun `pearlLight frosted glass renders cleanly across min and max card opacity and preserves active preset across all modes`() {
    AppBackdropMode.entries.forEach { mode ->
      listOf(0.25f, 0.50f, 0.65f, 0.90f).forEach { opacity ->
        val settings = UserPlayerSettings(
          backdropMode = mode,
          activeVisualPreset = com.example.core.model.VisualThemePreset.CRYSTAL_LIQUID,
          glassCardOpacity = opacity,
        )
        val resolved = com.example.core.model.SettingsPolicyResolver.resolve(settings)
        assertEquals(
          com.example.core.model.VisualThemePreset.CRYSTAL_LIQUID,
          resolved.effective.activeVisualPreset,
        )
        assertEquals(opacity, resolved.effective.glassCardOpacity, 0.001f)
      }
    }

    composeTestRule.setContent {
      LumaCineTheme(
        settings = UserPlayerSettings(
          backdropMode = AppBackdropMode.PEARL_LIGHT,
          glassCardOpacity = 0.90f,
          glassBorderOpacity = 0.22f,
        ),
      ) {
        FrostedGlassSurface {
          Text("pearl_max_opacity_ok")
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("pearl_max_opacity_ok").assertExists()
  }

  @Test
  fun `mainActivity launches and renders library navigation without composition errors`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()
    assertEquals("LumaCine", activity.getString(R.string.app_name))
    controller.pause().stop().destroy()
  }

  @Test
  fun `statsDashboardScreen renders live session, categories, and switches periods cleanly in light mode`() {
    val sampleStats = WatchStatistics(
      period = StatsPeriod.WEEK,
      totalWatchTimeMs = 7_200_000L,
      todayWatchTimeMs = 1_800_000L,
      dailyGoalMinutes = 60,
      currentStreakDays = 4,
      bestStreakDays = 9,
      moviesWatchTimeMs = 3_600_000L,
      seriesWatchTimeMs = 1_800_000L,
      animeWatchTimeMs = 1_800_000L,
      moviesCompletedCount = 1,
      seriesCompletedCount = 2,
      animeCompletedCount = 4,
      completedTitlesCount = 7,
      watchedTitlesCount = 10,
      totalLibraryTitlesCount = 12,
      weightedAverageSpeed = 1.25f,
      dailyBreakdown = listOf(
        DailyWatchStat("2026-12-06", "Hoy", moviesMs = 900_000L, seriesMs = 450_000L, animeMs = 450_000L),
      ),
      timeOfDayBreakdown = listOf(
        TimeSlotStat(TimeOfDaySlot.NIGHT, 5_400_000L),
      ),
      peakTimeSlot = TimeOfDaySlot.NIGHT,
      topTitles = listOf(
        TitleWatchStat(
          videoUri = "file:///frieren.mkv",
          title = "Frieren Ep 08",
          category = MediaCategory.ANIME,
          watchedMs = 1_800_000L,
          progressFraction = 0.95f,
          isCompleted = true,
        ),
      ),
      liveSession = LiveWatchSession(
        videoUri = "file:///frieren.mkv",
        title = "Frieren Ep 08",
        category = MediaCategory.ANIME,
        speed = 1.25f,
        sessionWatchedMs = 420_000L,
        isActivelyPlaying = true,
        updatedAtMs = System.currentTimeMillis(),
      ),
    )

    var selectedPeriod by mutableStateOf(StatsPeriod.WEEK)
    composeTestRule.setContent {
      LumaCineTheme(
        settings = UserPlayerSettings(backdropMode = AppBackdropMode.PEARL_LIGHT),
      ) {
        StatsDashboardScreen(
          stats = sampleStats.copy(period = selectedPeriod),
          selectedPeriod = selectedPeriod,
          onSelectPeriod = { selectedPeriod = it },
          onUpdateDailyGoalMinutes = {},
          onOpenPlayer = {},
          bottomPadding = 24.dp,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("stats_live_session_card").assertExists()
    composeTestRule.onNodeWithTag("stats_period_today").performClick()
    composeTestRule.waitForIdle()
    assertEquals(StatsPeriod.TODAY, selectedPeriod)
    composeTestRule.onNodeWithTag("stats_list").performScrollToNode(hasTestTag("stats_category_anime"))
    composeTestRule.onNodeWithTag("stats_category_anime").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `metadataOrchestrator detects incoherent filenames and safFileManager sanitizes names`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val supervisor = com.example.core.sandbox.SandboxSupervisor()
    val safManager = com.example.sandbox.storage.SafFileManagerSandbox(context, supervisor)
    val orchestrator = com.example.sandbox.metadata.MetadataAgentOrchestrator(
      context = context,
      openCatalog = com.example.sandbox.metadata.OpenCatalogClient(),
      geminiClient = com.example.sandbox.metadata.GeminiRestClient(supervisor),
      supervisor = supervisor,
    )

    val incoherent = orchestrator.extractFilenameHints(
      fileName = "VID_20250101_WA0012.mp4",
      title = "VID_20250101_WA0012",
      folderName = "WhatsApp Video",
    )
    assertEquals(true, incoherent.isIncoherent)

    val clean = orchestrator.extractFilenameHints(
      fileName = "Severance.S02E03.1080p.mkv",
      title = "Severance S02E03",
      folderName = "Series",
    )
    assertEquals(false, clean.isIncoherent)
    assertEquals(2, clean.seasonNumber)
    assertEquals(3, clean.episodeNumber)

    val sanitized = safManager.sanitizeFileName("Dandadan / Ep: 04*?", "raw_clip.mkv")
    assertEquals("Dandadan Ep 04.mkv", sanitized)
  }

  @Test
  fun `openCatalogClient and geminiRestClient parse structured responses accurately`() {
    val openCatalog = com.example.sandbox.metadata.OpenCatalogClient()
    val aniListJson = """
        {
          "data": {
            "Media": {
              "title": { "english": "Frieren: Beyond Journey's End", "romaji": "Sousou no Frieren" },
              "description": "<b>Fantasy</b> journey<br/>with friends.",
              "seasonYear": 2023,
              "genres": ["Adventure", "Fantasy"],
              "coverImage": { "extraLarge": "https://img.anilist.co/frieren.jpg" },
              "studios": { "nodes": [{ "name": "Madhouse" }] }
            }
          }
        }
    """.trimIndent()
    val animeDraft = openCatalog.parseAniListResponse(
      body = aniListJson,
      videoUri = "file:///frieren.mkv",
      season = 1,
      episode = 8,
      originalFileName = "frieren_08.mkv",
    )!!
    assertEquals(MediaCategory.ANIME, animeDraft.category)
    assertEquals("Madhouse", animeDraft.studioOrAuthor)
    assertEquals("https://img.anilist.co/frieren.jpg", animeDraft.posterRemoteUrl)
    assertEquals(8, animeDraft.episodeNumber)

    val itunesJson = """
        {
          "results": [
            {
              "trackName": "Dune: Part Two",
              "artistName": "Denis Villeneuve",
              "longDescription": "Paul Atreides unites with Chani.",
              "releaseDate": "2024-03-01T08:00:00Z",
              "primaryGenreName": "Sci-Fi & Fantasy",
              "artworkUrl100": "https://is1.mzstatic.com/image/thumb/100x100bb.jpg"
            }
          ]
        }
    """.trimIndent()
    val movieDraft = openCatalog.parseItunesMovieResponse(
      body = itunesJson,
      videoUri = "file:///dune2.mkv",
      yearHint = 2024,
      originalFileName = "dune2.mkv",
    )!!
    assertEquals("Dune: Part Two", movieDraft.title)
    assertEquals(2024, movieDraft.releaseYear)
    assertEquals("https://is1.mzstatic.com/image/thumb/600x600bb.jpg", movieDraft.posterRemoteUrl)

    val geminiClient = com.example.sandbox.metadata.GeminiRestClient(com.example.core.sandbox.SandboxSupervisor())
    val geminiJson = """
        ```json
        {
          "title": "Dandadan",
          "category": "ANIME",
          "seasonNumber": 1,
          "episodeNumber": 4,
          "studioOrAuthor": "Science SARU",
          "releaseYear": 2024,
          "genres": "Acción, Sobrenatural",
          "synopsis": "Momo y Okarun enfrentan espíritus y aliens.",
          "searchQueryForCatalog": "Dandadan",
          "confidence": 0.91
        }
        ```
    """.trimIndent()
    val parsedAi = geminiClient.parseIdentificationJson(geminiJson)!!
    assertEquals("Dandadan", parsedAi.title)
    assertEquals(MediaCategory.ANIME, parsedAi.category)
    assertEquals("Science SARU", parsedAi.studioOrAuthor)
    assertEquals(4, parsedAi.episodeNumber)
  }

  @Test
  fun `settingsMetadataContent saves gemini api key cleanly`() {
    var savedKey = ""

    composeTestRule.setContent {
      LumaCineTheme {
        androidx.compose.foundation.layout.Column(
          modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState()),
        ) {
          com.example.ui.library.SettingsMetadataContent(
            settings = UserPlayerSettings(),
            isTestingGemini = false,
            geminiTestStatus = null,
            isBatchIdentifying = false,
            batchIdentifyStatus = null,
            onBack = {},
            onSaveApiKey = { savedKey = it },
            onClearApiKey = {},
            onTestConnection = { _, _ -> },
            onSelectModelId = {},
            onSelectAiMode = {},
            onToggleVisualFallback = {},
            onToggleAniList = {},
            onToggleTvMaze = {},
            onToggleOpenMovie = {},
            onToggleSyncNfo = {},
            onBatchIdentify = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("gemini_api_key_input").performScrollTo()
    composeTestRule.onNodeWithTag("gemini_api_key_input").performTextInput("AIzaTestKey12345")
    composeTestRule.onNodeWithTag("gemini_save_key_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("AIzaTestKey12345", savedKey)
  }

  @Test
  fun `metadataEditorContent edits category and saves metadata draft`() {
    var savedDraft: com.example.core.model.VideoMetadataDraft? = null

    val sampleVideo = com.example.core.model.VideoItem(
      uri = "file:///video.mkv",
      folderUri = "demo://bundled",
      folderName = "Demo",
      title = "Video 01",
      fileName = "VID_20250101.mkv",
      containerFormat = "MKV",
      durationMs = 1_440_000L,
      sizeBytes = 500_000_000L,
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
    )

    composeTestRule.setContent {
      LumaCineTheme {
        com.example.ui.library.MetadataEditorContent(
          video = sampleVideo,
          settings = UserPlayerSettings(),
          hasSafWriteAccess = true,
          lookupState = com.example.core.model.MetadataLookupState.Idle,
          onDismiss = {},
          onLookup = {},
          onResetLookup = {},
          onSave = { savedDraft = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("metadata_category_anime").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("metadata_save_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(MediaCategory.ANIME, savedDraft?.category)
  }

  @Test
  fun `titleDetailOverlay renders netflix-style metadata switches seasons and plays chosen episode`() {
    var playedUri = ""
    val s1Ep1 = com.example.core.model.VideoItem(
      uri = "file:///frieren_s1e1.mkv",
      folderUri = "content://anime",
      folderName = "Frieren",
      title = "Frieren - El final del viaje",
      fileName = "Frieren_S01E01.mkv",
      containerFormat = "MKV",
      durationMs = 1_440_000L,
      sizeBytes = 400_000_000L,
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
      detectedCategory = MediaCategory.ANIME,
      seasonNumber = 1,
      episodeNumber = 1,
    )
    val s2Ep1 = s1Ep1.copy(
      uri = "file:///frieren_s2e1.mkv",
      title = "Frieren - Camino al norte",
      fileName = "Frieren_S02E01.mkv",
      seasonNumber = 2,
      episodeNumber = 1,
    )
    val catalogTitle = com.example.core.model.CatalogTitle(
      groupKey = "series_frieren",
      displayTitle = "Frieren",
      category = MediaCategory.ANIME,
      episodes = listOf(s1Ep1, s2Ep1),
      synopsis = "La maga elfa inicia un viaje para comprender a los humanos.",
      studioOrAuthor = "Madhouse",
      genres = "Aventura, Fantasía",
      releaseYear = 2023,
      accentColorArgb = 0xFF0E293BL,
      totalDurationMs = 2_880_000L,
      overallProgress = 0.25f,
      lastActivityMs = 1_700_000_000_000L,
    )

    composeTestRule.setContent {
      LumaCineTheme {
        com.example.ui.library.TitleDetailOverlay(
          title = catalogTitle,
          onClose = {},
          onPlayVideo = { playedUri = it },
          onEditVideo = {},
          onAutoIdentifyVideo = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("detail_title_text").assertExists()
    composeTestRule.onNodeWithTag("title_detail_list").performScrollToNode(hasText("Madhouse"))
    composeTestRule.onNodeWithText("Madhouse").assertExists()
    composeTestRule.onNodeWithTag("title_detail_list").performScrollToNode(hasTestTag("detail_season_pill_2"))
    composeTestRule.onNodeWithTag("detail_season_pill_2").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("title_detail_list").performScrollToNode(hasTestTag("detail_episode_row"))
    composeTestRule.onNodeWithTag("detail_episode_row").performClick()
    composeTestRule.waitForIdle()
    assertEquals("file:///frieren_s2e1.mkv", playedUri)
  }

  @Test
  @Config(qualifiers = "w411dp-h915dp")
  fun `netflixHomeFeed renders hero billboard, category rails, and instant search cleanly in light mode`() {
    var playedUri = ""
    var openedInfoKey = ""
    var searchActive by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var categoryFilter by mutableStateOf(MediaCategory.ALL)

    val animeEp1 = com.example.core.model.VideoItem(
      uri = "file:///dandadan_1.mkv",
      folderUri = "content://anime",
      folderName = "Dandadan",
      title = "Dandadan Ep 01",
      fileName = "Dandadan_01.mkv",
      containerFormat = "MKV",
      durationMs = 1_440_000L,
      sizeBytes = 300_000_000L,
      width = 1920,
      height = 1080,
      thumbnailPath = null,
      accentColorArgb = 0xFF0E293BL,
      sidecarSubtitleUri = null,
      sidecarSubtitleMime = null,
      lastPositionMs = 450_000L,
      lastPlayedAt = 1_700_000_500_000L,
      dateAddedMs = 1_700_000_000_000L,
      isPinnedDirectPick = false,
      detectedCategory = MediaCategory.ANIME,
      synopsis = "Momo y Okarun enfrentan fenómenos paranormales.",
      studioOrAuthor = "Science SARU",
      seasonNumber = 1,
      episodeNumber = 1,
      releaseYear = 2024,
    )
    val movieItem = animeEp1.copy(
      uri = "file:///dune2.mkv",
      folderName = "Peliculas",
      title = "Dune: Part Two",
      fileName = "Dune_2024.mkv",
      durationMs = 9_900_000L,
      lastPositionMs = 0L,
      lastPlayedAt = 0L,
      detectedCategory = MediaCategory.MOVIES,
      synopsis = "Paul Atreides se une a Chani.",
      studioOrAuthor = "Denis Villeneuve",
      seasonNumber = null,
      episodeNumber = null,
    )

    val catalog = com.example.core.util.CatalogGrouper.buildCatalogTitles(listOf(animeEp1, movieItem))
    val continueList = com.example.core.util.CatalogGrouper.buildContinueWatching(catalog)

    composeTestRule.setContent {
      LumaCineTheme(
        settings = UserPlayerSettings(backdropMode = AppBackdropMode.PEARL_LIGHT),
      ) {
        val uiState = com.example.ui.library.LibraryUiState(
          homeCategoryFilter = categoryFilter,
          homeSearchQuery = searchQuery,
          isHomeSearchActive = searchActive,
          allVideos = listOf(animeEp1, movieItem),
          catalogTitles = catalog,
          continueWatching = continueList,
        )
        com.example.ui.library.NetflixHomeFeed(
          state = uiState,
          columns = 2,
          bottomPadding = 24.dp,
          onSelectCategory = { categoryFilter = it },
          onToggleSearch = { searchActive = !searchActive },
          onSearchQueryChange = { searchQuery = it },
          onClearSearch = {
            searchQuery = ""
            searchActive = false
          },
          onOpenTitleDetail = { openedInfoKey = it.groupKey },
          onPlayVideo = { playedUri = it },
          onEditMetadata = {},
          onAddFolder = {},
          onPickVideos = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("netflix_hero_billboard").assertExists()
    composeTestRule.onNodeWithTag("hero_play_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("file:///dandadan_1.mkv", playedUri)

    composeTestRule.onNodeWithTag("hero_info_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("series_dandadan", openedInfoKey)

    composeTestRule.onNodeWithTag("home_search_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_search_input").performTextInput("Dune")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Resultados (1)").assertExists()
  }

  @Test
  @Config(qualifiers = "w411dp-h915dp")
  fun `netflixHomeTopBar morphs search horizontally hiding categories and restores them on close`() {
    var selectedCategory by mutableStateOf(MediaCategory.ALL)
    var isSearchExpanded by mutableStateOf(false)
    var query by mutableStateOf("")

    composeTestRule.setContent {
      LumaCineTheme {
        com.example.ui.library.NetflixHomeTopBar(
          selectedCategory = selectedCategory,
          isSearchExpanded = isSearchExpanded,
          searchQuery = query,
          onSelectCategory = { selectedCategory = it },
          onToggleSearch = {
            isSearchExpanded = !isSearchExpanded
            if (!isSearchExpanded) query = ""
          },
          onSearchQueryChange = { query = it },
          onClearSearch = {
            query = ""
            isSearchExpanded = false
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_filter_anime").performClick()
    composeTestRule.waitForIdle()
    assertEquals(MediaCategory.ANIME, selectedCategory)

    composeTestRule.onNodeWithTag("home_search_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_filter_all").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_search_input").performTextInput("Frieren")
    composeTestRule.waitForIdle()
    assertEquals("Frieren", query)

    composeTestRule.onNodeWithTag("home_search_clear").performClick()
    composeTestRule.waitForIdle()
    assertEquals("", query)

    composeTestRule.onNodeWithTag("home_search_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_filter_all").assertExists()
  }

  @Test
  fun `settingsMetadataContent disables online catalogs and auto identify when offline mode is active`() {
    val offlineResolved = com.example.core.model.SettingsPolicyResolver.resolve(
      UserPlayerSettings(
        aiMetadataMode = com.example.core.model.AiMetadataMode.OFFLINE_ONLY,
        enableAniListSource = true,
        autoIdentifyOnScan = true,
      ),
    )

    composeTestRule.setContent {
      LumaCineTheme {
        androidx.compose.foundation.layout.Column(
          modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState()),
        ) {
          com.example.ui.library.SettingsMetadataContent(
            resolvedSettings = offlineResolved,
            isTestingGemini = false,
            geminiTestStatus = null,
            isBatchIdentifying = false,
            batchIdentifyStatus = null,
            onBack = {},
            onSaveApiKey = {},
            onClearApiKey = {},
            onTestConnection = { _, _ -> },
            onSelectModelId = {},
            onSelectAiMode = {},
            onToggleVisualFallback = {},
            onToggleAniList = {},
            onToggleTvMaze = {},
            onToggleOpenMovie = {},
            onToggleSyncNfo = {},
            onToggleAutoIdentifyOnScan = {},
            onBatchIdentify = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("switch_source_anilist").performScrollTo()
    composeTestRule.onNodeWithTag("switch_auto_identify_on_scan").performScrollTo()
    composeTestRule.onNodeWithText("No disponible en modo Solo offline").assertExists()
    composeTestRule.onNodeWithText("Suspendido mientras el modo esté en Solo offline").assertExists()
  }
}
