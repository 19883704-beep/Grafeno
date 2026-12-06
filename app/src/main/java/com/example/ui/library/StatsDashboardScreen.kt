package com.example.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.LiveWatchSession
import com.example.core.model.MediaCategory
import com.example.core.model.MotionProfile
import com.example.core.model.StatsPeriod
import com.example.core.model.TitleWatchStat
import com.example.core.model.WatchStatistics
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletLight
import com.example.ui.theme.LocalLumaVisualConfig
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatsDashboardScreen(
    stats: WatchStatistics,
    selectedPeriod: StatsPeriod,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onUpdateDailyGoalMinutes: (Int) -> Unit,
    onOpenPlayer: (String) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val moviesColor = visualConfig.accentColor
    val seriesColor = visualConfig.amberAccent
    val animeColor = if (visualConfig.isLight) ElectricVioletLight else ElectricViolet

    var selectedCategory by remember(selectedPeriod) { mutableStateOf<MediaCategory?>(null) }
    var selectedBarIndex by remember(selectedPeriod) { mutableStateOf<Int?>(null) }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("stats_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + 14.dp,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.section_stats),
                                style = MaterialTheme.typography.headlineMedium,
                                color = visualConfig.inkPrimary,
                            )
                            Text(
                                text = "Lectura real en pantalla • Películas, Series y Anime",
                                style = MaterialTheme.typography.labelSmall,
                                color = visualConfig.inkSecondary,
                            )
                        }
                        Surface(
                            color = visualConfig.subtleSurfaceFill,
                            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Clasificación automática",
                                    tint = visualConfig.accentColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Auto IA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = visualConfig.accentColor,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatsPeriod.entries.forEach { period ->
                            val selected = period == selectedPeriod
                            Surface(
                                color = if (selected) visualConfig.accentColor else visualConfig.subtleSurfaceFill,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) visualConfig.accentColor else visualConfig.subtleBorderColor,
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .sizeIn(minWidth = 68.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectPeriod(period) }
                                    .testTag("stats_period_${period.name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = period.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) visualConfig.onAccentColor else visualConfig.inkPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = stats.liveSession != null) {
                    stats.liveSession?.let { live ->
                        LiveSessionHeroCard(
                            session = live,
                            categoryColor = when (live.category) {
                                MediaCategory.ANIME -> animeColor
                                MediaCategory.SERIES -> seriesColor
                                else -> moviesColor
                            },
                            onOpenPlayer = { onOpenPlayer(live.videoUri) },
                        )
                    }
                }
            }

            item {
                DailyGoalAndStreakCard(
                    stats = stats,
                    onUpdateDailyGoalMinutes = onUpdateDailyGoalMinutes,
                )
            }

            item {
                CategoryDonutCard(
                    stats = stats,
                    moviesColor = moviesColor,
                    seriesColor = seriesColor,
                    animeColor = animeColor,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                )
            }

            item {
                TemporalStackedBarCard(
                    period = stats.period,
                    breakdown = stats.dailyBreakdown,
                    moviesColor = moviesColor,
                    seriesColor = seriesColor,
                    animeColor = animeColor,
                    selectedIndex = selectedBarIndex,
                    onSelectIndex = { selectedBarIndex = it },
                )
            }

            item {
                HabitsAndScheduleCard(stats = stats)
            }

            item {
                TopTitlesCard(
                    titles = stats.topTitles,
                    moviesColor = moviesColor,
                    seriesColor = seriesColor,
                    animeColor = animeColor,
                    onOpenPlayer = onOpenPlayer,
                )
            }
        }
    }
}

@Composable
private fun LiveSessionHeroCard(
    session: LiveWatchSession,
    categoryColor: Color,
    onOpenPlayer: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (visualConfig.motionProfile == MotionProfile.INSTANT) 10 else 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_dot",
    )

    FrostedGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenPlayer)
            .testTag("stats_live_session_card"),
        shape = RoundedCornerShape(22.dp),
        containerAlpha = 0.70f,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(visualConfig.emeraldAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            if (session.isActivelyPlaying) {
                                visualConfig.emeraldAccent.copy(alpha = pulseAlpha)
                            } else {
                                visualConfig.amberAccent
                            },
                        ),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (session.isActivelyPlaying) "SESIÓN EN VIVO" else "SESIÓN EN PAUSA",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (session.isActivelyPlaying) visualConfig.emeraldAccent else visualConfig.amberAccent,
                    )
                    Surface(
                        color = categoryColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = session.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = categoryColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = visualConfig.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatDuration(session.sessionWatchedMs),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = visualConfig.inkPrimary,
                )
                Text(
                    text = String.format(Locale.US, "%.2gx", session.speed),
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                )
            }
        }
    }
}

@Composable
private fun DailyGoalAndStreakCard(
    stats: WatchStatistics,
    onUpdateDailyGoalMinutes: (Int) -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val goalMs = stats.dailyGoalMinutes.coerceAtLeast(15) * 60_000L
    val goalFraction = (stats.todayWatchTimeMs.toFloat() / goalMs.toFloat()).coerceIn(0f, 1f)
    val goalPct = ((stats.todayWatchTimeMs.toFloat() / goalMs.toFloat()) * 100f).roundToInt().coerceAtLeast(0)
    val goalPresets = listOf(30, 60, 120, 180)

    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = 0.64f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(96.dp)) {
                        val stroke = 10.dp.toPx()
                        val pad = stroke / 2f + 2.dp.toPx()
                        val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                        drawArc(
                            color = visualConfig.trackSubtle,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = arcSize,
                            style = Stroke(width = stroke),
                        )
                        if (goalFraction > 0f) {
                            drawArc(
                                color = if (goalPct >= 100) visualConfig.emeraldAccent else visualConfig.accentColor,
                                startAngle = -90f,
                                sweepAngle = 360f * goalFraction,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$goalPct%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (goalPct >= 100) visualConfig.emeraldAccent else visualConfig.accentColor,
                        )
                        Text(
                            text = "Meta hoy",
                            style = MaterialTheme.typography.labelSmall,
                            color = visualConfig.inkTertiary,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = FormatUtils.formatWatchTimeHuman(stats.totalWatchTimeMs),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = visualConfig.inkPrimary,
                    )
                    Text(
                        text = "Hoy: ${FormatUtils.formatWatchTimeHuman(stats.todayWatchTimeMs)} / ${stats.dailyGoalMinutes} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = visualConfig.inkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MiniStatChip(
                            icon = Icons.Rounded.LocalFireDepartment,
                            tint = visualConfig.amberAccent,
                            label = "${stats.currentStreakDays}d racha",
                            subLabel = "Mejor ${stats.bestStreakDays}d",
                        )
                        MiniStatChip(
                            icon = Icons.Rounded.CheckCircle,
                            tint = visualConfig.emeraldAccent,
                            label = "${stats.completedTitlesCount}/${stats.totalLibraryTitlesCount}",
                            subLabel = "Completados",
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
                    text = "Meta diaria",
                    style = MaterialTheme.typography.labelMedium,
                    color = visualConfig.inkSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    goalPresets.forEach { min ->
                        val active = stats.dailyGoalMinutes == min
                        val label = if (min < 60) "${min}m" else "${min / 60}h"
                        Surface(
                            color = if (active) visualConfig.accentColor else visualConfig.subtleSurfaceFill,
                            border = BorderStroke(
                                1.dp,
                                if (active) visualConfig.accentColor else visualConfig.subtleBorderColor,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onUpdateDailyGoalMinutes(min) }
                                .testTag("goal_chip_$min"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) visualConfig.onAccentColor else visualConfig.inkPrimary,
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
private fun MiniStatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    subLabel: String,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = subLabel,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = visualConfig.inkPrimary,
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkTertiary,
            )
        }
    }
}

@Composable
private fun HabitsAndScheduleCard(stats: WatchStatistics) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = 0.58f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = visualConfig.subtleSurfaceFill,
                    border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Velocidad promedio",
                            tint = visualConfig.accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.2gx", stats.weightedAverageSpeed),
                                style = MaterialTheme.typography.titleMedium,
                                color = visualConfig.inkPrimary,
                            )
                            Text(
                                text = "Ritmo medio",
                                style = MaterialTheme.typography.labelSmall,
                                color = visualConfig.inkTertiary,
                            )
                        }
                    }
                }

                Surface(
                    color = visualConfig.subtleSurfaceFill,
                    border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Horario favorito",
                            tint = visualConfig.amberAccent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stats.peakTimeSlot?.label ?: "Sin datos",
                                style = MaterialTheme.typography.titleMedium,
                                color = visualConfig.inkPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = stats.peakTimeSlot?.rangeLabel ?: "Horario pico",
                                style = MaterialTheme.typography.labelSmall,
                                color = visualConfig.inkTertiary,
                            )
                        }
                    }
                }
            }

            if (stats.timeOfDayBreakdown.isNotEmpty()) {
                TimeOfDayBars(slots = stats.timeOfDayBreakdown)
            }
        }
    }
}

@Composable
private fun TopTitlesCard(
    titles: List<TitleWatchStat>,
    moviesColor: Color,
    seriesColor: Color,
    animeColor: Color,
    onOpenPlayer: (String) -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                    contentDescription = "Top títulos vistos",
                    tint = visualConfig.accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Top títulos del periodo",
                    style = MaterialTheme.typography.titleMedium,
                    color = visualConfig.inkPrimary,
                )
            }

            if (titles.isEmpty()) {
                Text(
                    text = "Reproduce una película, serie o anime para ver tu ranking en tiempo real.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = visualConfig.inkSecondary,
                )
            } else {
                titles.forEachIndexed { index, item ->
                    val catColor = when (item.category) {
                        MediaCategory.ANIME -> animeColor
                        MediaCategory.SERIES -> seriesColor
                        else -> moviesColor
                    }
                    Surface(
                        color = visualConfig.subtleSurfaceFill,
                        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPlayer(item.videoUri) }
                            .testTag("stats_top_title_$index"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = catColor,
                                modifier = Modifier.width(26.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = visualConfig.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        color = catColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = item.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = catColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (item.progressFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(visualConfig.trackSubtle),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(item.progressFraction)
                                                .height(3.dp)
                                                .clip(CircleShape)
                                                .background(if (item.isCompleted) visualConfig.emeraldAccent else catColor),
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FormatUtils.formatWatchTimeHuman(item.watchedMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = visualConfig.inkPrimary,
                                )
                                Icon(
                                    imageVector = if (item.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.PlayCircle,
                                    contentDescription = if (item.isCompleted) "Completado" else "Reproducir",
                                    tint = if (item.isCompleted) visualConfig.emeraldAccent else visualConfig.inkTertiary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
