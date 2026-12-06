package com.example.ui.player

import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.UserPlayerSettings
import com.example.core.util.FormatUtils
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

internal enum class GestureHudType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    ZOOM,
    PLAY_PAUSE,
}

private enum class PointerPhase {
    PENDING,
    PINCH_ZOOM,
    HOLD_SPEED,
    DRAG_SEEK,
    DRAG_BRIGHTNESS,
    DRAG_VOLUME,
    CANCELLED,
}

private enum class TapZone {
    LEFT,
    CENTER,
    RIGHT,
}

@Composable
internal fun UnifiedPlayerGestureLayer(
    videoUri: String,
    isLocked: Boolean,
    boxWidthPx: Float,
    boxHeightPx: Float,
    durationMs: Long,
    currentPositionMs: Long,
    isPlayingNow: Boolean,
    tunnelingEnabled: Boolean,
    settings: UserPlayerSettings,
    currentBrightness: Float,
    maxVolume: Int,
    audioManager: AudioManager,
    pinchZoomScale: Float,
    onPinchZoomChange: (Float) -> Unit,
    onBrightnessDrag: (Float) -> Unit,
    onBrightnessCommit: (Float) -> Unit,
    onSeekDragCommit: (Long) -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onDoubleTapPlayPause: () -> Unit,
    onSingleTapUnlocked: () -> Unit,
    onLockedTap: () -> Unit,
    onHoldSpeedStart: () -> Unit,
    onHoldSpeedEnd: () -> Unit,
    onShowTunnelingZoomNotice: () -> Unit,
    onHudStateChange: (type: GestureHudType, level: Float, seekTargetMs: Long, seekDeltaMs: Long, playPauseIsPlaying: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val latestSettings by rememberUpdatedState(settings)
    val latestBoxWidth by rememberUpdatedState(boxWidthPx)
    val latestBoxHeight by rememberUpdatedState(boxHeightPx)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val latestIsPlaying by rememberUpdatedState(isPlayingNow)
    val latestTunneling by rememberUpdatedState(tunnelingEnabled)
    val latestBrightness by rememberUpdatedState(currentBrightness)
    val latestPinchZoom by rememberUpdatedState(pinchZoomScale)

    val latestOnPinchZoom by rememberUpdatedState(onPinchZoomChange)
    val latestOnBrightnessDrag by rememberUpdatedState(onBrightnessDrag)
    val latestOnBrightnessCommit by rememberUpdatedState(onBrightnessCommit)
    val latestOnSeekDragCommit by rememberUpdatedState(onSeekDragCommit)
    val latestOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val latestOnDoubleTapPlayPause by rememberUpdatedState(onDoubleTapPlayPause)
    val latestOnSingleTapUnlocked by rememberUpdatedState(onSingleTapUnlocked)
    val latestOnLockedTap by rememberUpdatedState(onLockedTap)
    val latestOnHoldSpeedStart by rememberUpdatedState(onHoldSpeedStart)
    val latestOnHoldSpeedEnd by rememberUpdatedState(onHoldSpeedEnd)
    val latestOnShowTunnelingNotice by rememberUpdatedState(onShowTunnelingZoomNotice)
    val latestOnHudStateChange by rememberUpdatedState(onHudStateChange)

    var lastTapTimeMs by remember(videoUri) { mutableLongStateOf(0L) }
    var lastTapZone by remember(videoUri) { mutableStateOf(TapZone.CENTER) }
    var lastSeekChainTimeMs by remember(videoUri) { mutableLongStateOf(0L) }
    var lastSeekChainZone by remember(videoUri) { mutableStateOf(TapZone.RIGHT) }
    var accumulatedSeekDeltaMs by remember(videoUri) { mutableLongStateOf(0L) }
    var pendingSingleTapJob by remember(videoUri) { mutableStateOf<Job?>(null) }

    fun fireHaptic(heavy: Boolean = false) {
        if (latestSettings.enablePlayerHaptics) {
            haptic.performHapticFeedback(
                if (heavy) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(videoUri, isLocked) {
                val edgeGuardPx = with(density) { 28.dp.toPx() }
                val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(14f)

                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val curSettings = latestSettings
                    val heightPx = latestBoxHeight.coerceAtLeast(1f)
                    val widthPx = latestBoxWidth.coerceAtLeast(1f)

                    if (curSettings.enableGestureEdgeGuard &&
                        (firstDown.position.y < edgeGuardPx || firstDown.position.y > heightPx - edgeGuardPx)
                    ) {
                        return@awaitEachGesture
                    }

                    if (isLocked) {
                        val startPos = firstDown.position
                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            val p = pressed.first().position
                            if (hypot(p.x - startPos.x, p.y - startPos.y) > touchSlop * 1.5f) {
                                moved = true
                            }
                        }
                        if (!moved) {
                            latestOnLockedTap()
                        }
                        return@awaitEachGesture
                    }

                    val downTimeMs = SystemClock.uptimeMillis()
                    val startPos = firstDown.position
                    val startBrightness = latestBrightness
                    val startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val startPosMs = latestPositionMs
                    var phase = PointerPhase.PENDING
                    var dragSeekTargetMs = startPosMs
                    var notifiedTunnelingThisGesture = false

                    try {
                        // Phase A: Disambiguate Hold (320ms), Pinch (2 fingers), Tap, or Directional Drag
                        while (phase == PointerPhase.PENDING) {
                            val elapsed = SystemClock.uptimeMillis() - downTimeMs
                            val waitMs = (320L - elapsed).coerceAtLeast(1L)
                            val event = withTimeoutOrNull(waitMs) { awaitPointerEvent() }

                            if (event == null) {
                                if (latestSettings.enableHoldSpeedGesture) {
                                    phase = PointerPhase.HOLD_SPEED
                                    fireHaptic(heavy = true)
                                    latestOnHoldSpeedStart()
                                } else {
                                    phase = PointerPhase.CANCELLED
                                }
                                break
                            }

                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                if (latestSettings.enablePinchToZoom) {
                                    phase = PointerPhase.PINCH_ZOOM
                                    event.changes.forEach { it.consume() }
                                } else {
                                    phase = PointerPhase.CANCELLED
                                }
                                break
                            }

                            if (pressed.isEmpty()) {
                                val now = SystemClock.uptimeMillis()
                                val tapSettings = latestSettings
                                val zone = when {
                                    tapSettings.enableDoubleTapSeek && tapSettings.enableCenterDoubleTapPlayPause -> when {
                                        startPos.x < widthPx * 0.34f -> TapZone.LEFT
                                        startPos.x > widthPx * 0.66f -> TapZone.RIGHT
                                        else -> TapZone.CENTER
                                    }

                                    else -> if (startPos.x < widthPx * 0.5f) TapZone.LEFT else TapZone.RIGHT
                                }

                                val isSeekChain = tapSettings.enableDoubleTapSeek &&
                                    zone != TapZone.CENTER &&
                                    lastSeekChainTimeMs > 0L &&
                                    (now - lastSeekChainTimeMs) <= 900L &&
                                    zone == lastSeekChainZone

                                val isDoubleTap = (now - lastTapTimeMs) <= 270L && zone == lastTapZone

                                val handlesDoubleTapInZone = tapSettings.enableDoubleTapSeek &&
                                    (zone != TapZone.CENTER || tapSettings.enableCenterDoubleTapPlayPause)

                                if (handlesDoubleTapInZone && (isSeekChain || isDoubleTap)) {
                                    pendingSingleTapJob?.cancel()
                                    pendingSingleTapJob = null
                                    lastTapTimeMs = 0L

                                    if (zone == TapZone.CENTER) {
                                        lastSeekChainTimeMs = 0L
                                        accumulatedSeekDeltaMs = 0L
                                        val nextPlaying = !latestIsPlaying
                                        latestOnDoubleTapPlayPause()
                                        fireHaptic(heavy = false)
                                        latestOnHudStateChange(
                                            GestureHudType.PLAY_PAUSE,
                                            0f,
                                            0L,
                                            0L,
                                            nextPlaying,
                                        )
                                    } else {
                                        val stepMs = tapSettings.seekStepSeconds.coerceIn(5, 60) * 1000L
                                        val signedDelta = if (zone == TapZone.LEFT) -stepMs else stepMs
                                        accumulatedSeekDeltaMs = if (isSeekChain) {
                                            accumulatedSeekDeltaMs + signedDelta
                                        } else {
                                            signedDelta
                                        }
                                        lastSeekChainZone = zone
                                        lastSeekChainTimeMs = now
                                        val dur = latestDurationMs.coerceAtLeast(0L)
                                        val previewTarget = (latestPositionMs + signedDelta).coerceIn(0L, dur)
                                        latestOnDoubleTapSeek(signedDelta)
                                        fireHaptic(heavy = false)
                                        latestOnHudStateChange(
                                            GestureHudType.SEEK,
                                            0f,
                                            previewTarget,
                                            accumulatedSeekDeltaMs,
                                            latestIsPlaying,
                                        )
                                    }
                                } else {
                                    lastSeekChainTimeMs = 0L
                                    accumulatedSeekDeltaMs = 0L
                                    lastTapTimeMs = now
                                    lastTapZone = zone
                                    if (!handlesDoubleTapInZone) {
                                        pendingSingleTapJob?.cancel()
                                        latestOnSingleTapUnlocked()
                                    } else {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = coroutineScope.launch {
                                            delay(235L)
                                            latestOnSingleTapUnlocked()
                                        }
                                    }
                                }
                                return@awaitEachGesture
                            }

                            val currentPos = pressed.first().position
                            val dx = currentPos.x - startPos.x
                            val dy = currentPos.y - startPos.y
                            if (hypot(dx, dy) > touchSlop) {
                                val s = latestSettings
                                phase = if (abs(dx) > abs(dy)) {
                                    if (s.enableSeekDragGesture) {
                                        fireHaptic(heavy = false)
                                        PointerPhase.DRAG_SEEK
                                    } else {
                                        PointerPhase.CANCELLED
                                    }
                                } else {
                                    val isLeftSide = startPos.x < widthPx * 0.5f
                                    when {
                                        isLeftSide && s.enableBrightnessGesture -> PointerPhase.DRAG_BRIGHTNESS
                                        !isLeftSide && s.enableVolumeGesture -> PointerPhase.DRAG_VOLUME
                                        else -> PointerPhase.CANCELLED
                                    }
                                }
                                break
                            }
                        }

                        // Phase B: Active tracking for resolved gesture mode
                        while (phase != PointerPhase.CANCELLED && phase != PointerPhase.PENDING) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            when (phase) {
                                PointerPhase.HOLD_SPEED -> {
                                    if (pressed.size >= 2 && latestSettings.enablePinchToZoom) {
                                        latestOnHoldSpeedEnd()
                                        phase = PointerPhase.PINCH_ZOOM
                                    }
                                    event.changes.forEach { it.consume() }
                                }

                                PointerPhase.PINCH_ZOOM -> {
                                    val zoomChange = event.calculateZoom()
                                    if (latestTunneling) {
                                        if (!notifiedTunnelingThisGesture) {
                                            notifiedTunnelingThisGesture = true
                                            latestOnShowTunnelingNotice()
                                        }
                                    } else if (abs(zoomChange - 1f) > 0.002f) {
                                        val nextScale = (latestPinchZoom * zoomChange).coerceIn(1.0f, 2.5f)
                                        latestOnPinchZoom(nextScale)
                                        latestOnHudStateChange(
                                            GestureHudType.ZOOM,
                                            nextScale,
                                            0L,
                                            0L,
                                            latestIsPlaying,
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                }

                                PointerPhase.DRAG_BRIGHTNESS -> {
                                    if (pressed.size >= 2 && latestSettings.enablePinchToZoom) {
                                        phase = PointerPhase.PINCH_ZOOM
                                    } else {
                                        val pos = pressed.first().position
                                        val delta = -(pos.y - startPos.y) / (heightPx * 0.65f)
                                        val next = (startBrightness + delta).coerceIn(0.02f, 1.0f)
                                        latestOnBrightnessDrag(next)
                                        latestOnHudStateChange(
                                            GestureHudType.BRIGHTNESS,
                                            next,
                                            0L,
                                            0L,
                                            latestIsPlaying,
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                }

                                PointerPhase.DRAG_VOLUME -> {
                                    if (pressed.size >= 2 && latestSettings.enablePinchToZoom) {
                                        phase = PointerPhase.PINCH_ZOOM
                                    } else {
                                        val pos = pressed.first().position
                                        val deltaRatio = -(pos.y - startPos.y) / (heightPx * 0.65f)
                                        val startRatio = startVolume.toFloat() / maxVolume.toFloat()
                                        val nextRatio = (startRatio + deltaRatio).coerceIn(0f, 1f)
                                        val nextVol = (nextRatio * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        latestOnHudStateChange(
                                            GestureHudType.VOLUME,
                                            nextRatio,
                                            0L,
                                            0L,
                                            latestIsPlaying,
                                        )
                                    }
                                    event.changes.forEach { it.consume() }
                                }

                                PointerPhase.DRAG_SEEK -> {
                                    if (pressed.size >= 2 && latestSettings.enablePinchToZoom) {
                                        phase = PointerPhase.PINCH_ZOOM
                                    } else {
                                        val dur = latestDurationMs
                                        if (dur > 0L) {
                                            val pos = pressed.first().position
                                            val sens = latestSettings.seekGestureSensitivity.coerceIn(0.5f, 2.0f)
                                            val deltaMs = (((pos.x - startPos.x) / widthPx) * 90_000f * sens).toLong()
                                            val target = (startPosMs + deltaMs).coerceIn(0L, dur)
                                            dragSeekTargetMs = target
                                            latestOnHudStateChange(
                                                GestureHudType.SEEK,
                                                0f,
                                                target,
                                                target - startPosMs,
                                                latestIsPlaying,
                                            )
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                }

                                else -> Unit
                            }
                        }
                    } finally {
                        when (phase) {
                            PointerPhase.HOLD_SPEED -> {
                                latestOnHoldSpeedEnd()
                            }

                            PointerPhase.DRAG_SEEK -> {
                                latestOnSeekDragCommit(dragSeekTargetMs)
                                fireHaptic(heavy = false)
                                latestOnHudStateChange(GestureHudType.NONE, 0f, 0L, 0L, latestIsPlaying)
                            }

                            PointerPhase.DRAG_BRIGHTNESS -> {
                                latestOnBrightnessCommit(latestBrightness)
                                latestOnHudStateChange(GestureHudType.NONE, 0f, 0L, 0L, latestIsPlaying)
                            }

                            PointerPhase.DRAG_VOLUME -> {
                                latestOnHudStateChange(GestureHudType.NONE, 0f, 0L, 0L, latestIsPlaying)
                            }

                            PointerPhase.PINCH_ZOOM -> {
                                if (!latestTunneling && latestPinchZoom < 1.06f) {
                                    latestOnPinchZoom(1.0f)
                                    fireHaptic(heavy = false)
                                    latestOnHudStateChange(
                                        GestureHudType.ZOOM,
                                        1.0f,
                                        0L,
                                        0L,
                                        latestIsPlaying,
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            },
    )
}

@Composable
internal fun HoldSpeedFloatingBadge(
    visible: Boolean,
    speed: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 140)) + slideInVertically { -it / 2 },
        exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 140)) + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("hold_speed_badge"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp),
                )
                val speedText = if (abs(speed - speed.toInt()) < 0.05f) {
                    "${speed.toInt()}x"
                } else {
                    String.format(Locale.US, "%.1fx", speed)
                }
                Text(
                    text = "$speedText Acelerando",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun SafeLockPill(
    visible: Boolean,
    requireLongPress: Boolean,
    accentColor: Color,
    onPressingStateChange: (Boolean) -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    var pressProgress by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }

    val animatedProgress by animateFloatAsState(
        targetValue = pressProgress,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "safe_unlock_ring",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isHolding) accentColor else Color.White.copy(alpha = 0.24f),
        animationSpec = LumaTransitions.colorSpec(visualConfig, 140),
        label = "safe_lock_border",
    )

    val latestOnUnlock by rememberUpdatedState(onUnlock)
    val latestOnPressing by rememberUpdatedState(onPressingStateChange)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 160)) + slideInVertically { it / 2 },
        exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 160)) + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(28.dp))
                .then(
                    if (!requireLongPress) {
                        Modifier.clickable { latestOnUnlock() }
                    } else {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                isHolding = true
                                latestOnPressing(true)
                                val start = SystemClock.uptimeMillis()
                                val holdDurationMs = 540L
                                var unlocked = false
                                try {
                                    while (true) {
                                        val elapsed = SystemClock.uptimeMillis() - start
                                        pressProgress = (elapsed.toFloat() / holdDurationMs.toFloat()).coerceIn(0f, 1f)
                                        if (elapsed >= holdDurationMs) {
                                            unlocked = true
                                            latestOnUnlock()
                                            break
                                        }
                                        val event = withTimeoutOrNull(16L) { awaitPointerEvent() }
                                        if (event != null && event.changes.none { it.pressed }) {
                                            break
                                        }
                                    }
                                } finally {
                                    isHolding = false
                                    latestOnPressing(false)
                                    if (!unlocked) {
                                        pressProgress = 0f
                                    }
                                }
                            }
                        }
                    },
                )
                .testTag("unlock_controls_button"),
            shape = RoundedCornerShape(28.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.2.dp, borderColor),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (requireLongPress) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeW = 2.4.dp.toPx()
                            drawArc(
                                color = Color.White.copy(alpha = 0.16f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round),
                            )
                            if (animatedProgress > 0.01f) {
                                drawArc(
                                    color = accentColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = if (animatedProgress > 0.75f) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_unlock_controls),
                        tint = if (isHolding) accentColor else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }

                Text(
                    text = stringResource(
                        if (requireLongPress) R.string.player_unlock_hold_hint else R.string.player_unlock_hint,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                    ),
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun PlayerGestureHudCard(
    type: GestureHudType,
    level: Float,
    seekTargetMs: Long,
    seekDeltaMs: Long,
    isPlayingAfterToggle: Boolean,
    accentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (type) {
                GestureHudType.BRIGHTNESS -> {
                    val icon = when {
                        level < 0.35f -> Icons.Rounded.BrightnessLow
                        level < 0.72f -> Icons.Rounded.BrightnessMedium
                        else -> Icons.Rounded.BrightnessHigh
                    }
                    Icon(icon, contentDescription = null, tint = accentColor)
                    Text(
                        text = "${(level * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White,
                    )
                }

                GestureHudType.VOLUME -> {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = accentColor)
                    Text(
                        text = "${(level * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White,
                    )
                }

                GestureHudType.SEEK -> {
                    val sign = if (seekDeltaMs >= 0L) "+" else "-"
                    val arrowIcon = if (seekDeltaMs >= 0L) Icons.Rounded.FastForward else Icons.Rounded.FastRewind
                    Icon(arrowIcon, contentDescription = null, tint = accentColor)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = FormatUtils.formatDuration(seekTargetMs),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White,
                        )
                        Text(
                            text = "$sign${FormatUtils.formatDuration(abs(seekDeltaMs))}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = accentColor,
                        )
                    }
                }

                GestureHudType.ZOOM -> {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = null, tint = accentColor)
                    Text(
                        text = "${(level * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White,
                    )
                }

                GestureHudType.PLAY_PAUSE -> {
                    Icon(
                        imageVector = if (isPlayingAfterToggle) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = if (isPlayingAfterToggle) "Reproduciendo" else "En pausa",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }

                GestureHudType.NONE -> Unit
            }
        }
    }
}
