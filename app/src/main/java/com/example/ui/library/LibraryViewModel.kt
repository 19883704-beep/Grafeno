package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AiMetadataMode
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.AppBackdropMode
import com.example.core.model.AppFontPreset
import com.example.core.model.BottomBarStyle
import com.example.core.model.BufferProfile
import com.example.core.model.CardDensityMode
import com.example.core.model.CatalogTitle
import com.example.core.model.ContinueWatchingEntry
import com.example.core.model.DecoderPreference
import com.example.core.model.FrameRateMatchMode
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.HeroBannerStyle
import com.example.core.model.LibraryTab
import com.example.core.model.LinkedFolder
import com.example.core.model.MediaCategory
import com.example.core.model.MetadataLanguagePreference
import com.example.core.model.MetadataLookupState
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.MotionProfile
import com.example.core.model.PlayerOrientationMode
import com.example.core.model.RefreshRatePolicy
import com.example.core.model.ResolvedPlayerSettings
import com.example.core.model.ResourcePowerMode
import com.example.core.model.ResumePolicy
import com.example.core.model.SeekPrecisionMode
import com.example.core.model.SeriesGroup
import com.example.core.model.SortOption
import com.example.core.model.StatsPeriod
import com.example.core.model.SystemDiagnosticsReport
import com.example.core.model.ThumbnailQualityMode
import com.example.core.model.TransitionStyle
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoAspectMode
import com.example.core.model.VideoItem
import com.example.core.model.VideoMetadataDraft
import com.example.core.model.VisualThemePreset
import com.example.core.model.WatchStatistics
import com.example.core.sandbox.SandboxDiagnostic
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.CatalogGrouper
import com.example.core.util.FormatUtils
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.MediaLibraryRepository
import com.example.sandbox.metadata.ProviderHealthSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SettingsSubpage(val title: String) {
    HUB("Ajustes"),
    APPEARANCE("Apariencia y núcleo"),
    ENGINE_RESOURCES("Motor y recursos"),
    PLAYER_BEHAVIOR("Reproductor y gestos"),
    STORAGE_LIBRARY("Biblioteca local"),
    AI_METADATA("Motor IA y Metadatos"),
    SYSTEM_DIAGNOSTICS("Sistema y diagnóstico"),
}

data class LibraryUiState(
    val selectedTab: LibraryTab = LibraryTab.HOME,
    val settingsSubpage: SettingsSubpage = SettingsSubpage.HUB,
    val statsPeriod: StatsPeriod = StatsPeriod.WEEK,
    val homeCategoryFilter: MediaCategory = MediaCategory.ALL,
    val homeSearchQuery: String = "",
    val isHomeSearchActive: Boolean = false,
    val allVideos: List<VideoItem> = emptyList(),
    val catalogTitles: List<CatalogTitle> = emptyList(),
    val continueWatching: List<ContinueWatchingEntry> = emptyList(),
    val seriesGroups: List<SeriesGroup> = emptyList(),
    val selectedCatalogTitle: CatalogTitle? = null,
    val linkedFolders: List<LinkedFolder> = emptyList(),
    val watchStatistics: WatchStatistics = WatchStatistics(),
    val settings: UserPlayerSettings = UserPlayerSettings(),
    val resolvedSettings: ResolvedPlayerSettings = ResolvedPlayerSettings(),
    val sandboxDiagnostics: Map<SandboxId, SandboxDiagnostic> = emptyMap(),
    val diagnosticsReport: SystemDiagnosticsReport = SystemDiagnosticsReport(),
    val isRunningDiagnostics: Boolean = false,
    val thumbnailCacheFiles: Int = 0,
    val thumbnailCacheBytes: Long = 0L,
    val isScanning: Boolean = false,
    val statusBanner: String? = null,
    val statusBannerId: Long = 0L,
    val isTestingGemini: Boolean = false,
    val geminiTestStatus: String? = null,
    val isBatchIdentifying: Boolean = false,
    val batchIdentifyStatus: String? = null,
    val metadataProviders: List<ProviderHealthSnapshot> = emptyList(),
    val metadataCacheEntries: Int = 0,
    val editingVideo: VideoItem? = null,
    val editingHasSafWrite: Boolean = false,
    val metadataLookupState: MetadataLookupState = MetadataLookupState.Idle,
)

private data class LibraryControlState(
    val tab: LibraryTab = LibraryTab.HOME,
    val settingsSubpage: SettingsSubpage = SettingsSubpage.HUB,
    val statsPeriod: StatsPeriod = StatsPeriod.WEEK,
    val homeCategoryFilter: MediaCategory = MediaCategory.ALL,
    val homeSearchQuery: String = "",
    val isHomeSearchActive: Boolean = false,
    val selectedTitleGroupKey: String? = null,
    val isScanning: Boolean = false,
    val statusBanner: String? = null,
    val statusBannerId: Long = 0L,
    val cacheFiles: Int = 0,
    val cacheBytes: Long = 0L,
    val diagnosticsReport: SystemDiagnosticsReport = SystemDiagnosticsReport(),
    val isRunningDiagnostics: Boolean = false,
    val isTestingGemini: Boolean = false,
    val geminiTestStatus: String? = null,
    val isBatchIdentifying: Boolean = false,
    val batchIdentifyStatus: String? = null,
    val metadataProviders: List<ProviderHealthSnapshot> = emptyList(),
    val metadataCacheEntries: Int = 0,
    val editingVideo: VideoItem? = null,
    val editingHasSafWrite: Boolean = false,
    val metadataLookupState: MetadataLookupState = MetadataLookupState.Idle,
)

class LibraryViewModel(
    private val repository: MediaLibraryRepository,
    private val preferences: PreferencesDataStore,
    private val supervisor: SandboxSupervisor,
) : ViewModel() {

    private val controlState = MutableStateFlow(LibraryControlState())
    private val statsPeriodFlow = controlState
        .map { it.statsPeriod }
        .distinctUntilChanged()
    private val dailyGoalMinutesFlow = preferences.resolvedSettings
        .map { it.effective.dailyGoalMinutes }
        .distinctUntilChanged()

    private val dataSourcesFlow = combine(
        repository.videos,
        repository.linkedFolders,
        repository.observeWatchStatistics(statsPeriodFlow, dailyGoalMinutesFlow),
    ) { videos, folders, stats ->
        Triple(videos, folders, stats)
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        dataSourcesFlow,
        preferences.resolvedSettings,
        supervisor.diagnostics,
        controlState,
    ) { (videos, folders, stats), resolved, diagnostics, controls ->
        val effective = resolved.effective
        val minDurationMs = effective.minVideoDurationSeconds.toLong() * 1000L
        val filteredVideos = if (minDurationMs > 0L) {
            videos.filter { it.durationMs == 0L || it.durationMs >= minDurationMs || it.isPinnedDirectPick }
        } else {
            videos
        }

        val sortedHomeVideos = sortVideos(filteredVideos, effective.defaultCatalogSort)
        val seriesCandidates = filteredVideos.filter {
            it.inferredCategory == MediaCategory.SERIES || it.inferredCategory == MediaCategory.ANIME
        }
        val groupedSeries = CatalogGrouper.buildSeriesGroups(seriesCandidates)
        val rawCatalogTitles = CatalogGrouper.buildCatalogTitles(filteredVideos)
        val sortedCatalogTitles = sortCatalogTitles(rawCatalogTitles, effective.defaultCatalogSort)
        val continueList = CatalogGrouper.buildContinueWatching(rawCatalogTitles)
        val activeCatalogTitle = controls.selectedTitleGroupKey?.let { key ->
            sortedCatalogTitles.firstOrNull { it.groupKey == key }
        }

        LibraryUiState(
            selectedTab = controls.tab,
            settingsSubpage = controls.settingsSubpage,
            statsPeriod = controls.statsPeriod,
            homeCategoryFilter = controls.homeCategoryFilter,
            homeSearchQuery = controls.homeSearchQuery,
            isHomeSearchActive = controls.isHomeSearchActive,
            allVideos = sortedHomeVideos,
            catalogTitles = sortedCatalogTitles,
            continueWatching = continueList,
            seriesGroups = groupedSeries,
            selectedCatalogTitle = activeCatalogTitle,
            linkedFolders = folders,
            watchStatistics = stats,
            settings = effective,
            resolvedSettings = resolved,
            sandboxDiagnostics = diagnostics,
            diagnosticsReport = controls.diagnosticsReport,
            isRunningDiagnostics = controls.isRunningDiagnostics,
            thumbnailCacheFiles = controls.cacheFiles,
            thumbnailCacheBytes = controls.cacheBytes,
            isScanning = controls.isScanning,
            statusBanner = controls.statusBanner,
            statusBannerId = controls.statusBannerId,
            isTestingGemini = controls.isTestingGemini,
            geminiTestStatus = controls.geminiTestStatus,
            isBatchIdentifying = controls.isBatchIdentifying,
            batchIdentifyStatus = controls.batchIdentifyStatus,
            metadataProviders = controls.metadataProviders,
            metadataCacheEntries = controls.metadataCacheEntries,
            editingVideo = controls.editingVideo,
            editingHasSafWrite = controls.editingHasSafWrite,
            metadataLookupState = controls.metadataLookupState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(),
    )

    init {
        viewModelScope.launch {
            val initialSettings = preferences.settings.first()
            repository.ensureDevelopmentDemoVideo(initialSettings)
            if (initialSettings.autoScanOnLaunch) {
                rescanAll()
            } else {
                refreshCacheMetrics()
            }
        }
    }

    private fun sortVideos(videos: List<VideoItem>, sort: SortOption): List<VideoItem> {
        return when (sort) {
            SortOption.RECENT -> videos.sortedByDescending { maxOf(it.lastPlayedAt, it.dateAddedMs) }
            SortOption.TITLE -> videos.sortedBy { it.title.lowercase() }
            SortOption.DURATION -> videos.sortedByDescending { it.durationMs }
            SortOption.SIZE -> videos.sortedByDescending { it.sizeBytes }
        }
    }

    private fun sortCatalogTitles(titles: List<CatalogTitle>, sort: SortOption): List<CatalogTitle> {
        return when (sort) {
            SortOption.RECENT -> titles.sortedByDescending { it.lastActivityMs }
            SortOption.TITLE -> titles.sortedBy { it.displayTitle.lowercase() }
            SortOption.DURATION -> titles.sortedByDescending { it.totalDurationMs }
            SortOption.SIZE -> titles.sortedByDescending { title -> title.episodes.sumOf { it.sizeBytes } }
        }
    }

    fun selectTab(tab: LibraryTab) {
        controlState.update {
            it.copy(
                tab = tab,
                settingsSubpage = if (tab == LibraryTab.SETTINGS) it.settingsSubpage else SettingsSubpage.HUB,
            )
        }
        if (tab == LibraryTab.SETTINGS) {
            refreshCacheMetrics()
        }
    }

    fun openSettingsSubpage(subpage: SettingsSubpage) {
        controlState.update { it.copy(settingsSubpage = subpage) }
        if (subpage == SettingsSubpage.ENGINE_RESOURCES || subpage == SettingsSubpage.SYSTEM_DIAGNOSTICS) {
            refreshCacheMetrics()
        }
        if (subpage == SettingsSubpage.AI_METADATA) {
            refreshMetadataEngineHealth()
        }
        if (subpage == SettingsSubpage.SYSTEM_DIAGNOSTICS && controlState.value.diagnosticsReport.checkedAtMs == 0L) {
            runSystemDiagnosticsCheck(cleanOrphans = false)
        }
    }

    fun backFromSettingsSubpage() {
        controlState.update { it.copy(settingsSubpage = SettingsSubpage.HUB) }
    }

    fun selectStatsPeriod(period: StatsPeriod) {
        controlState.update { it.copy(statsPeriod = period) }
    }

    fun selectHomeCategory(category: MediaCategory) {
        controlState.update { it.copy(homeCategoryFilter = category) }
    }

    fun toggleHomeSearch(active: Boolean? = null) {
        controlState.update { curr ->
            val next = active ?: !curr.isHomeSearchActive
            curr.copy(
                isHomeSearchActive = next,
                homeSearchQuery = if (!next) "" else curr.homeSearchQuery,
            )
        }
    }

    fun updateHomeSearchQuery(query: String) {
        controlState.update { it.copy(homeSearchQuery = query) }
    }

    fun clearHomeSearch() {
        controlState.update { it.copy(homeSearchQuery = "", isHomeSearchActive = false) }
    }

    fun openTitleDetail(title: CatalogTitle) {
        controlState.update { it.copy(selectedTitleGroupKey = title.groupKey) }
    }

    fun openTitleDetailForSeriesGroup(series: SeriesGroup) {
        val firstUri = series.episodes.firstOrNull()?.uri ?: return
        val match = uiState.value.catalogTitles.firstOrNull { title ->
            title.episodes.any { it.uri == firstUri }
        }
        controlState.update { it.copy(selectedTitleGroupKey = match?.groupKey) }
    }

    fun openTitleDetailForVideo(video: VideoItem) {
        val match = uiState.value.catalogTitles.firstOrNull { title ->
            title.episodes.any { it.uri == video.uri }
        }
        controlState.update { it.copy(selectedTitleGroupKey = match?.groupKey) }
    }

    fun closeTitleDetail() {
        controlState.update { it.copy(selectedTitleGroupKey = null) }
    }

    fun updateDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { preferences.updateDailyGoalMinutes(minutes) }
    }

    fun dismissBanner() {
        controlState.update { it.copy(statusBanner = null) }
    }

    private fun postStatusBanner(message: String) {
        controlState.update { it.copy(statusBanner = message, statusBannerId = it.statusBannerId + 1L) }
    }

    fun rescanAll() {
        viewModelScope.launch {
            controlState.update { it.copy(isScanning = true) }
            val currentSettings = preferences.settings.first()
            repository.syncAllSources(currentSettings)
            refreshCacheMetrics()
            controlState.update { it.copy(isScanning = false) }
        }
    }

    fun refreshCacheMetrics() {
        viewModelScope.launch {
            val (count, bytes) = withContext(Dispatchers.IO) {
                repository.getThumbnailCacheStats()
            }
            controlState.update { it.copy(cacheFiles = count, cacheBytes = bytes) }
        }
    }

    fun clearThumbnailCache() {
        viewModelScope.launch {
            val res = repository.clearThumbnailCache()
            refreshCacheMetrics()
            val msg = when (res) {
                is SandboxResult.Success -> "Caché liberada (${FormatUtils.formatFileSize(res.data)})"
                is SandboxResult.IsolatedFailure -> res.message
            }
            postStatusBanner(msg)
        }
    }

    fun regenerateAllThumbnails() {
        viewModelScope.launch {
            controlState.update { it.copy(isScanning = true) }
            val currentSettings = preferences.settings.first()
            repository.regenerateAllThumbnails(currentSettings)
            refreshCacheMetrics()
            controlState.update {
                it.copy(
                    isScanning = false,
                    statusBanner = "Regenerando miniaturas en segundo plano",
                    statusBannerId = it.statusBannerId + 1L,
                )
            }
        }
    }

    fun linkFolder(treeUri: Uri) {
        viewModelScope.launch {
            controlState.update { it.copy(isScanning = true, statusBanner = null) }
            when (val res = repository.linkFolder(treeUri)) {
                is SandboxResult.Success -> {
                    refreshCacheMetrics()
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            statusBanner = "${res.data} videos añadidos",
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }

                is SandboxResult.IsolatedFailure -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            statusBanner = res.message,
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }
            }
        }
    }

    fun unlinkFolder(treeUri: String) {
        viewModelScope.launch {
            repository.unlinkFolder(treeUri)
        }
    }

    fun importDirectVideos(uris: List<Uri>, onSingleReady: ((String) -> Unit)? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            controlState.update { it.copy(isScanning = true) }
            when (val res = repository.importDirectVideos(uris)) {
                is SandboxResult.Success -> {
                    refreshCacheMetrics()
                    controlState.update { it.copy(isScanning = false) }
                    if (res.data.size == 1 && onSingleReady != null) {
                        onSingleReady(res.data.first().uri)
                    } else if (res.data.isNotEmpty()) {
                        postStatusBanner("${res.data.size} videos añadidos")
                    }
                }

                is SandboxResult.IsolatedFailure -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            statusBanner = res.message,
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }
            }
        }
    }

    // --- Appearance & Visual Core ---
    fun updateBackdropMode(mode: AppBackdropMode) {
        viewModelScope.launch { preferences.updateBackdropMode(mode) }
    }

    fun updateAccentPreset(preset: GlobalAccentPreset) {
        viewModelScope.launch { preferences.updateAccentPreset(preset) }
    }

    fun updateGlassBlurIntensity(intensity: Float) {
        viewModelScope.launch { preferences.updateGlassBlurIntensity(intensity) }
    }

    fun updateGlassCardOpacity(opacity: Float) {
        viewModelScope.launch { preferences.updateGlassCardOpacity(opacity) }
    }

    fun updateGlassBorderOpacity(opacity: Float) {
        viewModelScope.launch { preferences.updateGlassBorderOpacity(opacity) }
    }

    fun updateFontPreset(preset: AppFontPreset) {
        viewModelScope.launch { preferences.updateFontPreset(preset) }
    }

    fun updateUiTextScale(scale: Float) {
        viewModelScope.launch { preferences.updateUiTextScale(scale) }
    }

    fun updateMotionProfile(profile: MotionProfile) {
        viewModelScope.launch { preferences.updateMotionProfile(profile) }
    }

    fun updateTransitionStyle(style: TransitionStyle) {
        viewModelScope.launch { preferences.updateTransitionStyle(style) }
    }

    fun updateAnimationCurve(curve: AnimationCurvePreset) {
        viewModelScope.launch { preferences.updateAnimationCurve(curve) }
    }

    fun updateAnimationSpeedScale(scale: Float) {
        viewModelScope.launch { preferences.updateAnimationSpeedScale(scale) }
    }

    fun updateHeroBannerStyle(style: HeroBannerStyle) {
        viewModelScope.launch { preferences.updateHeroBannerStyle(style) }
    }

    fun updateBottomBarStyle(style: BottomBarStyle) {
        viewModelScope.launch { preferences.updateBottomBarStyle(style) }
    }

    fun updateCardDensity(density: CardDensityMode) {
        viewModelScope.launch { preferences.updateCardDensity(density) }
    }

    fun updateShowGlassSpecularHighlight(show: Boolean) {
        viewModelScope.launch { preferences.updateShowGlassSpecularHighlight(show) }
    }

    fun updateAmbientGlowIntensity(intensity: Float) {
        viewModelScope.launch { preferences.updateAmbientGlowIntensity(intensity) }
    }

    fun applyVisualThemePreset(preset: VisualThemePreset) {
        viewModelScope.launch {
            preferences.applyVisualThemePreset(preset)
            postStatusBanner("Estilo «${preset.label}» aplicado")
        }
    }

    fun resetAppearanceToDefaults() {
        viewModelScope.launch {
            preferences.resetAppearanceToDefaults()
            postStatusBanner("Apariencia restablecida por defecto")
        }
    }

    fun updateGridColumnOverride(columns: Int) {
        viewModelScope.launch { preferences.updateGridColumnOverride(columns) }
    }

    fun updatePosterCornerRadiusDp(radiusDp: Int) {
        viewModelScope.launch { preferences.updatePosterCornerRadiusDp(radiusDp) }
    }

    fun updateShowPosterProgressBars(show: Boolean) {
        viewModelScope.launch { preferences.updateShowPosterProgressBars(show) }
    }

    fun updateShowPosterBadges(show: Boolean) {
        viewModelScope.launch { preferences.updateShowPosterBadges(show) }
    }

    // --- Engine & Resources ---
    fun updateResourcePowerMode(mode: ResourcePowerMode) {
        viewModelScope.launch { preferences.updateResourcePowerMode(mode) }
    }

    fun updateDecoderPreference(pref: DecoderPreference) {
        viewModelScope.launch { preferences.updateDecoderPreference(pref) }
    }

    fun updateSoftwareDecoderFallback(enabled: Boolean) {
        viewModelScope.launch { preferences.updateSoftwareDecoderFallback(enabled) }
    }

    fun updateBufferProfile(profile: BufferProfile) {
        viewModelScope.launch { preferences.updateBufferProfile(profile) }
    }

    fun updateRefreshRatePolicy(policy: RefreshRatePolicy) {
        viewModelScope.launch { preferences.updateRefreshRatePolicy(policy) }
    }

    fun updateFrameRateMatchMode(mode: FrameRateMatchMode) {
        viewModelScope.launch { preferences.updateFrameRateMatchMode(mode) }
    }

    fun updateSeekPrecisionMode(mode: SeekPrecisionMode) {
        viewModelScope.launch { preferences.updateSeekPrecisionMode(mode) }
    }

    fun updateVideoTunneling(enabled: Boolean) {
        viewModelScope.launch { preferences.updateVideoTunneling(enabled) }
    }

    fun updateAudioOffload(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAudioOffload(enabled) }
    }

    fun updateThumbnailQualityMode(mode: ThumbnailQualityMode) {
        viewModelScope.launch { preferences.updateThumbnailQualityMode(mode) }
    }

    fun updateMaxThumbnailCacheMb(limitMb: Int) {
        viewModelScope.launch {
            preferences.updateMaxThumbnailCacheMb(limitMb)
            if (limitMb > 0) {
                repository.pruneThumbnailCache(limitMb)
                refreshCacheMetrics()
            }
        }
    }

    fun updatePauseThumbnailsDuringPlayback(paused: Boolean) {
        viewModelScope.launch { preferences.updatePauseThumbnailsDuringPlayback(paused) }
    }

    // --- Player Behavior & Gestures ---
    fun updateSeekStepSeconds(seconds: Int) {
        viewModelScope.launch { preferences.updateSeekStepSeconds(seconds) }
    }

    fun updateDoubleTapSeek(enabled: Boolean) {
        viewModelScope.launch { preferences.updateDoubleTapSeek(enabled) }
    }

    fun updateCenterDoubleTapPlayPause(enabled: Boolean) {
        viewModelScope.launch { preferences.updateCenterDoubleTapPlayPause(enabled) }
    }

    fun updateHoldSpeedGesture(enabled: Boolean) {
        viewModelScope.launch { preferences.updateHoldSpeedGesture(enabled) }
    }

    fun updateHoldSpeedMultiplier(multiplier: Float) {
        viewModelScope.launch { preferences.updateHoldSpeedMultiplier(multiplier) }
    }

    fun updatePinchToZoom(enabled: Boolean) {
        viewModelScope.launch { preferences.updatePinchToZoom(enabled) }
    }

    fun updateBrightnessGesture(enabled: Boolean) {
        viewModelScope.launch { preferences.updateBrightnessGesture(enabled) }
    }

    fun updateVolumeGesture(enabled: Boolean) {
        viewModelScope.launch { preferences.updateVolumeGesture(enabled) }
    }

    fun updateSeekDragGesture(enabled: Boolean) {
        viewModelScope.launch { preferences.updateSeekDragGesture(enabled) }
    }

    fun updateSeekGestureSensitivity(sensitivity: Float) {
        viewModelScope.launch { preferences.updateSeekGestureSensitivity(sensitivity) }
    }

    fun updateGestureEdgeGuard(enabled: Boolean) {
        viewModelScope.launch { preferences.updateGestureEdgeGuard(enabled) }
    }

    fun updatePlayerHaptics(enabled: Boolean) {
        viewModelScope.launch { preferences.updatePlayerHaptics(enabled) }
    }

    fun updateHudAutoHideMs(ms: Long) {
        viewModelScope.launch { preferences.updateHudAutoHideMs(ms) }
    }

    fun updateOrientationMode(mode: PlayerOrientationMode) {
        viewModelScope.launch { preferences.updateOrientationMode(mode) }
    }

    fun updateResumePolicy(policy: ResumePolicy) {
        viewModelScope.launch { preferences.updateResumePolicy(policy) }
    }

    fun updateDefaultAspectMode(mode: VideoAspectMode) {
        viewModelScope.launch { preferences.updateDefaultAspectMode(mode) }
    }

    fun updateRememberLastBrightness(enabled: Boolean) {
        viewModelScope.launch { preferences.updateRememberLastBrightness(enabled) }
    }

    fun updateRequireLongPressToUnlock(enabled: Boolean) {
        viewModelScope.launch { preferences.updateRequireLongPressToUnlock(enabled) }
    }

    fun updateAutoHideLockPill(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAutoHideLockPill(enabled) }
    }

    fun updateUseGlobalAccentInPlayer(enabled: Boolean) {
        viewModelScope.launch { preferences.updateUseGlobalAccentInPlayer(enabled) }
    }

    fun updateAutoPlayNextEpisode(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAutoPlayNextEpisode(enabled) }
    }

    fun updateRememberSpeedPerVideo(enabled: Boolean) {
        viewModelScope.launch { preferences.updateRememberSpeedPerVideo(enabled) }
    }

    fun updateAutoEnterPipOnLeave(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAutoEnterPipOnLeave(enabled) }
    }

    fun updateDefaultSpeed(speed: Float) {
        viewModelScope.launch { preferences.updateDefaultSpeed(speed) }
    }

    fun updateSubtitleTextScale(scale: Float) {
        viewModelScope.launch { preferences.updateSubtitleScale(scale) }
    }

    fun updateSubtitleBackdropOpacity(opacity: Float) {
        viewModelScope.launch { preferences.updateSubtitleBackdropOpacity(opacity) }
    }

    // --- Library & Scanning ---
    fun updateDefaultCatalogSort(sort: SortOption) {
        viewModelScope.launch { preferences.updateDefaultCatalogSort(sort) }
    }

    fun updateScanMediaStoreVideos(enabled: Boolean) {
        viewModelScope.launch { preferences.updateScanMediaStoreVideos(enabled) }
    }

    fun updateMinVideoDurationSeconds(seconds: Int) {
        viewModelScope.launch { preferences.updateMinVideoDurationSeconds(seconds) }
    }

    fun updateAutoScanOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAutoScanOnLaunch(enabled) }
    }

    // --- AI Metadata & SAF/NFO ---
    fun refreshMetadataEngineHealth() {
        controlState.update {
            it.copy(
                metadataProviders = repository.getMetadataProviderHealth(),
                metadataCacheEntries = repository.getMetadataCacheSize(),
            )
        }
    }

    fun clearMetadataQueryCache() {
        repository.clearMetadataCache()
        refreshMetadataEngineHealth()
        postStatusBanner("Caché y bloqueos de catálogos restablecidos")
    }

    fun updateGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            preferences.updateGeminiApiKey(apiKey)
            repository.clearMetadataCache()
            refreshMetadataEngineHealth()
            controlState.update { it.copy(geminiTestStatus = "Clave guardada localmente") }
            postStatusBanner("Gemini API Key guardada en el dispositivo")
        }
    }

    fun clearGeminiApiKey() {
        viewModelScope.launch {
            preferences.updateGeminiApiKey("")
            repository.clearMetadataCache()
            refreshMetadataEngineHealth()
            controlState.update { it.copy(geminiTestStatus = "Clave eliminada") }
            postStatusBanner("Gemini API Key eliminada")
        }
    }

    fun updateGeminiModelId(modelId: String) {
        viewModelScope.launch { preferences.updateGeminiModelId(modelId) }
    }

    fun updateAiMetadataMode(mode: AiMetadataMode) {
        viewModelScope.launch { preferences.updateAiMetadataMode(mode) }
    }

    fun updateVisualFrameFallback(enabled: Boolean) {
        viewModelScope.launch { preferences.updateVisualFrameFallback(enabled) }
    }

    fun updateAniListSource(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAniListSource(enabled) }
    }

    fun updateJikanSource(enabled: Boolean) {
        viewModelScope.launch { preferences.updateJikanSource(enabled) }
    }

    fun updateTvMazeSource(enabled: Boolean) {
        viewModelScope.launch { preferences.updateTvMazeSource(enabled) }
    }

    fun updateOpenMovieSource(enabled: Boolean) {
        viewModelScope.launch { preferences.updateOpenMovieSource(enabled) }
    }

    fun updateWikipediaEsSource(enabled: Boolean) {
        viewModelScope.launch { preferences.updateWikipediaEsSource(enabled) }
    }

    fun updateMetadataLanguagePreference(pref: MetadataLanguagePreference) {
        viewModelScope.launch { preferences.updateMetadataLanguagePreference(pref) }
    }

    fun updateMetadataMinConfidence(confidence: Float) {
        viewModelScope.launch { preferences.updateMetadataMinConfidence(confidence) }
    }

    fun updateMetadataNetworkProfile(profile: MetadataNetworkProfile) {
        viewModelScope.launch { preferences.updateMetadataNetworkProfile(profile) }
    }

    fun updateMaxAiCallsPerBatch(maxCalls: Int) {
        viewModelScope.launch { preferences.updateMaxAiCallsPerBatch(maxCalls) }
    }

    fun updateProtectEditedMetadata(enabled: Boolean) {
        viewModelScope.launch { preferences.updateProtectEditedMetadata(enabled) }
    }

    fun updateSyncNfoSidecarFiles(enabled: Boolean) {
        viewModelScope.launch { preferences.updateSyncNfoSidecarFiles(enabled) }
    }

    fun updateAutoIdentifyOnScan(enabled: Boolean) {
        viewModelScope.launch { preferences.updateAutoIdentifyOnScan(enabled) }
    }

    fun testGeminiConnection(draftKey: String, modelId: String) {
        viewModelScope.launch {
            val trimmed = draftKey.trim()
            if (trimmed.isNotBlank()) {
                preferences.updateGeminiApiKey(trimmed)
            }
            controlState.update { it.copy(isTestingGemini = true, geminiTestStatus = "Probando conexión con Gemini…") }
            val msg = when (val res = repository.testGeminiConnection(trimmed, modelId)) {
                is SandboxResult.Success -> res.data
                is SandboxResult.IsolatedFailure -> res.message
            }
            controlState.update { it.copy(isTestingGemini = false, geminiTestStatus = msg) }
            refreshMetadataEngineHealth()
        }
    }

    fun batchIdentifyPending() {
        if (controlState.value.isBatchIdentifying) return
        viewModelScope.launch {
            val currentSettings = uiState.value.settings
            controlState.update {
                it.copy(
                    isBatchIdentifying = true,
                    batchIdentifyStatus = "Analizando biblioteca pendiente…",
                )
            }
            val (identified, skipped) = repository.batchIdentifyPending(currentSettings) { done, total, title ->
                controlState.update {
                    it.copy(batchIdentifyStatus = "Identificando $done/$total: $title")
                }
            }
            val summary = when {
                identified == 0 && skipped == 0 -> "No hay archivos pendientes por identificar"
                else -> "Identificados: $identified • Omitidos: $skipped"
            }
            controlState.update {
                it.copy(
                    isBatchIdentifying = false,
                    batchIdentifyStatus = summary,
                    statusBanner = summary,
                    statusBannerId = it.statusBannerId + 1L,
                )
            }
            refreshMetadataEngineHealth()
        }
    }

    // --- System Diagnostics ---
    fun runSystemDiagnosticsCheck(cleanOrphans: Boolean = false) {
        if (controlState.value.isRunningDiagnostics) return
        viewModelScope.launch {
            controlState.update { it.copy(isRunningDiagnostics = true) }
            val report = withContext(Dispatchers.IO) {
                repository.runSystemDiagnosticsCheck(cleanOrphans = cleanOrphans)
            }
            controlState.update {
                it.copy(
                    isRunningDiagnostics = false,
                    diagnosticsReport = report,
                    cacheFiles = report.cacheFilesCount,
                    cacheBytes = report.cacheBytes,
                    statusBanner = if (cleanOrphans) {
                        if (report.orphanedCacheFilesRemoved > 0) {
                            "${report.orphanedCacheFilesRemoved} miniaturas huérfanas eliminadas"
                        } else {
                            "Caché limpia: no había miniaturas huérfanas"
                        }
                    } else {
                        it.statusBanner
                    },
                    statusBannerId = if (cleanOrphans) it.statusBannerId + 1L else it.statusBannerId,
                )
            }
        }
    }

    fun cleanOrphanedThumbnails() {
        runSystemDiagnosticsCheck(cleanOrphans = true)
    }

    // --- Metadata Editor ---
    fun openMetadataEditor(video: VideoItem) {
        controlState.update {
            it.copy(
                editingVideo = video,
                editingHasSafWrite = false,
                metadataLookupState = MetadataLookupState.Idle,
            )
        }
        viewModelScope.launch {
            val writable = repository.hasSafWriteAccess(video.uri)
            controlState.update { current ->
                if (current.editingVideo?.uri == video.uri) {
                    current.copy(editingHasSafWrite = writable)
                } else current
            }
        }
    }

    fun closeMetadataEditor() {
        controlState.update {
            it.copy(
                editingVideo = null,
                editingHasSafWrite = false,
                metadataLookupState = MetadataLookupState.Idle,
            )
        }
    }

    fun resetMetadataLookupState() {
        controlState.update { it.copy(metadataLookupState = MetadataLookupState.Idle) }
    }

    fun lookupMetadataForEditor(allowAi: Boolean) {
        val targetVideo = controlState.value.editingVideo ?: return
        val currentSettings = uiState.value.settings
        viewModelScope.launch {
            controlState.update {
                it.copy(metadataLookupState = MetadataLookupState.Resolving("Analizando archivo y buscando coincidencia…"))
            }
            val result = repository.identifyVideoMetadata(
                video = targetVideo,
                settings = currentSettings,
                allowAi = allowAi,
                onStage = { stage ->
                    controlState.update {
                        if (it.editingVideo?.uri == targetVideo.uri) {
                            it.copy(metadataLookupState = MetadataLookupState.Resolving(stage))
                        } else it
                    }
                },
            )
            controlState.update { current ->
                if (current.editingVideo?.uri != targetVideo.uri) return@update current
                when (result) {
                    is SandboxResult.Success -> {
                        val candidate = result.data
                        val pct = (candidate.confidence * 100).toInt().coerceIn(0, 100)
                        current.copy(
                            metadataLookupState = MetadataLookupState.PreviewReady(
                                candidate = candidate,
                                note = "${candidate.source.label} • Confianza $pct%",
                            ),
                        )
                    }

                    is SandboxResult.IsolatedFailure -> {
                        current.copy(metadataLookupState = MetadataLookupState.Error(result.message))
                    }
                }
            }
        }
    }

    fun saveVideoMetadata(draft: VideoMetadataDraft) {
        val currentSettings = uiState.value.settings
        viewModelScope.launch {
            controlState.update { it.copy(isScanning = true) }
            when (val res = repository.saveEditedMetadata(draft, currentSettings.syncNfoSidecarFiles)) {
                is SandboxResult.Success -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            editingVideo = null,
                            metadataLookupState = MetadataLookupState.Idle,
                            statusBanner = res.data.message,
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }

                is SandboxResult.IsolatedFailure -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            metadataLookupState = MetadataLookupState.Error(res.message),
                        )
                    }
                }
            }
        }
    }

    fun clearWatchStats() {
        viewModelScope.launch {
            repository.clearWatchStats()
            postStatusBanner("Estadísticas reiniciadas")
        }
    }

    fun restoreDevelopmentDemoVideo() {
        if (controlState.value.isScanning) return
        viewModelScope.launch {
            controlState.update {
                it.copy(
                    isScanning = true,
                    statusBanner = "Generando video demo de 30s…",
                    statusBannerId = it.statusBannerId + 1L,
                )
            }
            val currentSettings = uiState.value.settings
            when (val res = repository.ensureDevelopmentDemoVideo(currentSettings, forceRegenerate = true)) {
                is SandboxResult.Success -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            statusBanner = "Video demo de 30s listo: ${res.data.title}",
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }

                is SandboxResult.IsolatedFailure -> {
                    controlState.update {
                        it.copy(
                            isScanning = false,
                            statusBanner = res.message,
                            statusBannerId = it.statusBannerId + 1L,
                        )
                    }
                }
            }
        }
    }

    fun resetAllSettingsToDefaults() {
        viewModelScope.launch {
            preferences.resetToDefaults()
            postStatusBanner("Ajustes restablecidos a valores de fábrica")
        }
    }

    class Factory(
        private val repository: MediaLibraryRepository,
        private val preferences: PreferencesDataStore,
        private val supervisor: SandboxSupervisor,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, preferences, supervisor) as T
        }
    }
}
