package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AppBackdropMode
import com.example.core.model.CatalogTitle
import com.example.core.model.MediaCategory
import com.example.core.model.VideoItem
import com.example.core.util.FormatUtils
import com.example.ui.components.FloatingCircularBackButton
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.AbyssalObsidian
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TitleDetailOverlay(
    title: CatalogTitle,
    onClose: () -> Unit,
    onPlayVideo: (String) -> Unit,
    onEditVideo: (VideoItem) -> Unit,
    onAutoIdentifyVideo: (VideoItem) -> Unit,
) {
    BackHandler { onClose() }

    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val surfaceBg = visualConfig.canvasColor
    val primaryTarget = remember(title) { title.primaryPlayableVideo }

    val availableSeasons = remember(title.episodes) {
        title.episodes.map { it.seasonNumber ?: 1 }.distinct().sorted()
    }
    var selectedSeason by remember(title.groupKey) {
        mutableIntStateOf(primaryTarget.seasonNumber ?: availableSeasons.firstOrNull() ?: 1)
    }
    if (selectedSeason !in availableSeasons && availableSeasons.isNotEmpty()) {
        selectedSeason = availableSeasons.first()
    }

    val visibleEpisodes = remember(title.episodes, selectedSeason) {
        if (availableSeasons.size <= 1) {
            title.episodes
        } else {
            title.episodes.filter { (it.seasonNumber ?: 1) == selectedSeason }
        }
    }

    var expandSynopsis by remember(title.groupKey) { mutableStateOf(false) }
    val listState = remember(title.groupKey) { LazyListState() }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scrollThresholdPx = with(LocalDensity.current) { 36.dp.roundToPx() }
    val isScrolled by remember(listState, scrollThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrollThresholdPx
        }
    }
    val inlineBackProgress by animateFloatAsState(
        targetValue = if (isScrolled) 0f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 200),
        label = "detail_inline_back_morph",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceBg)
            .navigationBarsPadding()
            .testTag("title_detail_overlay"),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .testTag("title_detail_list"),
            contentPadding = PaddingValues(bottom = 36.dp),
        ) {
            // 1. Netflix Hero Backdrop Header
            item(key = "hero_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                ) {
                    PosterArtwork(
                        thumbnailPath = title.coverThumbnailPath,
                        posterRemoteUrl = title.coverPosterRemoteUrl,
                        accentColorArgb = title.accentColorArgb,
                        contentDescription = title.displayTitle,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Smooth cinematic gradient fade into surfaceBg
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to AbyssalObsidian.copy(alpha = 0.52f),
                                    0.38f to Color.Transparent,
                                    0.72f to surfaceBg.copy(alpha = 0.78f),
                                    1.0f to surfaceBg,
                                ),
                            ),
                    )

                    // Top bar (Top-left Back + Category badge + Edit)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FrostedGlassSurface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer {
                                        alpha = inlineBackProgress.coerceIn(0f, 1f)
                                        val s = 0.72f + 0.28f * inlineBackProgress
                                        scaleX = s
                                        scaleY = s
                                    },
                                shape = CircleShape,
                                containerAlpha = if (visualConfig.isLight) 0.88f else 0.76f,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .clickable(enabled = !isScrolled, onClick = onClose)
                                        .testTag("detail_close_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = visualConfig.inkPrimary,
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = AbyssalObsidian.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (title.category == MediaCategory.MOVIES) {
                                            Icons.Rounded.Movie
                                        } else {
                                            Icons.Rounded.LiveTv
                                        },
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = title.category.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                        ),
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        FrostedGlassSurface(
                            modifier = Modifier.size(48.dp),
                            shape = CircleShape,
                            containerAlpha = if (visualConfig.isLight) 0.88f else 0.76f,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .clickable { onEditVideo(primaryTarget) }
                                    .testTag("detail_edit_button"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.cd_edit_metadata),
                                    tint = visualConfig.inkPrimary,
                                )
                            }
                        }
                    }

                    // Bottom Title & Resolution Kicker
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title.displayTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = visualConfig.inkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("detail_title_text"),
                        )
                    }
                }
            }

            // 2. Metadata Strip + Primary Netflix CTAs
            item(key = "metadata_and_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        title.releaseYear?.let { year ->
                            DetailBadgePill(text = year.toString(), highlight = true)
                        }
                        if (title.isEpisodic) {
                            val seasonsLabel = if (availableSeasons.size > 1) {
                                "${availableSeasons.size} temporadas • ${title.episodes.size} cap."
                            } else {
                                "${title.episodes.size} ${if (title.episodes.size == 1) "capítulo" else "capítulos"}"
                            }
                            DetailBadgePill(text = seasonsLabel)
                        } else if (primaryTarget.durationMs > 0L) {
                            DetailBadgePill(text = FormatUtils.formatWatchTimeHuman(primaryTarget.durationMs))
                        }
                        DetailBadgePill(text = primaryTarget.resolutionLabel)
                        DetailBadgePill(text = primaryTarget.metadataSource.label)
                    }

                    // Primary Play / Resume CTA
                    val epLabel = formatEpisodeCode(primaryTarget)
                    val isResumable = primaryTarget.lastPositionMs > 3_000L && primaryTarget.progressFraction < 0.96f
                    val primaryCtaText = when {
                        title.isEpisodic && isResumable -> "Continuar $epLabel"
                        title.isEpisodic -> "Reproducir $epLabel"
                        isResumable -> "Continuar (${FormatUtils.formatDuration(primaryTarget.lastPositionMs)})"
                        else -> "Reproducir"
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onPlayVideo(primaryTarget.uri) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("detail_play_primary_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = visualConfig.onAccentColor,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = primaryCtaText,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        if (isResumable) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(visualConfig.trackSubtle),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(primaryTarget.progressFraction)
                                        .height(3.dp)
                                        .background(accent),
                                )
                            }
                        }
                    }

                    // Secondary actions: Edit & Auto-identify
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onEditVideo(primaryTarget) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_secondary_edit_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = visualConfig.inkPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Editar ficha", color = visualConfig.inkPrimary, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { onAutoIdentifyVideo(primaryTarget) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_auto_identify_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Autocompletar", color = accent, maxLines = 1)
                        }
                    }
                }
            }

            // 3. Synopsis + Studio/Author + Genres
            item(key = "synopsis_credits") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val synopsisText = title.synopsis?.takeIf { it.isNotBlank() }
                    if (synopsisText != null) {
                        Text(
                            text = synopsisText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = visualConfig.inkPrimary,
                            maxLines = if (expandSynopsis) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { expandSynopsis = !expandSynopsis },
                        )
                    } else {
                        FrostedGlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onAutoIdentifyVideo(primaryTarget) },
                            shape = RoundedCornerShape(14.dp),
                            containerAlpha = 0.50f,
                        ) {
                            Text(
                                text = "Sin descripción guardada. Toca aquí o en \"Autocompletar\" para obtener sinopsis, estudio, géneros y carátula.",
                                style = MaterialTheme.typography.bodySmall,
                                color = visualConfig.inkSecondary,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    FrostedGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        containerAlpha = 0.52f,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val studioLabel = when (title.category) {
                                MediaCategory.ANIME -> "Casa animadora / Estudio"
                                MediaCategory.SERIES -> "Estudio / Cadena / Creador"
                                else -> "Director / Estudio"
                            }
                            CreditLine(
                                label = studioLabel,
                                value = title.studioOrAuthor?.takeIf { it.isNotBlank() } ?: "Sin especificar",
                            )

                            val genresList = title.genres
                                ?.split(',')
                                ?.map { it.trim() }
                                ?.filter { it.isNotBlank() }
                                .orEmpty()
                            if (genresList.isNotEmpty()) {
                                Text(
                                    text = "Géneros",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = visualConfig.inkTertiary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    genresList.forEach { genre ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accent.copy(alpha = 0.13f),
                                        ) {
                                            Text(
                                                text = genre,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                CreditLine(label = "Géneros", value = "Sin clasificar")
                            }

                            CreditLine(
                                label = "Carpeta y formato",
                                value = "${primaryTarget.folderName} • ${primaryTarget.containerFormat} (${FormatUtils.formatFileSize(primaryTarget.sizeBytes)})",
                            )
                        }
                    }
                }
            }

            // 4. Episodes / Seasons Section (Netflix style)
            if (title.isEpisodic) {
                item(key = "episodes_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(color = visualConfig.subtleBorderColor)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Episodios",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = visualConfig.inkPrimary,
                            )
                            Text(
                                text = "${visibleEpisodes.size} disponibles",
                                style = MaterialTheme.typography.labelMedium,
                                color = visualConfig.inkSecondary,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            availableSeasons.forEach { season ->
                                val selected = season == selectedSeason
                                Surface(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedSeason = season }
                                        .testTag("detail_season_pill_$season"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) accent else visualConfig.subtleSurfaceFill,
                                    border = if (selected) null else BorderStroke(1.dp, visualConfig.subtleBorderColor),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "Temporada $season",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) visualConfig.onAccentColor else visualConfig.inkPrimary,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                itemsIndexed(
                    items = visibleEpisodes,
                    key = { _, ep -> "detail_ep_${ep.uri}" },
                ) { index, episode ->
                    NetflixEpisodeRow(
                        index = index,
                        episode = episode,
                        seriesDisplayTitle = title.displayTitle,
                        seriesSynopsis = title.synopsis,
                        onPlay = { onPlayVideo(episode.uri) },
                        onEdit = { onEditVideo(episode) },
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
        ) {
            FloatingCircularBackButton(
                visible = isScrolled,
                onClick = onClose,
                contentDescription = stringResource(R.string.cd_back),
                testTag = "detail_floating_back_button",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = statusBarTop + 10.dp),
            )
        }
    }
}

@Composable
private fun NetflixEpisodeRow(
    index: Int,
    episode: VideoItem,
    seriesDisplayTitle: String,
    seriesSynopsis: String?,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val epNumber = episode.episodeNumber ?: (index + 1)
    val cleanEpTitle = remember(episode.title, seriesDisplayTitle) {
        buildCleanEpisodeLabel(episode, seriesDisplayTitle, epNumber)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("detail_episode_row"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp)),
            ) {
                PosterArtwork(
                    thumbnailPath = episode.thumbnailPath,
                    posterRemoteUrl = episode.posterRemoteUrl,
                    accentColorArgb = episode.accentColorArgb,
                    contentDescription = cleanEpTitle,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(AbyssalObsidian.copy(alpha = 0.65f)),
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

                if (episode.progressFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(episode.progressFraction)
                                .height(3.dp)
                                .background(accent),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "$epNumber. $cleanEpTitle",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = visualConfig.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val durText = if (episode.durationMs > 0L) FormatUtils.formatWatchTimeHuman(episode.durationMs) else episode.containerFormat
                    Text(
                        text = "$durText • ${episode.resolutionLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (episode.progressFraction > 0.01f) accent else visualConfig.inkSecondary,
                    )
                    if (!episode.sidecarSubtitleUri.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = "Subtítulos",
                            tint = visualConfig.inkTertiary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("detail_episode_edit_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cd_edit_metadata),
                    tint = visualConfig.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        val epPlot = episode.synopsis?.takeIf { it.isNotBlank() && it != seriesSynopsis }
        if (epPlot != null) {
            Text(
                text = epPlot,
                style = MaterialTheme.typography.bodySmall,
                color = visualConfig.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailBadgePill(
    text: String,
    highlight: Boolean = false,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) visualConfig.accentColor.copy(alpha = 0.16f) else visualConfig.subtleSurfaceFill,
        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (highlight) visualConfig.accentColor else visualConfig.inkSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CreditLine(
    label: String,
    value: String,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = visualConfig.inkTertiary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = visualConfig.inkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatEpisodeCode(video: VideoItem): String {
    val s = video.seasonNumber
    val e = video.episodeNumber
    return when {
        s != null && e != null -> "T$s:E%02d".format(e)
        e != null -> "Ep. %02d".format(e)
        else -> ""
    }
}

private fun buildCleanEpisodeLabel(
    episode: VideoItem,
    seriesDisplayTitle: String,
    fallbackEpNumber: Int,
): String {
    val trimmed = episode.title
        .removePrefix(seriesDisplayTitle)
        .trimStart(' ', '-', ':', '–', '—')
        .trim()
    return if (trimmed.isBlank() || trimmed.equals(episode.title, ignoreCase = true) && episode.episodeNumber == null) {
        if (episode.title.equals(seriesDisplayTitle, ignoreCase = true)) {
            "Capítulo $fallbackEpNumber"
        } else {
            episode.title
        }
    } else {
        trimmed
    }
}
