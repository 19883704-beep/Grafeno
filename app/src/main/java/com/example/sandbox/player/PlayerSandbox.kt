package com.example.sandbox.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.core.model.AudioTrackInfo
import com.example.core.model.BufferProfile
import com.example.core.model.DecoderPreference
import com.example.core.model.FrameRateMatchMode
import com.example.core.model.SeekPrecisionMode
import com.example.core.model.SubtitleTrackInfo
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxSupervisor
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class PlayerEngineState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodecLabel: String = "",
    val playbackSpeed: Float = 1.0f,
    val decoderPreference: DecoderPreference = DecoderPreference.AUTO_HARDWARE_FIRST,
    val decoderFallbackEnabled: Boolean = true,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val seekPrecisionMode: SeekPrecisionMode = SeekPrecisionMode.FAST_KEYFRAME,
    val frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
    val tunnelingEnabled: Boolean = false,
    val audioOffloadEnabled: Boolean = false,
    val audioTracks: List<AudioTrackInfo> = emptyList(),
    val subtitleTracks: List<SubtitleTrackInfo> = emptyList(),
    val subtitlesEnabled: Boolean = true,
    val activeCues: List<Cue> = emptyList(),
    val isolatedError: String? = null,
    val canRetryWithFfmpeg: Boolean = false,
    val isEnded: Boolean = false,
)

@OptIn(UnstableApi::class)
class PlayerSandbox(
    private val context: Context,
    private val supervisor: SandboxSupervisor,
) {
    private var exoPlayer: ExoPlayer? = null
    private var currentTracks: Tracks = Tracks.EMPTY
    private var currentTitle: String = ""
    private var currentUri: String = ""
    private var currentExternalSubUri: String? = null
    private var currentExternalSubMime: String? = null
    private var currentExternalSubLabel: String? = null
    private var currentMimeType: String? = null
    private var currentMediaDataSourceFactory: DataSource.Factory? = null

    private val _state = MutableStateFlow(PlayerEngineState())
    val state: StateFlow<PlayerEngineState> = _state.asStateFlow()

    private val _playerInstance = MutableStateFlow<ExoPlayer?>(null)
    val playerInstance: StateFlow<ExoPlayer?> = _playerInstance.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            _state.update {
                it.copy(
                    isReady = playbackState == Player.STATE_READY,
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isEnded = playbackState == Player.STATE_ENDED,
                    durationMs = player.duration.coerceAtLeast(0L),
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                )
            }
            if (playbackState == Player.STATE_READY) {
                supervisor.markHealthy(SandboxId.PLAYER)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize == VideoSize.UNKNOWN) return
            _state.update {
                it.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height,
                )
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            currentTracks = tracks
            parseTracks(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(activeCues = cueGroup.cues) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("PlayerSandbox", "Isolated Media3 playback error", error)
            val msg = error.localizedMessage ?: "Error al decodificar este flujo de video"
            supervisor.markDegraded(SandboxId.PLAYER, msg)
            val currentPref = _state.value.decoderPreference
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    isolatedError = msg,
                    canRetryWithFfmpeg = currentPref != DecoderPreference.FFMPEG_PREFER,
                )
            }
        }
    }

    fun ensurePlayer(
        decoderPreference: DecoderPreference,
        enableDecoderFallback: Boolean = true,
        bufferProfile: BufferProfile = BufferProfile.BALANCED,
        seekPrecisionMode: SeekPrecisionMode = SeekPrecisionMode.FAST_KEYFRAME,
        frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
        enableVideoTunneling: Boolean = false,
        enableAudioOffload: Boolean = false,
    ): ExoPlayer {
        val existing = exoPlayer
        val current = _state.value
        if (
            existing != null &&
            current.decoderPreference == decoderPreference &&
            current.decoderFallbackEnabled == enableDecoderFallback &&
            current.bufferProfile == bufferProfile &&
            current.frameRateMatchMode == frameRateMatchMode &&
            current.tunnelingEnabled == enableVideoTunneling &&
            current.audioOffloadEnabled == enableAudioOffload
        ) {
            if (current.seekPrecisionMode != seekPrecisionMode) {
                existing.setSeekParameters(seekParametersFor(seekPrecisionMode))
                _state.update { it.copy(seekPrecisionMode = seekPrecisionMode) }
            }
            return existing
        }

        releaseInternal()

        val extensionMode = when (decoderPreference) {
            DecoderPreference.AUTO_HARDWARE_FIRST -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderPreference.FFMPEG_PREFER -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderPreference.HARDWARE_ONLY -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }

        val renderersFactory = NextRenderersFactory(context)
            .setExtensionRendererMode(extensionMode)
            .setEnableDecoderFallback(enableDecoderFallback)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                bufferProfile.minBufferMs,
                bufferProfile.maxBufferMs,
                bufferProfile.startPlayMs,
                bufferProfile.rebufferMs,
            )
            .setPrioritizeTimeOverSizeThresholds(bufferProfile.prioritizeTimeOverSize)
            .build()

        val trackSelector = DefaultTrackSelector(context).apply {
            val builder = buildUponParameters()
                .setTunnelingEnabled(enableVideoTunneling)
            if (enableAudioOffload) {
                builder.setAudioOffloadPreferences(
                    AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                        .build(),
                )
            }
            setParameters(builder)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val frameRateStrategy = when (frameRateMatchMode) {
            FrameRateMatchMode.SEAMLESS_ONLY -> C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            FrameRateMatchMode.OFF -> C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        }

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setTrackSelector(trackSelector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setVideoChangeFrameRateStrategy(frameRateStrategy)
            .build()
            .apply {
                setSeekParameters(seekParametersFor(seekPrecisionMode))
                addListener(playerListener)
            }

        exoPlayer = player
        _playerInstance.value = player
        _state.update {
            it.copy(
                decoderPreference = decoderPreference,
                decoderFallbackEnabled = enableDecoderFallback,
                bufferProfile = bufferProfile,
                seekPrecisionMode = seekPrecisionMode,
                frameRateMatchMode = frameRateMatchMode,
                tunnelingEnabled = enableVideoTunneling,
                audioOffloadEnabled = enableAudioOffload,
                isolatedError = null,
            )
        }

        return player
    }

    fun updateSeekPrecision(mode: SeekPrecisionMode) {
        exoPlayer?.setSeekParameters(seekParametersFor(mode))
        _state.update { it.copy(seekPrecisionMode = mode) }
    }

    private fun seekParametersFor(mode: SeekPrecisionMode): SeekParameters = when (mode) {
        SeekPrecisionMode.FAST_KEYFRAME -> SeekParameters.CLOSEST_SYNC
        SeekPrecisionMode.EXACT_FRAME -> SeekParameters.EXACT
    }

    fun loadMedia(
        uriString: String,
        title: String,
        startPositionMs: Long,
        speed: Float,
        decoderPreference: DecoderPreference,
        enableDecoderFallback: Boolean = true,
        bufferProfile: BufferProfile = BufferProfile.BALANCED,
        seekPrecisionMode: SeekPrecisionMode = SeekPrecisionMode.FAST_KEYFRAME,
        frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
        enableVideoTunneling: Boolean = false,
        enableAudioOffload: Boolean = false,
        externalSubtitleUri: String? = null,
        externalSubtitleMime: String? = null,
        externalSubtitleLabel: String? = null,
        mimeType: String? = null,
        mediaDataSourceFactory: DataSource.Factory? = null,
    ) {
        try {
            currentUri = uriString
            currentTitle = title
            currentExternalSubUri = externalSubtitleUri
            currentExternalSubMime = externalSubtitleMime
            currentExternalSubLabel = externalSubtitleLabel ?: "Subtítulo externo"
            currentMimeType = mimeType
            currentMediaDataSourceFactory = mediaDataSourceFactory

            val player = ensurePlayer(
                decoderPreference = decoderPreference,
                enableDecoderFallback = enableDecoderFallback,
                bufferProfile = bufferProfile,
                seekPrecisionMode = seekPrecisionMode,
                frameRateMatchMode = frameRateMatchMode,
                enableVideoTunneling = enableVideoTunneling,
                enableAudioOffload = enableAudioOffload,
            )
            val mediaItem = buildMediaItem(
                uriString = uriString,
                title = title,
                externalSubtitleUri = externalSubtitleUri,
                externalSubtitleMime = externalSubtitleMime,
                externalSubtitleLabel = currentExternalSubLabel,
                mimeType = mimeType,
            )

            _state.update {
                it.copy(
                    isolatedError = null,
                    isEnded = false,
                    activeCues = emptyList(),
                    playbackSpeed = speed,
                )
            }

            if (mediaDataSourceFactory == null) {
                player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
            } else {
                val mediaSourceFactory = DefaultMediaSourceFactory(
                    DefaultDataSource.Factory(context, mediaDataSourceFactory),
                )
                player.setMediaSource(
                    mediaSourceFactory.createMediaSource(mediaItem),
                    startPositionMs.coerceAtLeast(0L),
                )
            }
            player.setPlaybackSpeed(speed)
            player.prepare()
            player.playWhenReady = true
            supervisor.markHealthy(SandboxId.PLAYER)
        } catch (t: Throwable) {
            val msg = t.localizedMessage ?: "No se pudo inicializar la reproducción"
            supervisor.markDegraded(SandboxId.PLAYER, msg)
            _state.update {
                it.copy(
                    isolatedError = msg,
                    canRetryWithFfmpeg = decoderPreference != DecoderPreference.FFMPEG_PREFER,
                )
            }

        }
    }

    fun reportPlaybackError(message: String) {
        supervisor.markDegraded(SandboxId.PLAYER, message)
        _state.update {
            it.copy(
                isolatedError = message,
                canRetryWithFfmpeg = false,
            )
        }
    }

    fun retryWithFfmpegFallback() {
        val uri = currentUri.takeIf { it.isNotBlank() } ?: return
        val resumePos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
        loadMedia(
            uriString = uri,
            title = currentTitle,
            startPositionMs = resumePos,
            speed = _state.value.playbackSpeed,
            decoderPreference = DecoderPreference.FFMPEG_PREFER,
            bufferProfile = _state.value.bufferProfile,
            enableVideoTunneling = false,
            enableAudioOffload = false,
            externalSubtitleUri = currentExternalSubUri,
            externalSubtitleMime = currentExternalSubMime,
            externalSubtitleLabel = currentExternalSubLabel,
            mimeType = currentMimeType,
            mediaDataSourceFactory = currentMediaDataSourceFactory,
        )
    }

    fun attachExternalSubtitleAndReload(subUri: String, subMime: String, label: String) {
        val uri = currentUri.takeIf { it.isNotBlank() } ?: return
        val resumePos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
        val wasPlaying = exoPlayer?.isPlaying ?: true
        currentExternalSubUri = subUri
        currentExternalSubMime = subMime
        currentExternalSubLabel = label

        val player = exoPlayer ?: return
        val item = buildMediaItem(uri, currentTitle, subUri, subMime, label)
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        val sourceFactory = currentMediaDataSourceFactory
        if (sourceFactory == null) {
            player.setMediaItem(item, resumePos)
        } else {
            player.setMediaSource(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(context, sourceFactory))
                    .createMediaSource(item),
                resumePos,
            )
        }
        player.prepare()
        player.playWhenReady = wasPlaying
        _state.update { it.copy(subtitlesEnabled = true) }
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
        }
    }

    fun play() {
        exoPlayer?.play()
    }

    fun pause() {
        exoPlayer?.pause()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val clamped = positionMs.coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        val target = (player.currentPosition + deltaMs).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        exoPlayer?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun refreshPositionSnapshot(): Pair<Long, Long> {
        val player = exoPlayer ?: return _state.value.positionMs to _state.value.durationMs
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = pos, durationMs = dur) }
        return pos to dur
    }

    fun selectAudioTrack(groupIndex: Int, trackIndex: Int) {
        val player = exoPlayer ?: return
        val groups = currentTracks.groups
        if (groupIndex !in groups.indices) return
        val mediaGroup = groups[groupIndex].mediaTrackGroup
        val override = TrackSelectionOverride(mediaGroup, listOf(trackIndex))
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(override)
            .build()
    }

    fun selectSubtitleTrack(groupIndex: Int, trackIndex: Int) {
        val player = exoPlayer ?: return
        val groups = currentTracks.groups
        if (groupIndex !in groups.indices) return
        val mediaGroup = groups[groupIndex].mediaTrackGroup
        val override = TrackSelectionOverride(mediaGroup, listOf(trackIndex))
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(override)
            .build()
        _state.update { it.copy(subtitlesEnabled = true) }
    }

    fun disableSubtitles() {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        _state.update { it.copy(subtitlesEnabled = false, activeCues = emptyList()) }
    }

    fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        runCatching {
            exoPlayer?.removeListener(playerListener)
            exoPlayer?.release()
        }
        exoPlayer = null
        _playerInstance.value = null
        _state.update {
            it.copy(
                isReady = false,
                isPlaying = false,
                isBuffering = false,
                activeCues = emptyList(),
            )
        }
    }

    private fun buildMediaItem(
        uriString: String,
        title: String,
        externalSubtitleUri: String?,
        externalSubtitleMime: String?,
        externalSubtitleLabel: String?,
        mimeType: String? = null,
    ): MediaItem {
        val builder = MediaItem.Builder()
            .setUri(Uri.parse(uriString))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .build(),
            )
        if (!mimeType.isNullOrBlank()) builder.setMimeType(mimeType)

        if (!externalSubtitleUri.isNullOrBlank() && !externalSubtitleMime.isNullOrBlank()) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(externalSubtitleUri))
                .setMimeType(externalSubtitleMime)
                .setLabel(externalSubtitleLabel ?: "Subtítulo externo")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    private fun parseTracks(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackInfo>()
        val subList = mutableListOf<SubtitleTrackInfo>()
        var detectedVideoCodec = ""

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until group.length) {
                        if (group.isTrackSelected(i)) {
                            val fmt = group.getTrackFormat(i)
                            detectedVideoCodec = humanCodec(fmt.sampleMimeType, fmt.codecs)
                        }
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        val lang = formatLanguage(fmt.language)
                        val codec = humanCodec(fmt.sampleMimeType, fmt.codecs)
                        val ch = fmt.channelCount.coerceAtLeast(0)
                        val chLabel = when (ch) {
                            1 -> "Mono"
                            2 -> "Estéreo"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> if (ch > 0) "${ch}ch" else ""
                        }
                        val label = fmt.label?.takeIf { it.isNotBlank() }
                            ?: listOf(lang, codec, chLabel).filter { it.isNotBlank() }.joinToString(" • ")
                        audioList.add(
                            AudioTrackInfo(
                                groupIndex = groupIdx,
                                trackIndex = i,
                                label = label.ifBlank { "Pista ${audioList.size + 1}" },
                                language = lang,
                                codec = codec,
                                channels = ch,
                                isSelected = group.isTrackSelected(i),
                            ),
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        val lang = formatLanguage(fmt.language)
                        val formatLabel = humanSubtitleFormat(fmt.sampleMimeType)
                        val label = fmt.label?.takeIf { it.isNotBlank() }
                            ?: listOf(lang, formatLabel).filter { it.isNotBlank() }.joinToString(" • ")
                        subList.add(
                            SubtitleTrackInfo(
                                groupIndex = groupIdx,
                                trackIndex = i,
                                label = label.ifBlank { "Subtítulo ${subList.size + 1}" },
                                language = lang,
                                format = formatLabel,
                                isSelected = group.isTrackSelected(i),
                                isExternal = fmt.id?.contains("external") == true ||
                                    fmt.label == currentExternalSubLabel,
                            ),
                        )
                    }
                }
            }
        }

        _state.update {
            it.copy(
                audioTracks = audioList,
                subtitleTracks = subList,
                videoCodecLabel = detectedVideoCodec,
            )
        }
    }

    private fun formatLanguage(code: String?): String {
        if (code.isNullOrBlank() || code == "und") return "Desconocido"
        val loc = Locale.forLanguageTag(code)
        val name = loc.getDisplayLanguage(Locale("es"))
        return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("es")) else it.toString() }
            .ifBlank { code.uppercase() }
    }

    private fun humanCodec(mime: String?, codecs: String?): String {
        val raw = (mime ?: codecs ?: "").lowercase()
        return when {
            "hevc" in raw || "hvc1" in raw || "hev1" in raw -> "HEVC"
            "av01" in raw || "av1" in raw -> "AV1"
            "vp9" in raw || "vp09" in raw -> "VP9"
            "avc" in raw || "h264" in raw -> "H.264"
            "eac3" in raw || "ec-3" in raw -> "EAC3"
            "ac3" in raw || "ac-3" in raw -> "AC3"
            "dts" in raw -> "DTS"
            "truehd" in raw -> "TrueHD"
            "opus" in raw -> "Opus"
            "flac" in raw -> "FLAC"
            "mp4a" in raw || "aac" in raw -> "AAC"
            "vorbis" in raw -> "Vorbis"
            else -> mime?.substringAfter('/')?.uppercase() ?: ""
        }
    }

    private fun humanSubtitleFormat(mime: String?): String {
        val raw = (mime ?: "").lowercase()
        return when {
            "subrip" in raw || "srt" in raw -> "SRT"
            "vtt" in raw -> "VTT"
            "ssa" in raw || "ass" in raw -> "ASS/SSA"
            "pgs" in raw -> "PGS"
            "tx3g" in raw -> "MP4 Text"
            else -> raw.substringAfter('/').uppercase().ifBlank { "TXT" }
        }
    }
}
