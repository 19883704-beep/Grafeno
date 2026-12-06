package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.AudioTrackInfo
import com.example.core.model.DecoderPreference
import com.example.core.model.SubtitleTrackInfo
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoAspectMode
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.NetflixRed
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val SheetCardBg = Color(0xFF1C1C1C)
private val SheetCardBgSubtle = Color(0xFF171717)
private val SheetSubtleBorder = Color(0x18FFFFFF)

private fun activeSheetSurfaceColor(accent: Color): Color = Color(
    red = 0.09f + accent.red * 0.14f,
    green = 0.09f + accent.green * 0.14f,
    blue = 0.09f + accent.blue * 0.14f,
    alpha = 1f,
)

@Composable
fun AudioAndSubtitlesSheetContent(
    audioTracks: List<AudioTrackInfo>,
    subtitleTracks: List<SubtitleTrackInfo>,
    subtitlesEnabled: Boolean,
    settings: UserPlayerSettings,
    accentColor: Color = NetflixRed,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onChangeScale: (Float) -> Unit,
    onChangeBackdrop: (Float) -> Unit,
    onClose: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    var showStyleControls by remember { mutableStateOf(false) }
    var compactTabIndex by remember { mutableIntStateOf(if (subtitlesEnabled) 1 else 0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Compact header bar: Title + SRT/VTT + Style Toggle + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 13.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
                Text(
                    text = "Audio y subtítulos",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onLoadExternalSubtitle)
                        .testTag("load_external_subtitle_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SheetCardBg,
                        border = BorderStroke(1.dp, SheetSubtleBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Cargar subtítulo",
                                tint = accentColor,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "SRT/VTT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showStyleControls = !showStyleControls }
                        .testTag("subtitle_style_toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (showStyleControls) activeCardBg else SheetCardBg,
                        border = BorderStroke(
                            1.dp,
                            if (showStyleControls) accentColor else SheetSubtleBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Estilo de subtítulos",
                                tint = if (showStyleControls) accentColor else InkSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Estilo",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (showStyleControls) Color.White else InkSecondary,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Responsive Track Picker: Compact 2-column on Wide/Landscape, Segmented Tabs on Narrow Portrait
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
        ) {
            val isWideLayout = maxWidth >= 380.dp

            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .heightIn(max = 122.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TrackSectionColumn(
                        header = "AUDIO",
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        AudioTrackList(
                            audioTracks = audioTracks,
                            accentColor = accentColor,
                            onSelectAudioTrack = onSelectAudioTrack,
                            onClose = onClose,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.08f)),
                    )

                    TrackSectionColumn(
                        header = "SUBTÍTULOS",
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        SubtitleTrackList(
                            subtitleTracks = subtitleTracks,
                            subtitlesEnabled = subtitlesEnabled,
                            accentColor = accentColor,
                            onSelectSubtitleTrack = onSelectSubtitleTrack,
                            onDisableSubtitles = onDisableSubtitles,
                            onClose = onClose,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SheetCardBgSubtle)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SheetSegmentTab(
                            label = "Audio (${audioTracks.size.coerceAtLeast(1)})",
                            selected = compactTabIndex == 0,
                            accentColor = accentColor,
                            onClick = { compactTabIndex = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        SheetSegmentTab(
                            label = "Subtítulos (${subtitleTracks.size})",
                            selected = compactTabIndex == 1,
                            accentColor = accentColor,
                            onClick = { compactTabIndex = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 124.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (compactTabIndex == 0) {
                            AudioTrackList(
                                audioTracks = audioTracks,
                                accentColor = accentColor,
                                onSelectAudioTrack = onSelectAudioTrack,
                                onClose = onClose,
                            )
                        } else {
                            SubtitleTrackList(
                                subtitleTracks = subtitleTracks,
                                subtitlesEnabled = subtitlesEnabled,
                                accentColor = accentColor,
                                onSelectSubtitleTrack = onSelectSubtitleTrack,
                                onDisableSubtitles = onDisableSubtitles,
                                onClose = onClose,
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Subtitle Style Strip with Compact Live Sample Preview
        AnimatedVisibility(
            visible = showStyleControls,
            enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 180)) + expandVertically(),
            exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 140)) + shrinkVertically(),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = SheetCardBgSubtle,
                border = BorderStroke(1.dp, SheetSubtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0A0A0A))
                            .padding(vertical = 5.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val backdropAlpha = settings.subtitleBackdropOpacity.coerceIn(0f, 0.9f)
                        val previewBg = if (backdropAlpha > 0.02f) {
                            Color.Black.copy(alpha = backdropAlpha)
                        } else {
                            Color.Transparent
                        }
                        Text(
                            text = "Vista previa de subtítulos",
                            color = Color.White,
                            fontSize = (11.5f * settings.subtitleTextScale.coerceIn(0.75f, 1.45f)).sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Tamaño",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = InkSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Pequeño" to 0.82f, "Normal" to 1.0f, "Grande" to 1.3f).forEach { (lbl, scale) ->
                                val selected = abs(settings.subtitleTextScale - scale) < 0.1f
                                NetflixDarkChip(
                                    label = lbl,
                                    selected = selected,
                                    accentColor = accentColor,
                                    onClick = { onChangeScale(scale) },
                                    showSelectedDot = false,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Fondo",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                            color = InkSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("Sin" to 0f, "Suave" to 0.45f, "Oscuro" to 0.78f).forEach { (lbl, alpha) ->
                                val selected = abs(settings.subtitleBackdropOpacity - alpha) < 0.15f
                                NetflixDarkChip(
                                    label = lbl,
                                    selected = selected,
                                    accentColor = accentColor,
                                    onClick = { onChangeBackdrop(alpha) },
                                    showSelectedDot = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackSectionColumn(
    header: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = header,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            ),
            color = InkSecondary,
            modifier = Modifier.padding(horizontal = 3.dp),
        )
        content()
    }
}

@Composable
private fun AudioTrackList(
    audioTracks: List<AudioTrackInfo>,
    accentColor: Color,
    onSelectAudioTrack: (Int, Int) -> Unit,
    onClose: () -> Unit,
) {
    if (audioTracks.isEmpty()) {
        CinemaTrackCard(
            label = "Audio predeterminado",
            selected = true,
            accentColor = accentColor,
            onClick = onClose,
        )
    } else {
        audioTracks.forEach { track ->
            CinemaTrackCard(
                label = track.label,
                selected = track.isSelected,
                accentColor = accentColor,
                onClick = {
                    onSelectAudioTrack(track.groupIndex, track.trackIndex)
                    onClose()
                },
            )
        }
    }
}

@Composable
private fun SubtitleTrackList(
    subtitleTracks: List<SubtitleTrackInfo>,
    subtitlesEnabled: Boolean,
    accentColor: Color,
    onSelectSubtitleTrack: (Int, Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onClose: () -> Unit,
) {
    CinemaTrackCard(
        label = "Desactivados",
        selected = !subtitlesEnabled,
        accentColor = accentColor,
        onClick = {
            onDisableSubtitles()
            onClose()
        },
        modifier = Modifier.testTag("disable_subtitles_option"),
    )
    subtitleTracks.forEach { track ->
        CinemaTrackCard(
            label = track.label,
            selected = subtitlesEnabled && track.isSelected,
            accentColor = accentColor,
            onClick = {
                onSelectSubtitleTrack(track.groupIndex, track.trackIndex)
                onClose()
            },
        )
    }
}

@Composable
fun SpeedSheetContent(
    currentSpeed: Float,
    accentColor: Color = NetflixRed,
    onSelectSpeed: (Float) -> Unit,
    onClose: () -> Unit,
) {
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    var localSpeed by remember { mutableFloatStateOf(currentSpeed.coerceIn(0.25f, 2.50f)) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(currentSpeed) {
        if (!isDragging) {
            localSpeed = currentSpeed.coerceIn(0.25f, 2.50f)
        }
    }

    val isDefaultSpeed = abs(localSpeed - 1.0f) < 0.02f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Compact header with live readout badge + optional 1x reset + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 13.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
                Text(
                    text = "Velocidad",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                    ),
                    color = Color.White,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = activeCardBg,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)),
                ) {
                    Text(
                        text = formatSpeedBadge(localSpeed),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!isDefaultSpeed) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                localSpeed = 1.0f
                                onSelectSpeed(1.0f)
                            }
                            .testTag("speed_reset_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SheetCardBg,
                            border = BorderStroke(1.dp, SheetSubtleBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Restablecer velocidad normal",
                                    tint = accentColor,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "1x",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Slim Precision Speed Ruler (0.25x .. 2.50x, step 0.05x)
        SpeedPrecisionRuler(
            speed = localSpeed,
            accentColor = accentColor,
            onSpeedScrub = { next, dragging ->
                isDragging = dragging
                localSpeed = next
                onSelectSpeed(next)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp)
                .testTag("speed_ruler"),
        )

        // Quick Preset Speed Pills (slim visual pills with full 48dp touch targets)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
        ) {
            val useWeighted = maxWidth >= 325.dp
            if (useWeighted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    presets.forEach { preset ->
                        val selected = abs(localSpeed - preset) < 0.025f
                        val label = if (preset == 1.0f) "1x" else "${preset}x"
                        NetflixDarkChip(
                            label = label,
                            selected = selected,
                            accentColor = accentColor,
                            onClick = {
                                isDragging = false
                                localSpeed = preset
                                onSelectSpeed(preset)
                            },
                            centerContent = true,
                            showSelectedDot = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    presets.forEach { preset ->
                        val selected = abs(localSpeed - preset) < 0.025f
                        val label = if (preset == 1.0f) "1x" else "${preset}x"
                        NetflixDarkChip(
                            label = label,
                            selected = selected,
                            accentColor = accentColor,
                            onClick = {
                                isDragging = false
                                localSpeed = preset
                                onSelectSpeed(preset)
                            },
                            centerContent = true,
                            showSelectedDot = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedPrecisionRuler(
    speed: Float,
    accentColor: Color,
    onSpeedScrub: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val minSpeed = 0.25f
    val maxSpeed = 2.50f
    val step = 0.05f
    val latestOnSpeedScrub by rememberUpdatedState(onSpeedScrub)
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        color = InkSecondary,
    )

    val animatedSpeed by animateFloatAsState(
        targetValue = speed.coerceIn(minSpeed, maxSpeed),
        animationSpec = LumaTransitions.floatSpec(LocalLumaVisualConfig.current, baseMs = 120),
        label = "speed_ruler_thumb",
    )

    fun xToSnappedSpeed(x: Float, widthPx: Float, hPaddingPx: Float): Float {
        val usable = (widthPx - hPaddingPx * 2f).coerceAtLeast(1f)
        val fraction = ((x - hPaddingPx) / usable).coerceIn(0f, 1f)
        val raw = minSpeed + fraction * (maxSpeed - minSpeed)
        return ((raw / step).roundToInt() * step).coerceIn(minSpeed, maxSpeed)
    }

    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        color = SheetCardBgSubtle,
        border = BorderStroke(1.dp, SheetSubtleBorder),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .pointerInput(Unit) {
                    val hPad = 14.dp.toPx()
                    detectTapGestures { offset ->
                        val snapped = xToSnappedSpeed(offset.x, size.width.toFloat(), hPad)
                        latestOnSpeedScrub(snapped, false)
                    }
                }
                .pointerInput(Unit) {
                    val hPad = 14.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val snapped = xToSnappedSpeed(offset.x, size.width.toFloat(), hPad)
                            latestOnSpeedScrub(snapped, true)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val snapped = xToSnappedSpeed(change.position.x, size.width.toFloat(), hPad)
                            latestOnSpeedScrub(snapped, true)
                        },
                        onDragEnd = {
                            latestOnSpeedScrub(speed.coerceIn(minSpeed, maxSpeed), false)
                        },
                        onDragCancel = {
                            latestOnSpeedScrub(speed.coerceIn(minSpeed, maxSpeed), false)
                        },
                    )
                },
        ) {
            val hPad = 14.dp.toPx()
            val trackLeft = hPad
            val trackRight = (size.width - hPad).coerceAtLeast(trackLeft + 1f)
            val trackWidth = trackRight - trackLeft
            val baselineY = size.height * 0.38f

            // Base rail
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(trackLeft, baselineY),
                end = Offset(trackRight, baselineY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            val totalSteps = ((maxSpeed - minSpeed) / step).roundToInt()
            val thumbFrac = ((animatedSpeed - minSpeed) / (maxSpeed - minSpeed)).coerceIn(0f, 1f)
            val thumbX = trackLeft + thumbFrac * trackWidth

            // Active accent fill from start up to current speed
            drawLine(
                color = accentColor,
                start = Offset(trackLeft, baselineY),
                end = Offset(thumbX, baselineY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Fine ruler tick marks & sparse numeric landmarks
            for (i in 0..totalSteps) {
                val tickVal = minSpeed + i * step
                val frac = i.toFloat() / totalSteps.toFloat()
                val tx = trackLeft + frac * trackWidth
                val isNormalOne = abs(tickVal - 1.0f) < 0.01f
                val isQuarter = abs((tickVal / 0.25f) - (tickVal / 0.25f).roundToInt()) < 0.05f
                val isHalf = abs((tickVal / 0.50f) - (tickVal / 0.50f).roundToInt()) < 0.05f

                val tickTop = when {
                    isNormalOne -> baselineY - 8.5.dp.toPx()
                    isQuarter -> baselineY - 6.dp.toPx()
                    else -> baselineY - 3.dp.toPx()
                }
                val tickBottom = when {
                    isNormalOne -> baselineY + 5.5.dp.toPx()
                    isQuarter -> baselineY + 3.5.dp.toPx()
                    else -> baselineY + 2.dp.toPx()
                }
                val passed = tx <= thumbX + 1f
                val tickColor = when {
                    isNormalOne -> Color.White.copy(alpha = 0.85f)
                    passed -> accentColor.copy(alpha = 0.85f)
                    isQuarter -> Color.White.copy(alpha = 0.36f)
                    else -> Color.White.copy(alpha = 0.16f)
                }

                drawLine(
                    color = tickColor,
                    start = Offset(tx, tickTop),
                    end = Offset(tx, tickBottom),
                    strokeWidth = if (isNormalOne) 1.8.dp.toPx() else if (isQuarter) 1.2.dp.toPx() else 0.9.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                if (isHalf || isNormalOne) {
                    val label = if (isNormalOne) "1x" else String.format(Locale.US, "%.1fx", tickVal).replace(".0x", "x")
                    val measured = textMeasurer.measure(label, style = labelStyle)
                    drawText(
                        textLayoutResult = measured,
                        color = if (isNormalOne) Color.White.copy(alpha = 0.88f) else InkSecondary.copy(alpha = 0.8f),
                        topLeft = Offset(
                            x = (tx - measured.size.width / 2f).coerceIn(4f, size.width - measured.size.width - 4f),
                            y = size.height - measured.size.height - 2.5.dp.toPx(),
                        ),
                    )
                }
            }

            // Active accent glowing thumb needle
            drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = 9.5.dp.toPx(),
                center = Offset(thumbX, baselineY),
            )
            drawCircle(
                color = accentColor,
                radius = 5.5.dp.toPx(),
                center = Offset(thumbX, baselineY),
            )
            drawCircle(
                color = Color.White,
                radius = 2.dp.toPx(),
                center = Offset(thumbX, baselineY),
            )
        }
    }
}

@Composable
fun AspectAndDecoderSheetContent(
    aspectMode: VideoAspectMode,
    decoderPreference: DecoderPreference,
    accentColor: Color = NetflixRed,
    onSelectAspect: (VideoAspectMode) -> Unit,
    onSelectDecoder: (DecoderPreference) -> Unit,
    onClose: () -> Unit,
) {
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Header with active accent bar + live active badge + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 13.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
                Text(
                    text = "Ajuste de pantalla",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                    ),
                    color = Color.White,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = activeCardBg,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = aspectMode.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Visual Aspect-Ratio Mini-Frame Cards
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
        ) {
            val useEqualWidth = maxWidth >= 290.dp
            if (useEqualWidth) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VideoAspectMode.entries.forEach { mode ->
                        AspectVisualCard(
                            mode = mode,
                            selected = aspectMode == mode,
                            accentColor = accentColor,
                            onClick = { onSelectAspect(mode) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VideoAspectMode.entries.forEach { mode ->
                        AspectVisualCard(
                            mode = mode,
                            selected = aspectMode == mode,
                            accentColor = accentColor,
                            onClick = { onSelectAspect(mode) },
                            modifier = Modifier.width(62.dp),
                        )
                    }
                }
            }
        }

        // Slim Decoder Engine Footer Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 6.dp),
            shape = RoundedCornerShape(10.dp),
            color = SheetCardBgSubtle,
            border = BorderStroke(1.dp, SheetSubtleBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Motor",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = InkSecondary,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DecoderPreference.entries.forEach { pref ->
                        val shortLabel = when (pref) {
                            DecoderPreference.AUTO_HARDWARE_FIRST -> "Auto"
                            DecoderPreference.FFMPEG_PREFER -> "FFmpeg"
                            DecoderPreference.HARDWARE_ONLY -> "Hardware"
                        }
                        NetflixDarkChip(
                            label = shortLabel,
                            selected = decoderPreference == pref,
                            accentColor = accentColor,
                            onClick = { onSelectDecoder(pref) },
                            modifier = Modifier.testTag("decoder_pref_${pref.name.lowercase()}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AspectVisualCard(
    mode: VideoAspectMode,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeCardBg else SheetCardBg,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 160),
        label = "aspect_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else SheetSubtleBorder,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 160),
        label = "aspect_border",
    )

    Surface(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("aspect_mode_${mode.name.lowercase()}"),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Canvas(
                modifier = Modifier.size(width = 28.dp, height = 16.dp),
            ) {
                val outerStroke = 1.2.dp.toPx()
                val frameColor = if (selected) Color.White.copy(alpha = 0.72f) else InkSecondary.copy(alpha = 0.55f)
                val innerColor = if (selected) accentColor else Color.White.copy(alpha = 0.35f)

                drawRoundRect(
                    color = frameColor,
                    topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
                    size = Size(size.width - outerStroke, size.height - outerStroke),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = Stroke(width = outerStroke),
                )

                val pad = 2.4.dp.toPx()
                when (mode) {
                    VideoAspectMode.FIT -> {
                        val w = size.width - pad * 2f
                        val h = size.height - pad * 3.2f
                        drawRoundRect(
                            color = innerColor.copy(alpha = if (selected) 0.35f else 0.16f),
                            topLeft = Offset(pad, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                        )
                        drawRoundRect(
                            color = innerColor,
                            topLeft = Offset(pad, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }

                    VideoAspectMode.FILL -> {
                        val w = size.width - pad * 1.4f
                        val h = size.height - pad * 1.4f
                        drawRoundRect(
                            color = innerColor.copy(alpha = if (selected) 0.42f else 0.22f),
                            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                        )
                    }

                    VideoAspectMode.ZOOM -> {
                        val inset = 1.5.dp.toPx()
                        drawRoundRect(
                            color = innerColor.copy(alpha = if (selected) 0.34f else 0.16f),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                        )
                        drawRoundRect(
                            color = innerColor,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                            style = Stroke(
                                width = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f),
                            ),
                        )
                    }

                    VideoAspectMode.RATIO_16_9 -> {
                        val h = size.height - pad * 2.1f
                        val w = (h * (16f / 9f)).coerceAtMost(size.width - pad * 2f)
                        drawRoundRect(
                            color = innerColor.copy(alpha = if (selected) 0.36f else 0.18f),
                            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                        )
                        drawRoundRect(
                            color = innerColor,
                            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }

                    VideoAspectMode.RATIO_21_9 -> {
                        val w = size.width - pad * 1.8f
                        val h = (w * (9f / 21f)).coerceAtLeast(4.5.dp.toPx())
                        drawRoundRect(
                            color = innerColor.copy(alpha = if (selected) 0.40f else 0.18f),
                            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                        )
                        drawRoundRect(
                            color = innerColor,
                            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                            style = Stroke(width = 1.2.dp.toPx()),
                        )
                    }
                }
            }

            Text(
                text = mode.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 10.5.sp,
                ),
                color = if (selected) Color.White else InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CinemaTrackCard(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeCardBg else SheetCardBg,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 150),
        label = "track_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.85f) else SheetSubtleBorder,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 150),
        label = "track_border",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 2.5.dp, height = 14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) accentColor else Color.White.copy(alpha = 0.14f)),
            )

            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                ),
                color = if (selected) Color.White else InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Seleccionado",
                    tint = accentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetSegmentTab(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = if (selected) activeCardBg else Color.Transparent,
            border = if (selected) BorderStroke(1.dp, accentColor.copy(alpha = 0.8f)) else null,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) Color.White else InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NetflixDarkChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    centerContent: Boolean = false,
    showSelectedDot: Boolean = true,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val activeCardBg = remember(accentColor) { activeSheetSurfaceColor(accentColor) }
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeCardBg else SheetCardBg,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 140),
        label = "chip_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else SheetSubtleBorder,
        animationSpec = LumaTransitions.colorSpec(visualConfig, 140),
        label = "chip_border",
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = if (centerContent) Modifier.fillMaxWidth() else Modifier,
            shape = RoundedCornerShape(8.dp),
            color = bgColor,
            border = BorderStroke(if (selected) 1.2.dp else 1.dp, borderColor),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (centerContent) {
                    Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                } else {
                    Arrangement.spacedBy(4.dp)
                },
            ) {
                if (selected && showSelectedDot) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) Color.White else InkSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun formatSpeedBadge(speed: Float): String {
    val rounded = ((speed * 20f).roundToInt() / 20f)
    return if (abs(rounded - rounded.toInt()) < 0.01f) {
        "${rounded.toInt()}x"
    } else {
        String.format(Locale.US, "%.2fx", rounded).trimEnd('0').let {
            if (it.endsWith(".x")) it.replace(".x", "x") else it
        }
    }
}
