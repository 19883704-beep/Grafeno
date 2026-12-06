package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AppBackdropMode
import com.example.core.model.CatalogTitle
import com.example.core.model.HeroBannerStyle
import com.example.core.model.MediaCategory
import com.example.core.model.VideoItem
import com.example.core.util.CatalogGrouper
import com.example.core.util.FormatUtils
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.AbyssalObsidian
import com.example.ui.theme.InkDarkPrimary
import com.example.ui.theme.InkDarkSecondary
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.PearlCanvas
import com.example.ui.theme.PearlSurface
import com.example.ui.theme.PureBlackAmoled

@Composable
fun NetflixHomeFeed(
    state: LibraryUiState,
    columns: Int,
    bottomPadding: Dp,
    onSelectCategory: (MediaCategory) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenTitleDetail: (CatalogTitle) -> Unit,
    onPlayVideo: (String) -> Unit,
    onEditMetadata: (VideoItem) -> Unit,
    onAddFolder: () -> Unit,
    onPickVideos: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val trimmedQuery = state.homeSearchQuery.trim()
    val isSearching = trimmedQuery.isNotBlank()

    BackHandler(enabled = state.isHomeSearchActive || isSearching) {
        onClearSearch()
    }

    val categoryFilteredTitles by remember(state.catalogTitles, state.homeCategoryFilter) {
        derivedStateOf {
            if (state.homeCategoryFilter == MediaCategory.ALL) {
                state.catalogTitles
            } else {
                state.catalogTitles.filter { it.category == state.homeCategoryFilter }
            }
        }
    }

    val searchResults by remember(categoryFilteredTitles, trimmedQuery) {
        derivedStateOf {
            if (trimmedQuery.isBlank()) {
                categoryFilteredTitles
            } else {
                val q = trimmedQuery.lowercase()
                categoryFilteredTitles.filter { title ->
                    title.displayTitle.lowercase().contains(q) ||
                        title.studioOrAuthor.orEmpty().lowercase().contains(q) ||
                        title.genres.orEmpty().lowercase().contains(q) ||
                        title.category.label.lowercase().contains(q)
                }
            }
        }
    }

    val featuredTitle = remember(state.catalogTitles, state.homeCategoryFilter) {
        CatalogGrouper.selectFeaturedTitle(state.catalogTitles, state.homeCategoryFilter)
    }

    val moviesRow = remember(state.catalogTitles) {
        state.catalogTitles.filter { it.category == MediaCategory.MOVIES }.take(12)
    }
    val seriesRow = remember(state.catalogTitles) {
        state.catalogTitles.filter { it.category == MediaCategory.SERIES }.take(12)
    }
    val animeRow = remember(state.catalogTitles) {
        state.catalogTitles.filter { it.category == MediaCategory.ANIME }.take(12)
    }

    val visibleContinueWatching = remember(state.continueWatching, state.homeCategoryFilter) {
        if (state.homeCategoryFilter == MediaCategory.ALL) {
            state.continueWatching
        } else {
            state.continueWatching.filter { it.catalogTitle.category == state.homeCategoryFilter }
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val showHero = !isSearching &&
        visualConfig.heroBannerStyle != HeroBannerStyle.HIDDEN &&
        featuredTitle != null &&
        state.catalogTitles.isNotEmpty()
    val cardSpacing = visualConfig.cardDensity.gridSpacingDp.dp

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = if (showHero) 0.dp else statusBarTop + 72.dp,
                bottom = bottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(cardSpacing),
            verticalArrangement = Arrangement.spacedBy(cardSpacing + 4.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("netflix_home_grid"),
        ) {
            if (state.catalogTitles.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "home_empty_library") {
                    HomeEmptyLibraryCard(
                        onAddFolder = onAddFolder,
                        onPickVideos = onPickVideos,
                    )
                }
            } else if (isSearching) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "search_results_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Resultados (${searchResults.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = visualConfig.inkPrimary,
                        )
                        Text(
                            text = "Limpiar",
                            style = MaterialTheme.typography.labelLarge,
                            color = visualConfig.accentColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearSearch)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                if (searchResults.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search_empty_results") {
                        HomeEmptySearchCard(
                            query = trimmedQuery,
                            onClearSearch = onClearSearch,
                        )
                    }
                } else {
                    items(searchResults, key = { "search_${it.groupKey}" }) { title ->
                        CatalogTitlePosterCard(
                            catalogTitle = title,
                            onClick = { onOpenTitleDetail(title) },
                            onEditMetadata = { onEditMetadata(title.primaryPlayableVideo) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            } else {
                if (visualConfig.heroBannerStyle != HeroBannerStyle.HIDDEN) {
                    featuredTitle?.let { hero ->
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hero_${hero.groupKey}") {
                            NetflixHeroBillboard(
                                title = hero,
                                isCompact = visualConfig.heroBannerStyle == HeroBannerStyle.COMPACT,
                                topInsetPadding = statusBarTop,
                                onPlayClick = { onPlayVideo(hero.primaryPlayableVideo.uri) },
                                onInfoClick = { onOpenTitleDetail(hero) },
                                onEditClick = { onEditMetadata(hero.primaryPlayableVideo) },
                            )
                        }
                    }
                }

                if (visibleContinueWatching.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "row_continue_watching") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            NetflixRowHeader(
                                title = stringResource(R.string.section_continue_watching),
                                badge = "${visibleContinueWatching.size}",
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(cardSpacing)) {
                                items(
                                    items = visibleContinueWatching,
                                    key = { "cw_${it.catalogTitle.groupKey}" },
                                ) { entry ->
                                    ContinueWatchingPosterCard(
                                        entry = entry,
                                        onClick = { onOpenTitleDetail(entry.catalogTitle) },
                                        onEditMetadata = { onEditMetadata(entry.activeVideo) },
                                        modifier = Modifier.width(144.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.homeCategoryFilter == MediaCategory.ALL) {
                    if (moviesRow.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "row_movies") {
                            NetflixCategoryRail(
                                sectionTitle = "Películas destacadas",
                                items = moviesRow,
                                onViewAll = { onSelectCategory(MediaCategory.MOVIES) },
                                onOpenTitleDetail = onOpenTitleDetail,
                                onEditMetadata = onEditMetadata,
                            )
                        }
                    }

                    if (seriesRow.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "row_series") {
                            NetflixCategoryRail(
                                sectionTitle = "Series para maratonear",
                                items = seriesRow,
                                onViewAll = { onSelectCategory(MediaCategory.SERIES) },
                                onOpenTitleDetail = onOpenTitleDetail,
                                onEditMetadata = onEditMetadata,
                            )
                        }
                    }

                    if (animeRow.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "row_anime") {
                            NetflixCategoryRail(
                                sectionTitle = "Anime seleccionado",
                                items = animeRow,
                                onViewAll = { onSelectCategory(MediaCategory.ANIME) },
                                onOpenTitleDetail = onOpenTitleDetail,
                                onEditMetadata = onEditMetadata,
                            )
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }, key = "grid_catalog_header") {
                    val sectionName = when (state.homeCategoryFilter) {
                        MediaCategory.ALL -> "Catálogo completo"
                        MediaCategory.MOVIES -> "Todas las películas"
                        MediaCategory.SERIES -> "Todas las series"
                        MediaCategory.ANIME -> "Todo el anime"
                    }
                    NetflixRowHeader(
                        title = sectionName,
                        badge = "${categoryFilteredTitles.size}",
                    )
                }

                if (categoryFilteredTitles.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "category_empty") {
                        FrostedGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            containerAlpha = 0.56f,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Aún no hay títulos en ${state.homeCategoryFilter.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = visualConfig.inkPrimary,
                                )
                                OutlinedButton(
                                    onClick = { onSelectCategory(MediaCategory.ALL) },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Ver todo el catálogo")
                                }
                            }
                        }
                    }
                } else {
                    items(categoryFilteredTitles, key = { "grid_${it.groupKey}" }) { title ->
                        CatalogTitlePosterCard(
                            catalogTitle = title,
                            onClick = { onOpenTitleDetail(title) },
                            onEditMetadata = { onEditMetadata(title.primaryPlayableVideo) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }

        // Subtle atmospheric veil only behind status bar so icons stay legible over bright posters
        val topScrimBase = visualConfig.canvasColor
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop + 44.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to topScrimBase.copy(alpha = if (visualConfig.isLight) 0.56f else 0.52f),
                        0.55f to topScrimBase.copy(alpha = if (visualConfig.isLight) 0.22f else 0.20f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        NetflixHomeTopBar(
            selectedCategory = state.homeCategoryFilter,
            isSearchExpanded = state.isHomeSearchActive,
            searchQuery = state.homeSearchQuery,
            onSelectCategory = onSelectCategory,
            onToggleSearch = onToggleSearch,
            onSearchQueryChange = onSearchQueryChange,
            onClearSearch = onClearSearch,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        )
    }
}

@Composable
private fun NetflixHeroBillboard(
    title: CatalogTitle,
    isCompact: Boolean,
    topInsetPadding: Dp,
    onPlayClick: () -> Unit,
    onInfoClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val primaryTarget = remember(title) { title.primaryPlayableVideo }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 150, dampingRatio = 0.80f),
        label = "hero_scale",
    )

    val cardBaseColor = visualConfig.canvasColor
    val heroPrimaryInk = if (visualConfig.isLight) InkDarkPrimary else Color.White
    val heroSecondaryInk = if (visualConfig.isLight) InkDarkSecondary else Color.White.copy(alpha = 0.78f)
    val heroShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val bleedPx = 16.dp.roundToPx()
                val placeable = measurable.measure(
                    constraints.copy(maxWidth = constraints.maxWidth + bleedPx * 2),
                )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.placeRelative(-bleedPx, 0)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val heroHeight = when {
            isCompact -> if (maxWidth >= 600.dp) 240.dp + topInsetPadding + 52.dp else 260.dp + topInsetPadding + 52.dp
            maxWidth >= 600.dp -> 356.dp + topInsetPadding + 56.dp
            else -> 404.dp + topInsetPadding + 56.dp
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .height(heroHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(heroShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onInfoClick,
                )
                .testTag("netflix_hero_billboard"),
            shape = heroShape,
            color = cardBaseColor,
            shadowElevation = 0.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PosterArtwork(
                    thumbnailPath = title.coverThumbnailPath,
                    posterRemoteUrl = title.coverPosterRemoteUrl,
                    accentColorArgb = title.accentColorArgb,
                    contentDescription = title.displayTitle,
                    modifier = Modifier.fillMaxSize(),
                )

                // Top scrim for legibility under status bar + bottom scrim tuned for Dark or Light mode legibility
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to if (visualConfig.isLight) PearlCanvas.copy(alpha = 0.24f) else AbyssalObsidian.copy(alpha = 0.42f),
                                0.22f to Color.Transparent,
                                0.56f to cardBaseColor.copy(alpha = if (visualConfig.isLight) 0.74f else 0.56f),
                                0.82f to cardBaseColor.copy(alpha = if (visualConfig.isLight) 0.96f else 0.92f),
                                1.0f to cardBaseColor,
                            ),
                        ),
                )

                // Top pills + quick edit positioned cleanly below the floating top pill & search orb
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(
                            top = topInsetPadding + 68.dp,
                            start = 16.dp,
                            end = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (visualConfig.showPosterBadges) {
                        Surface(
                            shape = CircleShape,
                            color = AbyssalObsidian.copy(alpha = 0.68f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = visualConfig.posterAccentColor,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "DESTACADO • ${title.category.label.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("hero_edit_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AbyssalObsidian.copy(alpha = 0.64f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.cd_edit_metadata),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // Bottom editorial content + Netflix Play & Info buttons
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title.displayTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = heroPrimaryInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("hero_title_text"),
                    )

                    val metaParts = buildList {
                        title.releaseYear?.let { add(it.toString()) }
                        add(primaryTarget.resolutionLabel)
                        if (title.isEpisodic) {
                            add("${title.episodes.size} cap.")
                        } else if (primaryTarget.durationMs > 0L) {
                            add(FormatUtils.formatWatchTimeHuman(primaryTarget.durationMs))
                        }
                        title.studioOrAuthor?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (!isCompact) {
                        title.synopsis?.takeIf { it.isNotBlank() }?.let { plot ->
                            Text(
                                text = plot,
                                style = MaterialTheme.typography.bodySmall,
                                color = heroSecondaryInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val epTag = remember(title.isEpisodic, primaryTarget.seasonNumber, primaryTarget.episodeNumber) {
                        when {
                            !title.isEpisodic -> ""
                            primaryTarget.seasonNumber != null && primaryTarget.episodeNumber != null ->
                                " T${primaryTarget.seasonNumber}:E%02d".format(primaryTarget.episodeNumber)
                            primaryTarget.episodeNumber != null ->
                                " Ep. %02d".format(primaryTarget.episodeNumber)
                            else -> ""
                        }
                    }
                    val isResumable = primaryTarget.lastPositionMs > 3_000L && primaryTarget.progressFraction < 0.96f
                    val playLabel = if (isResumable) "Continuar$epTag" else "Reproducir$epTag"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onPlayClick,
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("hero_play_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = visualConfig.onAccentColor,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = playLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .weight(0.85f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onInfoClick)
                                .testTag("hero_info_button"),
                            shape = RoundedCornerShape(14.dp),
                            color = visualConfig.subtleSurfaceFill,
                            border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = heroPrimaryInk,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Más info",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = heroPrimaryInk,
                                    maxLines = 1,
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
private fun NetflixCategoryRail(
    sectionTitle: String,
    items: List<CatalogTitle>,
    onViewAll: () -> Unit,
    onOpenTitleDetail: (CatalogTitle) -> Unit,
    onEditMetadata: (VideoItem) -> Unit,
) {
    val spacing = LocalLumaVisualConfig.current.cardDensity.gridSpacingDp.dp
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NetflixRowHeader(
            title = sectionTitle,
            badge = "${items.size}",
            onViewAll = onViewAll,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) {
            items(items, key = { "${sectionTitle}_${it.groupKey}" }) { title ->
                CatalogTitlePosterCard(
                    catalogTitle = title,
                    onClick = { onOpenTitleDetail(title) },
                    onEditMetadata = { onEditMetadata(title.primaryPlayableVideo) },
                    modifier = Modifier.width(144.dp),
                )
            }
        }
    }
}

@Composable
private fun NetflixRowHeader(
    title: String,
    badge: String? = null,
    onViewAll: (() -> Unit)? = null,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = visualConfig.inkPrimary,
            )
            if (badge != null) {
                Surface(
                    shape = CircleShape,
                    color = visualConfig.subtleSurfaceFill,
                    border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = visualConfig.inkSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (onViewAll != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onViewAll)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Ver todo",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = visualConfig.accentColor,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Ver todo en $title",
                    tint = visualConfig.accentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeEmptyLibraryCard(
    onAddFolder: () -> Unit,
    onPickVideos: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(24.dp),
        containerAlpha = 0.64f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(visualConfig.accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = visualConfig.accentColor,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = "Tu biblioteca está lista para brillar",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = visualConfig.inkPrimary,
            )
            Text(
                text = "Vincula una carpeta de películas, series o anime para agrupar capítulos, obtener pósteres HD y reproducir al instante.",
                style = MaterialTheme.typography.bodySmall,
                color = visualConfig.inkSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onAddFolder,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_add_folder_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = visualConfig.accentColor,
                        contentColor = visualConfig.onAccentColor,
                    ),
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_folder), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPickVideos,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_pick_video_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                ) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_pick_videos), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun HomeEmptySearchCard(
    query: String,
    onClearSearch: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerAlpha = 0.60f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = visualConfig.inkTertiary,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Sin resultados para \"$query\"",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = visualConfig.inkPrimary,
            )
            Text(
                text = "Prueba buscando por otro título, estudio o cambia el filtro de categoría.",
                style = MaterialTheme.typography.bodySmall,
                color = visualConfig.inkSecondary,
            )
            OutlinedButton(
                onClick = onClearSearch,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Limpiar búsqueda")
            }
        }
    }
}
