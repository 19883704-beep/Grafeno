package com.example.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.DailyWatchStat
import com.example.core.model.MediaCategory
import com.example.core.model.MotionProfile
import com.example.core.model.StatsPeriod
import com.example.core.model.TimeSlotStat
import com.example.core.model.WatchStatistics
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.LocalLumaVisualConfig
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

data class CategorySliceUi(
    val category: MediaCategory,
    val label: String,
    val watchedMs: Long,
    val completedCount: Int,
    val color: Color,
)

@Composable
fun CategoryDonutCard(
    stats: WatchStatistics,
    moviesColor: Color,
    seriesColor: Color,
    animeColor: Color,
    selectedCategory: MediaCategory?,
    onSelectCategory: (MediaCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val slices = remember(
        stats.moviesWatchTimeMs,
        stats.seriesWatchTimeMs,
        stats.animeWatchTimeMs,
        stats.moviesCompletedCount,
        stats.seriesCompletedCount,
        stats.animeCompletedCount,
        moviesColor,
        seriesColor,
        animeColor,
    ) {
        listOf(
            CategorySliceUi(
                category = MediaCategory.MOVIES,
                label = "Películas",
                watchedMs = stats.moviesWatchTimeMs,
                completedCount = stats.moviesCompletedCount,
                color = moviesColor,
            ),
            CategorySliceUi(
                category = MediaCategory.SERIES,
                label = "Series",
                watchedMs = stats.seriesWatchTimeMs,
                completedCount = stats.seriesCompletedCount,
                color = seriesColor,
            ),
            CategorySliceUi(
                category = MediaCategory.ANIME,
                label = "Anime",
                watchedMs = stats.animeWatchTimeMs,
                completedCount = stats.animeCompletedCount,
                color = animeColor,
            ),
        )
    }
    val totalMs = slices.sumOf { it.watchedMs }
    val focusedSlice = slices.firstOrNull { it.category == selectedCategory }

    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = when (visualConfig.motionProfile) {
            MotionProfile.FLUID_120HZ -> spring(stiffness = 220f, dampingRatio = 0.85f)
            MotionProfile.REDUCED -> tween(180)
            MotionProfile.INSTANT -> snap()
        },
        label = "donut_sweep",
    )

    FrostedGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = 0.60f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Distribución automática",
                        style = MaterialTheme.typography.titleMedium,
                        color = visualConfig.inkPrimary,
                    )
                    Text(
                        text = "Toca una categoría para inspeccionar",
                        style = MaterialTheme.typography.labelSmall,
                        color = visualConfig.inkTertiary,
                    )
                }
                if (selectedCategory != null) {
                    Surface(
                        color = visualConfig.subtleSurfaceFill,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectCategory(null) },
                    ) {
                        Text(
                            text = "Ver todo",
                            style = MaterialTheme.typography.labelSmall,
                            color = visualConfig.accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(144.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(144.dp)
                            .pointerInput(slices, totalMs, selectedCategory) {
                                detectTapGestures { offset ->
                                    if (totalMs <= 0L) return@detectTapGestures
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = offset.x - cx
                                    val dy = offset.y - cy
                                    val dist = hypot(dx, dy)
                                    val outerR = size.width / 2f
                                    val innerR = outerR * 0.42f
                                    if (dist !in innerR..outerR) {
                                        onSelectCategory(null)
                                        return@detectTapGestures
                                    }
                                    var angle = ((atan2(dy, dx) * 180.0 / PI) + 90.0).toFloat()
                                    if (angle < 0f) angle += 360f
                                    var acc = 0f
                                    for (slice in slices) {
                                        val sweep = (slice.watchedMs.toFloat() / totalMs.toFloat()) * 360f
                                        if (angle in acc..(acc + sweep) && slice.watchedMs > 0L) {
                                            val next = if (selectedCategory == slice.category) null else slice.category
                                            onSelectCategory(next)
                                            break
                                        }
                                        acc += sweep
                                    }
                                }
                            },
                    ) {
                        val strokePx = 22.dp.toPx()
                        val pad = strokePx / 2f + 4.dp.toPx()
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        val topLeft = Offset(pad, pad)

                        drawArc(
                            color = visualConfig.trackSubtle,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx),
                        )

                        if (totalMs > 0L) {
                            var startAngle = -90f
                            val gapDegrees = if (slices.count { it.watchedMs > 0L } > 1) 4f else 0f
                            slices.forEach { slice ->
                                if (slice.watchedMs <= 0L) return@forEach
                                val rawSweep = (slice.watchedMs.toFloat() / totalMs.toFloat()) * 360f * animProgress
                                val sweep = (rawSweep - gapDegrees).coerceAtLeast(2f)
                                val isSelected = selectedCategory == null || selectedCategory == slice.category
                                drawArc(
                                    color = if (isSelected) slice.color else slice.color.copy(alpha = 0.28f),
                                    startAngle = startAngle + gapDegrees / 2f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(
                                        width = if (selectedCategory == slice.category) strokePx + 4.dp.toPx() else strokePx,
                                        cap = StrokeCap.Butt,
                                    ),
                                )
                                startAngle += rawSweep
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val centerMs = focusedSlice?.watchedMs ?: totalMs
                        val centerLabel = focusedSlice?.label ?: stats.period.label
                        Text(
                            text = centerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = focusedSlice?.color ?: visualConfig.inkTertiary,
                            maxLines = 1,
                        )
                        Text(
                            text = FormatUtils.formatWatchTimeHuman(centerMs),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = visualConfig.inkPrimary,
                        )
                        if (focusedSlice != null && totalMs > 0L) {
                            val pct = ((focusedSlice.watchedMs * 100f) / totalMs.toFloat()).roundToInt()
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = focusedSlice.color,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    slices.forEach { slice ->
                        val isFocused = selectedCategory == slice.category
                        val pct = if (totalMs > 0L) {
                            ((slice.watchedMs * 100f) / totalMs.toFloat()).roundToInt()
                        } else 0
                        Surface(
                            color = if (isFocused) slice.color.copy(alpha = 0.14f) else visualConfig.subtleSurfaceFill,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isFocused) slice.color.copy(alpha = 0.55f) else visualConfig.subtleBorderColor,
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectCategory(if (isFocused) null else slice.category)
                                }
                                .testTag("stats_category_${slice.category.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(slice.color),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = slice.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = visualConfig.inkPrimary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "${slice.completedCount} comp.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = visualConfig.inkTertiary,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = FormatUtils.formatWatchTimeHuman(slice.watchedMs),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = visualConfig.inkPrimary,
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = slice.color,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TemporalStackedBarCard(
    period: StatsPeriod,
    breakdown: List<DailyWatchStat>,
    moviesColor: Color,
    seriesColor: Color,
    animeColor: Color,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val maxDayMs = remember(breakdown) {
        breakdown.maxOfOrNull { it.totalMs }?.coerceAtLeast(60_000L) ?: 60_000L
    }
    val inspected = selectedIndex?.let { breakdown.getOrNull(it) }

    FrostedGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = 0.58f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (period) {
                        StatsPeriod.TODAY -> "Hoy vs promedio"
                        StatsPeriod.WEEK -> "Actividad de 7 días"
                        StatsPeriod.MONTH -> "Bloques de 30 días"
                        StatsPeriod.ALL_TIME -> "Últimos 6 meses"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = visualConfig.inkPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsLegendDot(color = moviesColor, label = "Peli", textColor = visualConfig.inkSecondary)
                    StatsLegendDot(color = seriesColor, label = "Serie", textColor = visualConfig.inkSecondary)
                    StatsLegendDot(color = animeColor, label = "Anime", textColor = visualConfig.inkSecondary)
                }
            }

            AnimatedVisibility(visible = inspected != null) {
                inspected?.let { item ->
                    Surface(
                        color = visualConfig.subtleSurfaceFill,
                        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.dayLabel}: ${FormatUtils.formatWatchTimeHuman(item.totalMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = visualConfig.inkPrimary,
                            )
                            Text(
                                text = "P ${FormatUtils.formatWatchTimeHuman(item.moviesMs)} · S ${FormatUtils.formatWatchTimeHuman(item.seriesMs)} · A ${FormatUtils.formatWatchTimeHuman(item.animeMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = visualConfig.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .pointerInput(breakdown, selectedIndex) {
                        detectTapGestures { offset ->
                            if (breakdown.isEmpty()) return@detectTapGestures
                            val slotWidth = size.width / breakdown.size.toFloat()
                            val idx = (offset.x / slotWidth).toInt().coerceIn(0, breakdown.lastIndex)
                            onSelectIndex(if (selectedIndex == idx) null else idx)
                        }
                    }
                    .testTag("stats_bar_chart"),
            ) {
                if (breakdown.isEmpty()) return@Canvas
                val slotWidth = size.width / breakdown.size.toFloat()
                val barWidth = (slotWidth * 0.46f).coerceIn(18.dp.toPx(), 40.dp.toPx())

                breakdown.forEachIndexed { index, item ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val left = centerX - barWidth / 2f
                    val isSelected = selectedIndex == null || selectedIndex == index

                    drawRoundRect(
                        color = if (selectedIndex == index) {
                            visualConfig.accentColor.copy(alpha = 0.16f)
                        } else {
                            visualConfig.subtleSurfaceFill
                        },
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    )

                    val totalRatio = (item.totalMs.toFloat() / maxDayMs.toFloat()).coerceIn(0f, 1f)
                    if (totalRatio > 0f) {
                        val totalH = (size.height * totalRatio).coerceAtLeast(8.dp.toPx())
                        val alphaMul = if (isSelected) 1f else 0.34f
                        val movieH = totalH * (item.moviesMs.toFloat() / item.totalMs.toFloat())
                        val seriesH = totalH * (item.seriesMs.toFloat() / item.totalMs.toFloat())
                        val animeH = (totalH - movieH - seriesH).coerceAtLeast(0f)

                        var currentBottom = size.height
                        if (movieH > 0f) {
                            drawRoundRect(
                                color = moviesColor.copy(alpha = alphaMul),
                                topLeft = Offset(left, currentBottom - movieH),
                                size = Size(barWidth, movieH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            )
                            currentBottom -= movieH
                        }
                        if (seriesH > 0f) {
                            drawRoundRect(
                                color = seriesColor.copy(alpha = alphaMul),
                                topLeft = Offset(left, currentBottom - seriesH),
                                size = Size(barWidth, seriesH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            )
                            currentBottom -= seriesH
                        }
                        if (animeH > 0f) {
                            drawRoundRect(
                                color = animeColor.copy(alpha = alphaMul),
                                topLeft = Offset(left, currentBottom - animeH),
                                size = Size(barWidth, animeH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                breakdown.forEachIndexed { index, day ->
                    Text(
                        text = day.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedIndex == index) visualConfig.accentColor else visualConfig.inkSecondary,
                        fontWeight = if (selectedIndex == index) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
fun TimeOfDayBars(
    slots: List<TimeSlotStat>,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val maxMs = slots.maxOfOrNull { it.watchedMs }?.coerceAtLeast(1L) ?: 1L
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        slots.forEach { entry ->
            val ratio = (entry.watchedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = entry.slot.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                    modifier = Modifier.width(68.dp),
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(visualConfig.trackSubtle),
                ) {
                    if (entry.watchedMs > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio.coerceAtLeast(0.06f))
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(visualConfig.accentColor),
                        )
                    }
                }
                Text(
                    text = if (entry.watchedMs > 0L) FormatUtils.formatWatchTimeHuman(entry.watchedMs) else "—",
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkPrimary,
                    modifier = Modifier.width(54.dp),
                )
            }
        }
    }
}

@Composable
private fun StatsLegendDot(color: Color, label: String, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = textColor)
    }
}
