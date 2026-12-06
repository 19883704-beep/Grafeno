package com.example.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.CatalogTitle
import com.example.core.model.ContinueWatchingEntry
import com.example.core.model.DecoderPreference
import com.example.core.model.LinkedFolder
import com.example.core.model.MediaCategory
import com.example.core.model.SeriesGroup
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoItem
import com.example.core.model.WatchStatistics
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.AbyssalObsidian
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.PearlSurface
import java.io.File

/**
 * Minimalist 2:3 vertical poster card showing strictly:
 * artwork, title, duration, and ultra-thin playback progress bar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerticalPosterCard(
    video: VideoItem,
    onClick: () -> Unit,
    onEditMetadata: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.78f),
        label = "poster_scale",
    )

    val cornerShape = RoundedCornerShape(visualConfig.posterCornerRadiusDp.dp)
    val posterAccent = visualConfig.posterAccentColor
    val borderAlpha = visualConfig.glassBorderOpacity.coerceIn(0f, 0.45f)
    val borderColor = if (visualConfig.isLight) {
        Color.White.copy(alpha = (borderAlpha * 1.9f).coerceIn(0f, 0.85f))
    } else {
        Color.White.copy(alpha = borderAlpha)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cornerShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onEditMetadata,
            )
            .testTag("vertical_poster_card"),
        shape = cornerShape,
        color = if (visualConfig.isLight) PearlSurface else Color(0xFF0E1420),
        shadowElevation = 0.dp,
        border = if (borderAlpha > 0.01f) {
            BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        if (visualConfig.isLight) posterAccent.copy(alpha = (borderAlpha * 0.95f).coerceIn(0f, 0.42f))
                        else borderColor.copy(alpha = borderColor.alpha * 0.35f),
                    ),
                ),
            )
        } else {
            null
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterArtwork(
                thumbnailPath = video.thumbnailPath,
                posterRemoteUrl = video.posterRemoteUrl,
                accentColorArgb = video.accentColorArgb,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
            )

            if (onEditMetadata != null) {
                IconButton(
                    onClick = onEditMetadata,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("poster_edit_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(AbyssalObsidian.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_metadata),
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // Velvet bottom scrim for crisp typography contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            0.72f to AbyssalObsidian.copy(alpha = 0.62f),
                            1.0f to AbyssalObsidian.copy(alpha = 0.94f),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (video.durationMs > 0L) {
                    Text(
                        text = FormatUtils.formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (video.progressFraction > 0.01f) posterAccent else InkSecondary,
                    )
                }
            }

            if (visualConfig.showPosterProgressBars && video.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.progressFraction)
                            .height(3.dp)
                            .background(posterAccent),
                    )
                }
            }
        }
    }
}

/**
 * Grouped 2:3 vertical poster card for "Seguir viendo" so each series/anime appears
 * at most once with its active episode indicator instead of loose episode cards.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingPosterCard(
    entry: ContinueWatchingEntry,
    onClick: () -> Unit,
    onEditMetadata: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.78f),
        label = "cw_poster_scale",
    )

    val cornerShape = RoundedCornerShape(visualConfig.posterCornerRadiusDp.dp)
    val posterAccent = visualConfig.posterAccentColor
    val borderAlpha = visualConfig.glassBorderOpacity.coerceIn(0f, 0.45f)
    val borderColor = if (visualConfig.isLight) {
        Color.White.copy(alpha = (borderAlpha * 1.9f).coerceIn(0f, 0.85f))
    } else {
        Color.White.copy(alpha = borderAlpha)
    }

    val title = entry.catalogTitle
    val active = entry.activeVideo
    val epBadge = remember(title.isEpisodic, active.seasonNumber, active.episodeNumber) {
        when {
            !title.isEpisodic -> null
            active.seasonNumber != null && active.episodeNumber != null ->
                "T${active.seasonNumber}:E%02d".format(active.episodeNumber)
            active.episodeNumber != null -> "Ep. %02d".format(active.episodeNumber)
            else -> title.category.label
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cornerShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onEditMetadata,
            )
            .testTag("continue_watching_poster_card"),
        shape = cornerShape,
        color = if (visualConfig.isLight) PearlSurface else Color(0xFF0E1420),
        shadowElevation = 0.dp,
        border = if (borderAlpha > 0.01f) {
            BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        if (visualConfig.isLight) posterAccent.copy(alpha = (borderAlpha * 0.95f).coerceIn(0f, 0.42f))
                        else borderColor.copy(alpha = borderColor.alpha * 0.35f),
                    ),
                ),
            )
        } else {
            null
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterArtwork(
                thumbnailPath = active.thumbnailPath ?: title.coverThumbnailPath,
                posterRemoteUrl = title.coverPosterRemoteUrl ?: active.posterRemoteUrl,
                accentColorArgb = title.accentColorArgb,
                contentDescription = title.displayTitle,
                modifier = Modifier.fillMaxSize(),
            )

            if (visualConfig.showGlassSpecularHighlight) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = 0.09f),
                                0.18f to Color.Transparent,
                            ),
                        ),
                )
            }

            if (visualConfig.showPosterBadges && epBadge != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = AbyssalObsidian.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Text(
                        text = epBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }

            if (onEditMetadata != null) {
                IconButton(
                    onClick = onEditMetadata,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("cw_poster_edit_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(AbyssalObsidian.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_metadata),
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            0.72f to AbyssalObsidian.copy(alpha = 0.62f),
                            1.0f to AbyssalObsidian.copy(alpha = 0.94f),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val remainingMs = (active.durationMs - active.lastPositionMs).coerceAtLeast(0L)
                val subText = when {
                    remainingMs > 0L && epBadge != null -> "$epBadge • resta ${FormatUtils.formatWatchTimeHuman(remainingMs)}"
                    remainingMs > 0L -> "Resta ${FormatUtils.formatWatchTimeHuman(remainingMs)}"
                    active.durationMs > 0L -> FormatUtils.formatDuration(active.durationMs)
                    else -> title.category.label
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = posterAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (visualConfig.showPosterProgressBars && active.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(active.progressFraction)
                            .height(3.dp)
                            .background(posterAccent),
                    )
                }
            }
        }
    }
}

/**
 * Unified 2:3 vertical poster card for a grouped CatalogTitle (Movie, Series, or Anime).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatalogTitlePosterCard(
    catalogTitle: CatalogTitle,
    onClick: () -> Unit,
    onEditMetadata: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.78f),
        label = "catalog_poster_scale",
    )

    val cornerShape = RoundedCornerShape(visualConfig.posterCornerRadiusDp.dp)
    val posterAccent = visualConfig.posterAccentColor
    val borderAlpha = visualConfig.glassBorderOpacity.coerceIn(0f, 0.45f)
    val borderColor = if (visualConfig.isLight) {
        Color.White.copy(alpha = (borderAlpha * 1.9f).coerceIn(0f, 0.85f))
    } else {
        Color.White.copy(alpha = borderAlpha)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cornerShape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onEditMetadata,
            )
            .testTag("catalog_poster_card"),
        shape = cornerShape,
        color = if (visualConfig.isLight) PearlSurface else Color(0xFF0E1420),
        shadowElevation = 0.dp,
        border = if (borderAlpha > 0.01f) {
            BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        if (visualConfig.isLight) posterAccent.copy(alpha = (borderAlpha * 0.95f).coerceIn(0f, 0.42f))
                        else borderColor.copy(alpha = borderColor.alpha * 0.35f),
                    ),
                ),
            )
        } else {
            null
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterArtwork(
                thumbnailPath = catalogTitle.coverThumbnailPath,
                posterRemoteUrl = catalogTitle.coverPosterRemoteUrl,
                accentColorArgb = catalogTitle.accentColorArgb,
                contentDescription = catalogTitle.displayTitle,
                modifier = Modifier.fillMaxSize(),
            )

            if (visualConfig.showGlassSpecularHighlight) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = 0.09f),
                                0.18f to Color.Transparent,
                            ),
                        ),
                )
            }

            if (visualConfig.showPosterBadges && catalogTitle.isEpisodic) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = AbyssalObsidian.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                ) {
                    Text(
                        text = "${catalogTitle.category.label} • ${catalogTitle.episodes.size} ep",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }

            if (onEditMetadata != null) {
                IconButton(
                    onClick = onEditMetadata,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("catalog_poster_edit_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(AbyssalObsidian.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.cd_edit_metadata),
                            tint = Color.White,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            0.72f to AbyssalObsidian.copy(alpha = 0.62f),
                            1.0f to AbyssalObsidian.copy(alpha = 0.94f),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = catalogTitle.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    catalogTitle.isEpisodic && catalogTitle.totalDurationMs > 0L ->
                        "${catalogTitle.episodes.size} cap • ${FormatUtils.formatWatchTimeHuman(catalogTitle.totalDurationMs)}"
                    catalogTitle.isEpisodic ->
                        "${catalogTitle.episodes.size} ${if (catalogTitle.episodes.size == 1) "capítulo" else "capítulos"}"
                    catalogTitle.totalDurationMs > 0L ->
                        FormatUtils.formatDuration(catalogTitle.totalDurationMs)
                    else -> catalogTitle.category.label
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (catalogTitle.overallProgress > 0.01f) posterAccent else InkSecondary,
                )
            }

            if (visualConfig.showPosterProgressBars && catalogTitle.overallProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(catalogTitle.overallProgress)
                            .height(3.dp)
                            .background(posterAccent),
                    )
                }
            }
        }
    }
}

/**
 * Minimalist 2:3 vertical poster card for grouped series/anime.
 */
@Composable
fun SeriesPosterCard(
    series: SeriesGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.78f),
        label = "series_poster_scale",
    )

    val cornerShape = RoundedCornerShape(visualConfig.posterCornerRadiusDp.dp)
    val posterAccent = visualConfig.posterAccentColor
    val borderAlpha = visualConfig.glassBorderOpacity.coerceIn(0f, 0.45f)
    val borderColor = if (visualConfig.isLight) {
        Color.White.copy(alpha = (borderAlpha * 1.9f).coerceIn(0f, 0.85f))
    } else {
        Color.White.copy(alpha = borderAlpha)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cornerShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("series_poster_card"),
        shape = cornerShape,
        color = if (visualConfig.isLight) PearlSurface else Color(0xFF0E1420),
        shadowElevation = 0.dp,
        border = if (borderAlpha > 0.01f) {
            BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        posterAccent.copy(alpha = (borderAlpha * 0.75f).coerceIn(0f, 0.42f)),
                    ),
                ),
            )
        } else {
            null
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterArtwork(
                thumbnailPath = series.coverThumbnailPath,
                posterRemoteUrl = series.coverPosterRemoteUrl,
                accentColorArgb = series.accentColorArgb,
                contentDescription = series.displayTitle,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            0.72f to AbyssalObsidian.copy(alpha = 0.62f),
                            1.0f to AbyssalObsidian.copy(alpha = 0.94f),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = series.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val durationPart = if (series.totalDurationMs > 0L) {
                    " • ${FormatUtils.formatWatchTimeHuman(series.totalDurationMs)}"
                } else ""
                Text(
                    text = "${series.episodes.size} ep$durationPart",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (series.overallProgress > 0.01f) posterAccent else InkSecondary,
                )
            }

            if (visualConfig.showPosterProgressBars && series.overallProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(series.overallProgress)
                            .height(3.dp)
                            .background(posterAccent),
                    )
                }
            }
        }
    }
}

@Composable
fun SeriesEpisodesSheetContent(
    series: SeriesGroup,
    onSelectEpisode: (VideoItem) -> Unit,
    onEditEpisodeMetadata: (VideoItem) -> Unit = {},
) {
    val visualConfig = LocalLumaVisualConfig.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = series.displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = visualConfig.inkPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))

        series.episodes.forEach { episode ->
            FrostedGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectEpisode(episode) }
                    .testTag("episode_row"),
                shape = RoundedCornerShape(16.dp),
                containerAlpha = 0.54f,
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(86.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(10.dp)),
                        ) {
                            PosterArtwork(
                                thumbnailPath = episode.thumbnailPath,
                                posterRemoteUrl = episode.posterRemoteUrl,
                                accentColorArgb = episode.accentColorArgb,
                                contentDescription = episode.title,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = episode.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = visualConfig.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (episode.durationMs > 0L) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = FormatUtils.formatDuration(episode.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (episode.progressFraction > 0.01f) visualConfig.accentColor else visualConfig.inkSecondary,
                                )
                            }
                        }

                        IconButton(
                            onClick = { onEditEpisodeMetadata(episode) },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.cd_edit_metadata),
                                tint = visualConfig.inkSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (episode.progressFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(visualConfig.trackSubtle),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(episode.progressFraction)
                                    .height(2.5.dp)
                                    .background(visualConfig.accentColor),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
internal fun PosterArtwork(
    thumbnailPath: String?,
    accentColorArgb: Long,
    contentDescription: String,
    modifier: Modifier = Modifier,
    posterRemoteUrl: String? = null,
) {
    val thumbFile = thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
    val cleanRemote = posterRemoteUrl?.takeIf { it.isNotBlank() }

    Box(modifier = modifier) {
        if (thumbFile != null) {
            AsyncImage(
                model = thumbFile,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val accent = Color(accentColorArgb)
            val fallbackHighlight = LocalLumaVisualConfig.current.posterAccentColor
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.72f),
                                AbyssalObsidian,
                                fallbackHighlight.copy(alpha = 0.20f),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        if (cleanRemote != null) {
            AsyncImage(
                model = cleanRemote,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

