package com.example.ui.player

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.core.model.PlayerOrientationMode
import com.example.core.model.VideoAspectMode
import com.example.core.util.FormatUtils
import com.example.sandbox.pip.PipCoordinator
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.NetflixRed
import com.example.ui.theme.NetflixSurface
import com.example.ui.theme.NetflixSurfaceElevated
import com.example.ui.theme.NetflixTrackInactive
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    videoUri: String,
    pluginId: String? = null,
    pluginRef: String? = null,
    pluginTitle: String? = null,
    viewModel: PlayerViewModel,
    isInPipMode: Boolean,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findComponentActivity() }
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val player by viewModel.playerInstance.collectAsStateWithLifecycle()
    var manualOrientationOverride by remember(videoUri, state.settings.orientationMode) {
        mutableStateOf<Int?>(null)
    }
    var lockPillVisible by remember(videoUri) { mutableStateOf(true) }
    var isPressingUnlock by remember { mutableStateOf(false) }

    LaunchedEffect(videoUri, pluginId, pluginRef, pluginTitle) {
        if (pluginId != null && pluginRef != null) {
            viewModel.startPluginMovie(pluginId, pluginRef, pluginTitle.orEmpty())
        } else {
            viewModel.startVideo(videoUri)
        }
    }

    LaunchedEffect(isInPipMode) {
        viewModel.setPipMode(isInPipMode)
    }

    LaunchedEffect(
        state.settings.orientationMode,
        videoUri,
        isInPipMode,
        state.engine.videoWidth,
        state.engine.videoHeight,
        state.videoItem?.width,
        state.videoItem?.height,
        manualOrientationOverride,
    ) {
        if (isInPipMode) return@LaunchedEffect
        val override = manualOrientationOverride
        if (override != null) {
            activity?.requestedOrientation = override
            return@LaunchedEffect
        }
        activity?.let { act ->
            act.requestedOrientation = when (state.settings.orientationMode) {
                PlayerOrientationMode.AUTO_BY_VIDEO -> {
                    val w = state.engine.videoWidth.takeIf { it > 0 } ?: (state.videoItem?.width ?: 0)
                    val h = state.engine.videoHeight.takeIf { it > 0 } ?: (state.videoItem?.height ?: 0)
                    when {
                        h > w && w > 0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        w > 0 && h > 0 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }
                PlayerOrientationMode.AUTO_SENSOR -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                PlayerOrientationMode.LANDSCAPE_LOCK -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                PlayerOrientationMode.PORTRAIT_LOCK -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
        }
    }

    LaunchedEffect(state.isLocked) {
        if (state.isLocked) {
            lockPillVisible = true
        }
    }

    LaunchedEffect(state.isLocked, lockPillVisible, state.settings.autoHideLockPill, isPressingUnlock) {
        if (state.isLocked && lockPillVisible && state.settings.autoHideLockPill && !isPressingUnlock) {
            delay(2200L)
            lockPillVisible = false
        }
    }

    LaunchedEffect(
        state.controlsVisible,
        state.engine.isPlaying,
        state.activeSheet,
        state.isLocked,
        state.settings.hudAutoHideMs,
    ) {
        if (state.controlsVisible && state.engine.isPlaying && state.activeSheet == PlayerSheet.NONE && !state.isLocked) {
            delay(state.settings.hudAutoHideMs.coerceIn(1500L, 8000L))
            viewModel.hideControls()
        }
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2400L)
            viewModel.clearToast()
        }
    }

    DisposableEffect(activity, state.controlsVisible, state.isLocked, state.isInPipMode) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (!state.controlsVisible || state.isLocked || state.isInPipMode) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val lp = act.window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window.attributes = lp
                val controller = WindowCompat.getInsetsController(act.window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            viewModel.persistAndRelease()
        }
    }

    val externalSubLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { subUri: Uri? ->
        subUri?.let { viewModel.attachExternalSubtitle(it) }
    }

    BackHandler {
        if (state.activeSheet != PlayerSheet.NONE) {
            viewModel.closeSheet()
        } else if (state.isLocked) {
            if (state.settings.requireLongPressToUnlock) {
                lockPillVisible = true
                viewModel.showTransientToast("Mantén pulsado el candado para desbloquear")
            } else {
                viewModel.toggleLock()
            }
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            viewModel.persistAndRelease()
            onNavigateBack()
        }
    }

    var gestureType by remember { mutableStateOf(GestureHudType.NONE) }
    var gestureLevel by remember { mutableFloatStateOf(0f) }
    var seekPreviewTargetMs by remember { mutableLongStateOf(0L) }
    var seekPreviewDeltaMs by remember { mutableLongStateOf(0L) }
    var gesturePlayPausePlaying by remember { mutableStateOf(true) }
    var pinchZoomScale by remember(videoUri) { mutableFloatStateOf(1.0f) }
    var isScrubbingBar by remember { mutableStateOf(false) }
    var scrubberPositionMs by remember { mutableLongStateOf(0L) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    var userModifiedBrightness by remember(videoUri) { mutableStateOf(false) }
    var currentBrightness by remember(videoUri) {
        val saved = state.settings.savedPlayerBrightness
        val initial = if (state.settings.rememberLastBrightness && saved in 0.02f..1.0f) {
            saved
        } else {
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }?.coerceIn(0.02f, 1.0f)
                ?: runCatching {
                    AndroidSettings.System.getInt(
                        context.contentResolver,
                        AndroidSettings.System.SCREEN_BRIGHTNESS,
                        140,
                    ) / 255f
                }.getOrDefault(0.55f).coerceIn(0.08f, 1.0f)
        }
        mutableFloatStateOf(initial)
    }

    fun applyBrightness(level: Float, markUserModified: Boolean = true) {
        val clamped = level.coerceIn(0.02f, 1.0f)
        if (markUserModified) userModifiedBrightness = true
        currentBrightness = clamped
        activity?.window?.let { w ->
            val lp = w.attributes
            lp.screenBrightness = clamped
            w.attributes = lp
        }
    }

    LaunchedEffect(videoUri, state.settings.rememberLastBrightness, state.settings.savedPlayerBrightness) {
        val saved = state.settings.savedPlayerBrightness
        if (!userModifiedBrightness && state.settings.rememberLastBrightness && saved in 0.02f..1.0f) {
            applyBrightness(saved, markUserModified = false)
        }
    }

    var playerRect by remember { mutableStateOf<Rect?>(null) }

    val visualConfig = LocalLumaVisualConfig.current
    val playerAccent = if (state.settings.useGlobalAccentInPlayer) {
        visualConfig.accentColor
    } else {
        NetflixRed
    }

    LaunchedEffect(
        state.engine.isPlaying,
        state.engine.videoWidth,
        state.engine.videoHeight,
        playerRect,
        state.settings.autoEnterPipOnLeave,
        state.settings.seekStepSeconds,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            val params = PipCoordinator.buildParams(
                context = activity,
                isPlaying = state.engine.isPlaying,
                videoWidth = state.engine.videoWidth,
                videoHeight = state.engine.videoHeight,
                sourceRect = playerRect,
                autoEnterEnabled = state.engine.isPlaying && state.settings.autoEnterPipOnLeave,
                seekStepSeconds = state.settings.seekStepSeconds,
            )
            runCatching { activity.setPictureInPictureParams(params) }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val boxWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // 1. Hardware 120FPS Video Surface Plane
        val currentPlayer = player
        if (currentPlayer != null) {
            val contentScale = when (state.aspectMode) {
                VideoAspectMode.FIT -> ContentScale.Fit
                VideoAspectMode.FILL -> ContentScale.Crop
                VideoAspectMode.ZOOM -> ContentScale.Crop
                VideoAspectMode.RATIO_16_9 -> ContentScale.FillBounds
                VideoAspectMode.RATIO_21_9 -> ContentScale.FillBounds
            }
            val aspectModifier = when (state.aspectMode) {
                VideoAspectMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
                VideoAspectMode.RATIO_21_9 -> Modifier.aspectRatio(21f / 9f)
                else -> Modifier.fillMaxSize()
            }

            val surfaceType = if (state.engine.tunnelingEnabled) {
                SURFACE_TYPE_SURFACE_VIEW
            } else {
                SURFACE_TYPE_TEXTURE_VIEW
            }
            val zoomScale = if (surfaceType == SURFACE_TYPE_TEXTURE_VIEW) {
                val baseAspectZoom = if (state.aspectMode == VideoAspectMode.ZOOM) 1.18f else 1.0f
                (baseAspectZoom * pinchZoomScale).coerceIn(1.0f, 2.8f)
            } else {
                1.0f
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .then(aspectModifier)
                    .clipToBounds()
                    .onGloballyPositioned { coords ->
                        val bounds = coords.boundsInWindow()
                        playerRect = Rect(
                            bounds.left.toInt(),
                            bounds.top.toInt(),
                            bounds.right.toInt(),
                            bounds.bottom.toInt(),
                        )
                    },
            ) {
                ContentFrame(
                    player = currentPlayer,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                        },
                    surfaceType = surfaceType,
                    contentScale = contentScale,
                )
            }
        }

        // 2. Subtitle Overlay (Clean Cinema Cues)
        if (state.engine.subtitlesEnabled && state.engine.activeCues.isNotEmpty()) {
            val targetSubtitleBottom = when {
                state.isInPipMode -> 16.dp
                state.activeSheet == PlayerSheet.AUDIO_SUBTITLES ||
                    state.activeSheet == PlayerSheet.AUDIO ||
                    state.activeSheet == PlayerSheet.SUBTITLES -> 178.dp
                state.activeSheet != PlayerSheet.NONE -> 150.dp
                state.controlsVisible -> 128.dp
                else -> 28.dp
            }
            val animatedSubtitleBottom by animateDpAsState(
                targetValue = targetSubtitleBottom,
                animationSpec = LumaTransitions.dpSpec(visualConfig, baseMs = 200),
                label = "subtitle_bottom_clearance",
            )
            SubtitleCuesOverlay(
                cues = state.engine.activeCues,
                textScale = state.settings.subtitleTextScale,
                backdropOpacity = state.settings.subtitleBackdropOpacity,
                isInPip = state.isInPipMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        bottom = animatedSubtitleBottom,
                        start = 28.dp,
                        end = 28.dp,
                    ),
            )
        }

        // 3. Unified Low-Latency Gesture Engine (Hold 2x, Pinch Zoom, Cumulative Double-Tap, Drag & Safe Lock Tap)
        if (!state.isInPipMode) {
            UnifiedPlayerGestureLayer(
                videoUri = videoUri,
                isLocked = state.isLocked,
                boxWidthPx = boxWidthPx,
                boxHeightPx = boxHeightPx,
                durationMs = state.engine.durationMs,
                currentPositionMs = state.engine.positionMs,
                isPlayingNow = state.engine.isPlaying,
                tunnelingEnabled = state.engine.tunnelingEnabled,
                settings = state.settings,
                currentBrightness = currentBrightness,
                maxVolume = maxVolume,
                audioManager = audioManager,
                pinchZoomScale = pinchZoomScale,
                onPinchZoomChange = { nextScale -> pinchZoomScale = nextScale },
                onBrightnessDrag = { next -> applyBrightness(next) },
                onBrightnessCommit = { level ->
                    if (state.settings.rememberLastBrightness) {
                        viewModel.savePlayerBrightness(level)
                    }
                },
                onSeekDragCommit = { targetMs -> viewModel.seekTo(targetMs) },
                onDoubleTapSeek = { deltaMs -> viewModel.seekBy(deltaMs) },
                onDoubleTapPlayPause = viewModel::togglePlayPause,
                onSingleTapUnlocked = viewModel::toggleControlsVisibility,
                onLockedTap = {
                    lockPillVisible = if (state.settings.autoHideLockPill) true else !lockPillVisible
                },
                onHoldSpeedStart = {
                    viewModel.startHoldSpeedBoost(state.settings.holdSpeedMultiplier)
                },
                onHoldSpeedEnd = {
                    viewModel.stopHoldSpeedBoost()
                },
                onShowTunnelingZoomNotice = {
                    viewModel.showTransientToast("Zoom libre limitado por Video Tunneling en Motor")
                },
                onHudStateChange = { type, level, targetMs, deltaMs, playPausePlaying ->
                    gestureType = type
                    gestureLevel = level
                    seekPreviewTargetMs = targetMs
                    seekPreviewDeltaMs = deltaMs
                    gesturePlayPausePlaying = playPausePlaying
                },
            )
        }

        LaunchedEffect(gestureType, seekPreviewTargetMs, seekPreviewDeltaMs, gestureLevel, gesturePlayPausePlaying) {
            when (gestureType) {
                GestureHudType.SEEK -> {
                    delay(880L)
                    gestureType = GestureHudType.NONE
                }

                GestureHudType.ZOOM -> {
                    delay(760L)
                    gestureType = GestureHudType.NONE
                }

                GestureHudType.PLAY_PAUSE -> {
                    delay(650L)
                    gestureType = GestureHudType.NONE
                }

                else -> Unit
            }
        }

        // 4. Active Accent Buffering Spinner
        if (state.engine.isBuffering && state.engine.isolatedError == null) {
            CircularProgressIndicator(
                color = playerAccent,
                strokeWidth = 3.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp),
            )
        }

        // 4.5 Hold-to-Speed Floating Badge
        HoldSpeedFloatingBadge(
            visible = state.isHoldSpeedActive && !state.isInPipMode,
            speed = state.engine.playbackSpeed,
            accentColor = playerAccent,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 18.dp),
        )

        // 5. Minimalist Gesture Feedback Overlay
        AnimatedVisibility(
            visible = gestureType != GestureHudType.NONE && !state.isInPipMode,
            enter = LumaTransitions.overlayEnter(visualConfig),
            exit = LumaTransitions.overlayExit(visualConfig),
            modifier = Modifier.align(Alignment.Center),
        ) {
            PlayerGestureHudCard(
                type = gestureType,
                level = gestureLevel,
                seekTargetMs = seekPreviewTargetMs,
                seekDeltaMs = seekPreviewDeltaMs,
                isPlayingAfterToggle = gesturePlayPausePlaying,
                accentColor = playerAccent,
            )
        }

        // 6. Subtle Top Toast Feedback
        AnimatedVisibility(
            visible = state.toastMessage != null && !state.isInPipMode,
            enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 160)) + slideInVertically { -it },
            exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 150)) + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 60.dp),
        ) {
            state.toastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = NetflixSurfaceElevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // 7. Safe Discrete Lock Mode Bottom Pill
        SafeLockPill(
            visible = state.isLocked && lockPillVisible && !state.isInPipMode,
            requireLongPress = state.settings.requireLongPressToUnlock,
            accentColor = playerAccent,
            onPressingStateChange = { holding -> isPressingUnlock = holding },
            onUnlock = {
                if (state.settings.enablePlayerHaptics) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                viewModel.toggleLock()
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 28.dp),
        )

        // 8. Authentic Netflix Player HUD Overlay (hidden while a bottom action sheet is open)
        AnimatedVisibility(
            visible = state.controlsVisible &&
                !state.isLocked &&
                !state.isInPipMode &&
                state.engine.isolatedError == null &&
                state.activeSheet == PlayerSheet.NONE,
            enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 190)),
            exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.78f),
                            0.25f to Color.Black.copy(alpha = 0.34f),
                            0.70f to Color.Black.copy(alpha = 0.36f),
                            1.0f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            ) {
                // Top Bar: Back + Clean Title + Rotate + PiP
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            viewModel.persistAndRelease()
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("player_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )

                    IconButton(
                        onClick = {
                            activity?.let { act ->
                                val isLandscape = act.resources.configuration.orientation ==
                                    Configuration.ORIENTATION_LANDSCAPE
                                val target = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                                manualOrientationOverride = target
                                act.requestedOrientation = target
                            }
                        },
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = "Rotar pantalla",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(
                            onClick = {
                                activity?.let { act ->
                                    val params = PipCoordinator.buildParams(
                                        context = act,
                                        isPlaying = state.engine.isPlaying,
                                        videoWidth = state.engine.videoWidth,
                                        videoHeight = state.engine.videoHeight,
                                        sourceRect = playerRect,
                                        autoEnterEnabled = state.engine.isPlaying && state.settings.autoEnterPipOnLeave,
                                        seekStepSeconds = state.settings.seekStepSeconds,
                                    )
                                    act.enterPictureInPictureMode(params)
                                }
                            },
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("pip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_pip),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // Left Edge Vertical Brightness Slider
                NetflixBrightnessSlider(
                    brightness = currentBrightness,
                    accentColor = playerAccent,
                    onBrightnessChange = { next -> applyBrightness(next) },
                    onBrightnessCommit = {
                        if (state.settings.rememberLastBrightness) {
                            viewModel.savePlayerBrightness(currentBrightness)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 24.dp),
                )

                // Center Netflix Transport Controls (No circles/boxes, pure crisp white icons)
                val stepSec = state.settings.seekStepSeconds.coerceIn(5, 60)
                val stepMs = stepSec * 1000L
                val isTen = stepSec == 10
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(38.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NetflixTransportIcon(
                        icon = if (isTen) Icons.Rounded.Replay10 else Icons.Rounded.FastRewind,
                        contentDescription = "Retroceder $stepSec segundos",
                        badgeLabel = if (isTen) null else "-${stepSec}s",
                        iconSize = 42.dp,
                        touchSize = 62.dp,
                        testTag = "seek_back_button",
                        onClick = { viewModel.seekBy(-stepMs) },
                    )

                    NetflixTransportIcon(
                        icon = if (state.engine.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_pause),
                        badgeLabel = null,
                        iconSize = 62.dp,
                        touchSize = 76.dp,
                        testTag = "play_pause_button",
                        onClick = viewModel::togglePlayPause,
                    )

                    NetflixTransportIcon(
                        icon = if (isTen) Icons.Rounded.Forward10 else Icons.Rounded.FastForward,
                        contentDescription = "Avanzar $stepSec segundos",
                        badgeLabel = if (isTen) null else "+${stepSec}s",
                        iconSize = 42.dp,
                        touchSize = 62.dp,
                        testTag = "seek_forward_button",
                        onClick = { viewModel.seekBy(stepMs) },
                    )
                }

                // Bottom Deck: Thin Netflix Red Scrubber + 4 Minimal White Action Buttons
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val totalDuration = state.engine.durationMs.coerceAtLeast(1L)
                    val displayedPos = if (isScrubbingBar) scrubberPositionMs else state.engine.positionMs
                    val remainingMs = (totalDuration - displayedPos).coerceAtLeast(0L)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = FormatUtils.formatDuration(displayedPos),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = 0.92f),
                        )

                        NetflixTimelineScrubber(
                            positionMs = displayedPos,
                            durationMs = totalDuration,
                            isScrubbing = isScrubbingBar,
                            accentColor = playerAccent,
                            onScrub = { targetMs ->
                                isScrubbingBar = true
                                scrubberPositionMs = targetMs
                            },
                            onScrubFinished = { targetMs ->
                                viewModel.seekTo(targetMs)
                                isScrubbingBar = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_scrubber"),
                        )

                        Text(
                            text = "-${FormatUtils.formatDuration(remainingMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val speedStr = if (abs(state.engine.playbackSpeed - 1.0f) < 0.01f) {
                            stringResource(R.string.player_speed_label)
                        } else {
                            String.format(Locale.US, "Velocidad (%.2gx)", state.engine.playbackSpeed)
                        }
                        NetflixBottomAction(
                            icon = Icons.Rounded.Speed,
                            label = speedStr,
                            testTag = "speed_button",
                            onClick = { viewModel.openSheet(PlayerSheet.SPEED) },
                        )

                        NetflixBottomAction(
                            icon = Icons.Rounded.LockOpen,
                            label = stringResource(R.string.player_lock),
                            testTag = "lock_controls_button",
                            onClick = {
                                if (state.settings.enablePlayerHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                viewModel.toggleLock()
                            },
                        )

                        NetflixBottomAction(
                            icon = Icons.Rounded.Subtitles,
                            label = stringResource(R.string.player_audio_subtitles),
                            testTag = "audio_subtitles_button",
                            onClick = { viewModel.openSheet(PlayerSheet.AUDIO_SUBTITLES) },
                        )

                        val aspectLabel = if (pinchZoomScale > 1.03f) {
                            "${state.aspectMode.label} · ${(pinchZoomScale * 100).toInt()}%"
                        } else {
                            state.aspectMode.label
                        }
                        NetflixBottomAction(
                            icon = Icons.Rounded.AspectRatio,
                            label = aspectLabel,
                            testTag = "aspect_button",
                            onClick = { viewModel.openSheet(PlayerSheet.ASPECT) },
                        )
                    }
                }
            }
        }

        // 9. Isolated Player Error Recovery Card
        state.engine.isolatedError?.let { errorMsg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = NetflixSurface,
                    modifier = Modifier.widthIn(max = 460.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = CoralAlert,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = stringResource(R.string.error_player_playback),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.engine.canRetryWithFfmpeg) {
                                Button(
                                    onClick = viewModel::retryWithFfmpeg,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NetflixRed,
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(stringResource(R.string.retry_software_decode))
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                    viewModel.persistAndRelease()
                                    onNavigateBack()
                                },
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("Volver", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 10. Non-Invasive Bottom-Docked Cinema Action Panels
        AnimatedVisibility(
            visible = state.activeSheet != PlayerSheet.NONE && !state.isInPipMode,
            enter = LumaTransitions.overlayEnter(visualConfig),
            exit = LumaTransitions.overlayExit(visualConfig),
            modifier = Modifier.fillMaxSize(),
        ) {
            val scrimInteraction = remember { MutableInteractionSource() }
            val panelInteraction = remember { MutableInteractionSource() }
            val panelMaxWidth = when (state.activeSheet) {
                PlayerSheet.SPEED -> 380.dp
                PlayerSheet.ASPECT, PlayerSheet.SETTINGS -> 400.dp
                PlayerSheet.AUDIO_SUBTITLES, PlayerSheet.AUDIO, PlayerSheet.SUBTITLES -> 460.dp
                PlayerSheet.NONE -> 380.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.08f),
                            1.0f to Color.Black.copy(alpha = 0.58f),
                        ),
                    )
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        onClick = viewModel::closeSheet,
                    ),
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .widthIn(max = panelMaxWidth)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = panelInteraction,
                            indication = null,
                            onClick = {},
                        ),
                    shape = RoundedCornerShape(14.dp),
                    color = NetflixSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f)),
                    shadowElevation = 18.dp,
                ) {
                    when (state.activeSheet) {
                        PlayerSheet.AUDIO,
                        PlayerSheet.SUBTITLES,
                        PlayerSheet.AUDIO_SUBTITLES,
                        -> AudioAndSubtitlesSheetContent(
                            audioTracks = state.engine.audioTracks,
                            subtitleTracks = state.engine.subtitleTracks,
                            subtitlesEnabled = state.engine.subtitlesEnabled,
                            settings = state.settings,
                            accentColor = playerAccent,
                            onSelectAudioTrack = { g, t -> viewModel.selectAudioTrack(g, t) },
                            onSelectSubtitleTrack = { g, t -> viewModel.selectSubtitleTrack(g, t) },
                            onDisableSubtitles = viewModel::disableSubtitles,
                            onLoadExternalSubtitle = { externalSubLauncher.launch(arrayOf("*/*")) },
                            onChangeScale = viewModel::updateSubtitleScale,
                            onChangeBackdrop = viewModel::updateSubtitleBackdropOpacity,
                            onClose = viewModel::closeSheet,
                        )

                        PlayerSheet.SPEED -> SpeedSheetContent(
                            currentSpeed = state.engine.playbackSpeed,
                            accentColor = playerAccent,
                            onSelectSpeed = viewModel::setSpeed,
                            onClose = viewModel::closeSheet,
                        )

                        PlayerSheet.ASPECT,
                        PlayerSheet.SETTINGS,
                        -> AspectAndDecoderSheetContent(
                            aspectMode = state.aspectMode,
                            decoderPreference = state.settings.decoderPreference,
                            accentColor = playerAccent,
                            onSelectAspect = {
                                pinchZoomScale = 1.0f
                                viewModel.setAspectMode(it)
                            },
                            onSelectDecoder = {
                                viewModel.updateDecoderPreference(it)
                                viewModel.closeSheet()
                            },
                            onClose = viewModel::closeSheet,
                        )

                        PlayerSheet.NONE -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixTransportIcon(
    icon: ImageVector,
    contentDescription: String,
    badgeLabel: String? = null,
    iconSize: androidx.compose.ui.unit.Dp,
    touchSize: androidx.compose.ui.unit.Dp,
    testTag: String,
    onClick: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 140, dampingRatio = 0.72f, stiffness = Spring.StiffnessHigh),
        label = "transport_scale",
    )

    Column(
        modifier = Modifier
            .sizeIn(minWidth = touchSize, minHeight = touchSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
        if (badgeLabel != null) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

@Composable
private fun NetflixBottomAction(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun NetflixTimelineScrubber(
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    accentColor: Color,
    onScrub: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var draggingActive by remember { mutableStateOf(false) }
    var latestTargetMs by remember { mutableLongStateOf(positionMs) }

    val thumbRadius by animateDpAsState(
        targetValue = if (isScrubbing || draggingActive) 8.5.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessHigh),
        label = "netflix_thumb_radius",
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isScrubbing || draggingActive) 4.5.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessHigh),
        label = "netflix_track_height",
    )

    BoxWithConstraints(
        modifier = modifier
            .height(36.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val target = (ratio * safeDuration).toLong()
                    onScrubFinished(target)
                }
            }
            .pointerInput(safeDuration) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        draggingActive = true
                        val ratio = (startOffset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestTargetMs = (ratio * safeDuration).toLong()
                        onScrub(latestTargetMs)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestTargetMs = (ratio * safeDuration).toLong()
                        onScrub(latestTargetMs)
                    },
                    onDragEnd = {
                        draggingActive = false
                        onScrubFinished(latestTargetMs)
                    },
                    onDragCancel = {
                        draggingActive = false
                        onScrubFinished(latestTargetMs)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val trackH = trackHeight.toPx()
            val radius = thumbRadius.toPx()
            val usableWidth = size.width

            // Inactive track
            drawRoundRect(
                color = NetflixTrackInactive,
                topLeft = Offset(0f, centerY - trackH / 2f),
                size = Size(usableWidth, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )

            // Active accent progress
            val activeWidth = (usableWidth * fraction).coerceIn(0f, usableWidth)
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, centerY - trackH / 2f),
                    size = Size(activeWidth, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
            }

            // Crisp active accent circular thumb
            val thumbX = activeWidth.coerceIn(radius, (usableWidth - radius).coerceAtLeast(radius))
            drawCircle(
                color = accentColor,
                radius = radius,
                center = Offset(thumbX, centerY),
            )
        }
    }
}

@Composable
private fun NetflixBrightnessSlider(
    brightness: Float,
    accentColor: Color,
    onBrightnessChange: (Float) -> Unit,
    onBrightnessCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = brightness.coerceIn(0.02f, 1f)
    val icon = when {
        clamped < 0.35f -> Icons.Rounded.BrightnessLow
        clamped < 0.72f -> Icons.Rounded.BrightnessMedium
        else -> Icons.Rounded.BrightnessHigh
    }

    Column(
        modifier = modifier.width(44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(116.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val ratio = 1f - (offset.y / size.height.toFloat().coerceAtLeast(1f))
                        onBrightnessChange(ratio.coerceIn(0.02f, 1f))
                        onBrightnessCommit()
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val ratio = 1f - (change.position.y / size.height.toFloat().coerceAtLeast(1f))
                            onBrightnessChange(ratio.coerceIn(0.02f, 1f))
                        },
                        onDragEnd = { onBrightnessCommit() },
                        onDragCancel = { onBrightnessCommit() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 3.dp.toPx()
                val centerX = size.width / 2f
                val padV = 6.dp.toPx()
                val trackTop = padV
                val trackBottom = size.height - padV
                val trackH = (trackBottom - trackTop).coerceAtLeast(1f)

                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(centerX - trackW / 2f, trackTop),
                    size = Size(trackW, trackH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )

                val fillH = trackH * clamped
                val fillTop = trackBottom - fillH
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(centerX - trackW / 2f, fillTop),
                    size = Size(trackW, fillH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )

                drawCircle(
                    color = accentColor.copy(alpha = 0.35f),
                    radius = 8.5.dp.toPx(),
                    center = Offset(centerX, fillTop),
                )
                drawCircle(
                    color = Color.White,
                    radius = 5.dp.toPx(),
                    center = Offset(centerX, fillTop),
                )
            }
        }

        Icon(
            imageVector = icon,
            contentDescription = stringResource(R.string.player_brightness),
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SubtitleCuesOverlay(
    cues: List<Cue>,
    textScale: Float,
    backdropOpacity: Float,
    isInPip: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        cues.forEach { cue ->
            val bitmap = cue.bitmap
            val text = cue.text?.toString()?.trim()
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Subtítulo gráfico",
                    modifier = Modifier.fillMaxWidth(0.75f),
                    contentScale = ContentScale.Fit,
                )
            } else if (!text.isNullOrEmpty()) {
                val baseFontSize = if (isInPip) 11f else 18f * textScale
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = backdropOpacity))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = baseFontSize.sp,
                            lineHeight = (baseFontSize * 1.30f).sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(
                                color = Color.Black,
                                offset = Offset(1f, 2f),
                                blurRadius = 4f,
                            ),
                        ),
                        color = InkPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? {
    return when (this) {
        is ComponentActivity -> this
        is ContextWrapper -> baseContext.findComponentActivity()
        else -> null
    }
}
