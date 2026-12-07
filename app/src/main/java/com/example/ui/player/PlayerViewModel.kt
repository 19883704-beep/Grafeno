package com.example.ui.player

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.model.DecoderPreference
import com.example.core.model.LiveWatchSession
import com.example.core.model.MediaCategory
import com.example.core.model.ResumePolicy
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoAspectMode
import com.example.core.model.VideoItem
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.FormatUtils
import com.example.core.util.MediaClassifier
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.KinoPluginRepository
import com.example.data.repository.MediaLibraryRepository
import com.example.sandbox.player.PlayerEngineState
import com.example.sandbox.player.PlayerSandbox
import com.example.sandbox.plugins.KinoPluginNetwork
import com.example.sandbox.plugins.KinoPluginResultParser
import com.example.sandbox.plugins.KinoPluginRuntime
import com.example.sandbox.plugins.KinoPluginStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

enum class PlayerSheet {
    NONE,
    AUDIO,
    SUBTITLES,
    AUDIO_SUBTITLES,
    SPEED,
    ASPECT,
    SETTINGS,
}

data class PlayerScreenUiState(
    val videoUri: String = "",
    val title: String = "",
    val videoItem: VideoItem? = null,
    val engine: PlayerEngineState = PlayerEngineState(),
    val settings: UserPlayerSettings = UserPlayerSettings(),
    val aspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val controlsVisible: Boolean = true,
    val isLocked: Boolean = false,
    val isInPipMode: Boolean = false,
    val isHoldSpeedActive: Boolean = false,
    val activeSheet: PlayerSheet = PlayerSheet.NONE,
    val toastMessage: String? = null,
)

private data class PlayerChromeState(
    val videoUri: String = "",
    val title: String = "",
    val videoItem: VideoItem? = null,
    val resolvedCategory: MediaCategory = MediaCategory.MOVIES,
    val aspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val controlsVisible: Boolean = true,
    val isLocked: Boolean = false,
    val isInPipMode: Boolean = false,
    val isHoldSpeedActive: Boolean = false,
    val activeSheet: PlayerSheet = PlayerSheet.NONE,
    val toastMessage: String? = null,
)

class PlayerViewModel(
    private val repository: MediaLibraryRepository,
    private val playerSandbox: PlayerSandbox,
    private val preferences: PreferencesDataStore,
    private val supervisor: SandboxSupervisor,
    private val kinoPluginRepository: KinoPluginRepository,
    private val kinoPluginRuntime: KinoPluginRuntime,
) : ViewModel() {

    private val kinoPluginNetwork = KinoPluginNetwork()
    private val chromeState = MutableStateFlow(PlayerChromeState())
    private var tickerJob: Job? = null
    private var trackObserverJob: Job? = null
    private var lastSavedAtElapsedMs = 0L
    private var lastLivePublishElapsedMs = 0L
    private var lastTickElapsedMs = 0L
    private var pendingWatchDeltaMs = 0L
    private var sessionWatchedMs = 0L
    private var lastTrackSignature: String = ""
    private var handledCompletionForUri: String? = null
    private var holdSpeedRestoreTarget: Float? = null

    val playerInstance: StateFlow<ExoPlayer?> = playerSandbox.playerInstance

    init {
        viewModelScope.launch {
            preferences.resolvedSettings
                .map { it.effective.seekPrecisionMode }
                .distinctUntilChanged()
                .collect { mode ->
                    playerSandbox.updateSeekPrecision(mode)
                }
        }
    }

    val uiState: StateFlow<PlayerScreenUiState> = combine(
        chromeState,
        playerSandbox.state,
        preferences.resolvedSettings,
    ) { chrome, engine, resolved ->
        PlayerScreenUiState(
            videoUri = chrome.videoUri,
            title = chrome.title,
            videoItem = chrome.videoItem,
            engine = engine,
            settings = resolved.effective,
            aspectMode = chrome.aspectMode,
            controlsVisible = chrome.controlsVisible && !chrome.isInPipMode,
            isLocked = chrome.isLocked,
            isInPipMode = chrome.isInPipMode,
            isHoldSpeedActive = chrome.isHoldSpeedActive,
            activeSheet = if (chrome.isInPipMode) PlayerSheet.NONE else chrome.activeSheet,
            toastMessage = chrome.toastMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerScreenUiState(),
    )

    fun startVideo(videoUri: String, forceReload: Boolean = false) {
        if (!forceReload && chromeState.value.videoUri == videoUri && playerSandbox.playerInstance.value != null) {
            return
        }
        viewModelScope.launch {
            val item = repository.getVideoItem(videoUri)
            val savedState = repository.getPlaybackState(videoUri)

            val fallbackTitle = item?.title
                ?: Uri.parse(videoUri).lastPathSegment?.substringAfterLast('/')?.let { FormatUtils.cleanTitle(it) }
                ?: "Video"

            val initialCategory = item?.inferredCategory ?: MediaClassifier.classify(
                title = fallbackTitle,
                fileName = fallbackTitle,
                folderName = "",
                durationMs = savedState?.durationMs ?: 0L,
            )

            startPlayback(
                videoUri = videoUri,
                title = fallbackTitle,
                item = item,
                savedState = savedState,
                category = initialCategory,
            )
        }
    }

    fun startPluginMovie(pluginId: String, ref: String, title: String, forceReload: Boolean = false) {
        val playbackId = "kino-plugin://$pluginId/${Uri.encode(ref)}"
        if (!forceReload && chromeState.value.videoUri == playbackId && playerSandbox.playerInstance.value != null) {
            return
        }
        playerSandbox.release()
        viewModelScope.launch {
            try {
                val plugin = kinoPluginRepository.getInstalled(pluginId)
                    ?: throw IllegalArgumentException("El plugin ya no está instalado.")
                require(plugin.enabled) { "El plugin está desactivado." }
                val resolved = kinoPluginRuntime.call(
                    plugin = plugin,
                    function = "resolve",
                    argument = JsonPrimitive(ref),
                )
                val stream = KinoPluginResultParser.stream(plugin, resolved, kinoPluginNetwork)
                val dataSourceFactory = kinoPluginNetwork.mediaDataSourceFactory(
                    allowedHosts = plugin.approvedHosts,
                    headers = stream.headers,
                )
                startPlayback(
                    videoUri = playbackId,
                    title = title.ifBlank { "Película" },
                    item = null,
                    savedState = repository.getPlaybackState(playbackId),
                    category = MediaCategory.MOVIES,
                    stream = stream,
                    mediaDataSourceFactory = dataSourceFactory,
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                val message = "No se pudo resolver la película: ${e.message ?: "error desconocido"}"
                chromeState.update {
                    it.copy(
                        videoUri = playbackId,
                        title = title.ifBlank { "Película" },
                        videoItem = null,
                        resolvedCategory = MediaCategory.MOVIES,
                        toastMessage = message,
                    )
                }
                playerSandbox.reportPlaybackError(message)
            }
        }
    }

    private suspend fun startPlayback(
        videoUri: String,
        title: String,
        item: VideoItem?,
        savedState: com.example.data.local.PlaybackStateEntity?,
        category: MediaCategory,
        stream: KinoPluginStream? = null,
        mediaDataSourceFactory: androidx.media3.datasource.DataSource.Factory? = null,
    ) {
        val prefs = preferences.resolvedSettings.first().effective
        chromeState.update {
            it.copy(
                videoUri = videoUri,
                title = title,
                videoItem = item,
                resolvedCategory = category,
                aspectMode = prefs.defaultAspectMode,
                controlsVisible = true,
                activeSheet = PlayerSheet.NONE,
                toastMessage = null,
            )
        }

        val resumePos = if (prefs.resumePolicy == ResumePolicy.ALWAYS_START) {
            0L
        } else {
            savedState?.lastPositionMs?.let { pos ->
                val dur = item?.durationMs ?: savedState.durationMs
                if (dur > 0L && pos > dur - 3_000L) 0L else pos
            } ?: 0L
        }
        val startSpeed = if (prefs.rememberSpeedPerVideo) {
            savedState?.playbackSpeed ?: prefs.defaultSpeed
        } else {
            prefs.defaultSpeed
        }
        val streamSubtitle = stream?.subtitles?.firstOrNull()
        val streamSubtitleMime = streamSubtitle?.let(::subtitleMimeType)

        handledCompletionForUri = null
        holdSpeedRestoreTarget = null
        pendingWatchDeltaMs = 0L
        sessionWatchedMs = 0L
        lastTrackSignature = ""
        val nowElapsed = SystemClock.elapsedRealtime()
        lastTickElapsedMs = nowElapsed
        lastSavedAtElapsedMs = nowElapsed
        lastLivePublishElapsedMs = 0L

        playerSandbox.loadMedia(
            uriString = stream?.url ?: videoUri,
            title = title,
            startPositionMs = resumePos,
            speed = startSpeed,
            decoderPreference = prefs.decoderPreference,
            enableDecoderFallback = prefs.enableSoftwareDecoderFallback,
            bufferProfile = prefs.bufferProfile,
            seekPrecisionMode = prefs.seekPrecisionMode,
            frameRateMatchMode = prefs.frameRateMatchMode,
            enableVideoTunneling = prefs.enableVideoTunneling,
            enableAudioOffload = prefs.enableAudioOffload,
            externalSubtitleUri = savedState?.preferredSubtitleUri ?: item?.sidecarSubtitleUri ?: streamSubtitle?.url,
            externalSubtitleMime = savedState?.preferredSubtitleMime ?: item?.sidecarSubtitleMime ?: streamSubtitleMime,
            externalSubtitleLabel = streamSubtitle?.label ?: "Subtítulo externo",
            mimeType = stream?.mime,
            mediaDataSourceFactory = mediaDataSourceFactory,
        )
        startTrackInspection(videoUri)
        startPositionTicker()
    }

    private fun subtitleMimeType(subtitle: com.example.sandbox.plugins.KinoPluginSubtitle): String? =
        when (subtitle.format ?: Uri.parse(subtitle.url).lastPathSegment?.substringAfterLast('.')) {
            "srt" -> "application/x-subrip"
            "vtt" -> "text/vtt"
            else -> null
        }

    private fun startTrackInspection(videoUri: String) {
        trackObserverJob?.cancel()
        trackObserverJob = viewModelScope.launch {
            playerSandbox.state.collect { engine ->
                if (chromeState.value.videoUri != videoUri) return@collect

                if (engine.isEnded && handledCompletionForUri != videoUri) {
                    handledCompletionForUri = videoUri
                    val prefs = preferences.resolvedSettings.first().effective
                    persistCurrentProgress(engine.durationMs, engine.durationMs, videoUri, engine)
                    flushPendingWatchTime()
                    if (prefs.autoPlayNextEpisode) {
                        val nextEp = repository.getNextEpisodeFor(videoUri)
                        if (nextEp != null) {
                            chromeState.update { it.copy(toastMessage = "Siguiente: ${nextEp.title}") }
                            startVideo(nextEp.uri, forceReload = true)
                            return@collect
                        }
                    }
                }

                if (engine.audioTracks.isEmpty() && engine.subtitleTracks.isEmpty()) return@collect

                val audioLangs = engine.audioTracks.map { it.language }
                val subFormats = engine.subtitleTracks.map { it.format }
                val signature = "${audioLangs.joinToString(",")}|${subFormats.joinToString(",")}"
                if (signature == lastTrackSignature) return@collect
                lastTrackSignature = signature

                val isPluginMovie = videoUri.startsWith("kino-plugin://")
                val refinedFromDb = if (isPluginMovie) null else repository.refineVideoCategoryIfNeeded(
                    videoUri = videoUri,
                    audioLanguages = audioLangs,
                    subtitleFormats = subFormats,
                )

                val effectiveCategory = if (isPluginMovie) {
                    MediaCategory.MOVIES
                } else {
                    refinedFromDb ?: MediaClassifier.refineFromPlaybackTracks(
                        title = chromeState.value.title,
                        fileName = chromeState.value.videoItem?.fileName ?: chromeState.value.title,
                        folderName = chromeState.value.videoItem?.folderName.orEmpty(),
                        durationMs = engine.durationMs.takeIf { it > 0L } ?: (chromeState.value.videoItem?.durationMs ?: 0L),
                        sidecarSubtitleMime = chromeState.value.videoItem?.sidecarSubtitleMime,
                        sidecarSubtitleUri = chromeState.value.videoItem?.sidecarSubtitleUri,
                        audioLanguages = audioLangs,
                        subtitleFormats = subFormats,
                    )
                }

                chromeState.update { state ->
                    state.copy(
                        resolvedCategory = effectiveCategory,
                        videoItem = state.videoItem?.copy(detectedCategory = effectiveCategory),
                    )
                }
                publishLiveSession(engine.isPlaying && !engine.isBuffering, engine.playbackSpeed)
            }
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val elapsed = (nowElapsed - lastTickElapsedMs).coerceIn(0L, 1_500L)
                lastTickElapsedMs = nowElapsed

                val engine = playerSandbox.state.value
                val isActivelyWatching = engine.isPlaying && !engine.isBuffering
                if (isActivelyWatching) {
                    pendingWatchDeltaMs += elapsed
                    sessionWatchedMs += elapsed
                }

                val (pos, dur) = playerSandbox.refreshPositionSnapshot()
                if (chromeState.value.videoUri.isNotBlank()) {
                    if (nowElapsed - lastLivePublishElapsedMs >= 1_000L) {
                        lastLivePublishElapsedMs = nowElapsed
                        publishLiveSession(isActivelyWatching, engine.playbackSpeed)
                    }
                    if (nowElapsed - lastSavedAtElapsedMs >= 2_000L) {
                        lastSavedAtElapsedMs = nowElapsed
                        if (dur > 0L) {
                            persistCurrentProgress(pos, dur)
                        }
                        flushPendingWatchTime()
                    }
                }
                delay(if (chromeState.value.controlsVisible) 120L else 450L)
            }
        }
    }

    private fun publishLiveSession(isActivelyPlaying: Boolean, speed: Float) {
        val chrome = chromeState.value
        if (chrome.videoUri.isBlank()) return
        repository.updateLiveSession(
            LiveWatchSession(
                videoUri = chrome.videoUri,
                title = chrome.title.ifBlank { "Video" },
                category = chrome.resolvedCategory,
                speed = speed,
                sessionWatchedMs = sessionWatchedMs,
                isActivelyPlaying = isActivelyPlaying,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    fun toggleControlsVisibility() {
        chromeState.update { it.copy(controlsVisible = !it.controlsVisible) }
    }

    fun showControls() {
        chromeState.update { it.copy(controlsVisible = true) }
    }

    fun hideControls() {
        chromeState.update { it.copy(controlsVisible = false, activeSheet = PlayerSheet.NONE) }
    }

    fun toggleLock() {
        stopHoldSpeedBoost()
        chromeState.update {
            val nextLocked = !it.isLocked
            it.copy(
                isLocked = nextLocked,
                controlsVisible = true,
                activeSheet = PlayerSheet.NONE,
            )
        }
    }

    fun openSheet(sheet: PlayerSheet) {
        chromeState.update { it.copy(activeSheet = sheet, controlsVisible = true) }
    }

    fun closeSheet() {
        chromeState.update { it.copy(activeSheet = PlayerSheet.NONE) }
    }

    fun setPipMode(inPip: Boolean) {
        if (inPip) stopHoldSpeedBoost()
        chromeState.update {
            it.copy(
                isInPipMode = inPip,
                activeSheet = if (inPip) PlayerSheet.NONE else it.activeSheet,
            )
        }
    }

    fun togglePlayPause() {
        playerSandbox.togglePlayPause()
        val engine = playerSandbox.state.value
        publishLiveSession(engine.isPlaying && !engine.isBuffering, holdSpeedRestoreTarget ?: engine.playbackSpeed)
        persistNow()
    }

    fun seekTo(positionMs: Long) {
        playerSandbox.seekTo(positionMs)
    }

    fun seekBy(deltaMs: Long) {
        playerSandbox.seekBy(deltaMs)
    }

    fun setSpeed(speed: Float) {
        holdSpeedRestoreTarget = null
        playerSandbox.setSpeed(speed)
        val engine = playerSandbox.state.value
        chromeState.update { it.copy(isHoldSpeedActive = false) }
        publishLiveSession(engine.isPlaying && !engine.isBuffering, speed)
        persistNow()
    }

    fun startHoldSpeedBoost(configuredMultiplier: Float): Float {
        val currentBase = holdSpeedRestoreTarget ?: playerSandbox.state.value.playbackSpeed
        if (holdSpeedRestoreTarget == null) {
            holdSpeedRestoreTarget = currentBase
        }
        val target = if (currentBase < configuredMultiplier - 0.05f) {
            configuredMultiplier.coerceIn(1.25f, 2.5f)
        } else {
            (currentBase + 0.5f).coerceAtMost(2.5f)
        }
        playerSandbox.setSpeed(target)
        chromeState.update { it.copy(isHoldSpeedActive = true) }
        return target
    }

    fun stopHoldSpeedBoost() {
        val restoreTo = holdSpeedRestoreTarget ?: return
        holdSpeedRestoreTarget = null
        playerSandbox.setSpeed(restoreTo)
        chromeState.update { it.copy(isHoldSpeedActive = false) }
    }

    fun savePlayerBrightness(level: Float) {
        viewModelScope.launch { preferences.updateSavedPlayerBrightness(level) }
    }

    fun showTransientToast(message: String) {
        chromeState.update { it.copy(toastMessage = message) }
    }

    fun setAspectMode(mode: VideoAspectMode) {
        chromeState.update { it.copy(aspectMode = mode) }
    }

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        playerSandbox.selectAudioTrack(groupIndex, trackIndex)
        persistNow()
    }

    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        playerSandbox.selectSubtitleTrack(groupIndex, trackIndex)
    }

    fun disableSubtitles() {
        playerSandbox.disableSubtitles()
    }

    fun attachExternalSubtitle(subUri: Uri) {
        val videoUri = chromeState.value.videoUri.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            when (val res = repository.attachExternalSubtitle(videoUri, subUri)) {
                is SandboxResult.Success -> {
                    playerSandbox.attachExternalSubtitleAndReload(
                        subUri = res.data.uri,
                        subMime = res.data.mimeType,
                        label = res.data.label,
                    )
                    chromeState.update {
                        it.copy(
                            activeSheet = PlayerSheet.NONE,
                            toastMessage = "Subtítulo: ${res.data.label}",
                        )
                    }
                }

                is SandboxResult.IsolatedFailure -> {
                    chromeState.update { it.copy(toastMessage = res.message) }
                }
            }
        }
    }

    fun updateSubtitleScale(scale: Float) {
        viewModelScope.launch { preferences.updateSubtitleScale(scale) }
    }

    fun updateSubtitleBackdropOpacity(opacity: Float) {
        viewModelScope.launch { preferences.updateSubtitleBackdropOpacity(opacity) }
    }

    fun updateDecoderPreference(pref: DecoderPreference) {
        viewModelScope.launch {
            preferences.updateDecoderPreference(pref)
            val uri = chromeState.value.videoUri
            if (uri.isNotBlank()) {
                val prefs = preferences.resolvedSettings.first().effective
                val (pos, _) = playerSandbox.refreshPositionSnapshot()
                val engine = playerSandbox.state.value
                playerSandbox.loadMedia(
                    uriString = uri,
                    title = chromeState.value.title,
                    startPositionMs = pos,
                    speed = engine.playbackSpeed,
                    decoderPreference = prefs.decoderPreference,
                    enableDecoderFallback = prefs.enableSoftwareDecoderFallback,
                    bufferProfile = prefs.bufferProfile,
                    seekPrecisionMode = prefs.seekPrecisionMode,
                    frameRateMatchMode = prefs.frameRateMatchMode,
                    enableVideoTunneling = prefs.enableVideoTunneling,
                    enableAudioOffload = prefs.enableAudioOffload,
                )
            }
        }
    }

    fun retryWithFfmpeg() {
        playerSandbox.retryWithFfmpegFallback()
    }

    fun clearToast() {
        chromeState.update { it.copy(toastMessage = null) }
    }

    fun persistAndRelease() {
        stopHoldSpeedBoost()
        tickerJob?.cancel()
        trackObserverJob?.cancel()
        repository.clearLiveSession()
        val (pos, dur) = playerSandbox.refreshPositionSnapshot()
        val chrome = chromeState.value
        val uri = chrome.videoUri
        val engine = playerSandbox.state.value
        val category = chrome.resolvedCategory
        val deltaToFlush = pendingWatchDeltaMs
        pendingWatchDeltaMs = 0L

        if (uri.isNotBlank()) {
            supervisor.isolatedScope.launch {
                persistCurrentProgress(pos, dur, uri, engine)
                if (deltaToFlush > 0L) {
                    repository.recordWatchTime(
                        videoUri = uri,
                        title = chrome.title,
                        category = category,
                        deltaMs = deltaToFlush,
                        speed = holdSpeedRestoreTarget ?: engine.playbackSpeed,
                    )
                }
            }
        }
        playerSandbox.release()
    }

    private fun persistNow() {
        val (pos, dur) = playerSandbox.refreshPositionSnapshot()
        val uri = chromeState.value.videoUri
        val engine = playerSandbox.state.value
        if (uri.isNotBlank()) {
            viewModelScope.launch {
                persistCurrentProgress(pos, dur, uri, engine)
                flushPendingWatchTime()
            }
        }
    }

    private suspend fun flushPendingWatchTime() {
        val delta = pendingWatchDeltaMs
        if (delta <= 0L) return
        val chrome = chromeState.value
        if (chrome.videoUri.isBlank()) return
        pendingWatchDeltaMs = 0L
        repository.recordWatchTime(
            videoUri = chrome.videoUri,
            title = chrome.title,
            category = chrome.resolvedCategory,
            deltaMs = delta,
            speed = holdSpeedRestoreTarget ?: playerSandbox.state.value.playbackSpeed,
        )
    }

    private suspend fun persistCurrentProgress(
        pos: Long,
        dur: Long,
        uri: String = chromeState.value.videoUri,
        engine: PlayerEngineState = playerSandbox.state.value,
    ) {
        if (uri.isBlank()) return
        val selectedAudio = engine.audioTracks.firstOrNull { it.isSelected }?.language
        repository.savePlaybackProgress(
            videoUri = uri,
            positionMs = pos,
            durationMs = dur,
            speed = holdSpeedRestoreTarget ?: engine.playbackSpeed,
            audioLang = selectedAudio,
        )
    }

    override fun onCleared() {
        persistAndRelease()
        super.onCleared()
    }

    class Factory(
        private val repository: MediaLibraryRepository,
        private val playerSandbox: PlayerSandbox,
        private val preferences: PreferencesDataStore,
        private val supervisor: SandboxSupervisor,
        private val kinoPluginRepository: KinoPluginRepository,
        private val kinoPluginRuntime: KinoPluginRuntime,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayerViewModel(
                repository,
                playerSandbox,
                preferences,
                supervisor,
                kinoPluginRepository,
                kinoPluginRuntime,
            ) as T
        }
    }
}
