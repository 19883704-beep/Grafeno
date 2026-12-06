package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.RefreshRatePolicy
import com.example.core.sandbox.SandboxStatus
import com.example.core.util.FormatUtils
import com.example.ui.components.FloatingCircularBackButton
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions

internal val LocalInlineHeaderBackProgress = compositionLocalOf { 1f }

@Composable
fun SettingsWorkspace(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    bottomPadding: Dp,
    onAddFolder: () -> Unit,
    onPickVideos: () -> Unit,
) {
    if (state.settingsSubpage != SettingsSubpage.HUB) {
        BackHandler { viewModel.backFromSettingsSubpage() }
    }

    val visualConfig = LocalLumaVisualConfig.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scrollThresholdPx = with(LocalDensity.current) { 32.dp.roundToPx() }
    AnimatedContent(
        targetState = state.settingsSubpage,
        transitionSpec = { LumaTransitions.contentTransform(visualConfig) },
        label = "settings_subpage_nav",
    ) { subpage ->
        val listState = remember(subpage) { LazyListState() }
        val isScrolled by remember(listState, scrollThresholdPx) {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrollThresholdPx
            }
        }
        val inlineBackProgress by animateFloatAsState(
            targetValue = if (isScrolled && subpage != SettingsSubpage.HUB) 0f else 1f,
            animationSpec = LumaTransitions.floatSpec(visualConfig, baseMs = 200),
            label = "inline_back_morph",
        )

        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalInlineHeaderBackProgress provides inlineBackProgress) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = statusBarTop + 14.dp,
                        bottom = bottomPadding,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Column(
                            modifier = Modifier.widthIn(max = 640.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            when (subpage) {
                                SettingsSubpage.HUB -> SettingsHubHome(
                                    state = state,
                                    onNavigate = viewModel::openSettingsSubpage,
                                )

                                SettingsSubpage.APPEARANCE -> AppearanceSubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                )

                                SettingsSubpage.ENGINE_RESOURCES -> EngineResourcesSubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                )

                                SettingsSubpage.PLAYER_BEHAVIOR -> PlayerBehaviorSubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                )

                                SettingsSubpage.STORAGE_LIBRARY -> StorageLibrarySubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                    onAddFolder = onAddFolder,
                                    onPickVideos = onPickVideos,
                                )

                                SettingsSubpage.AI_METADATA -> SettingsMetadataSubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                )

                                SettingsSubpage.SYSTEM_DIAGNOSTICS -> SystemDiagnosticsSubpage(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = viewModel::backFromSettingsSubpage,
                                )
                            }
                        }
                    }
                }
            }

            if (subpage != SettingsSubpage.HUB) {
                FloatingCircularBackButton(
                    visible = isScrolled,
                    onClick = viewModel::backFromSettingsSubpage,
                    contentDescription = stringResource(R.string.cd_back),
                    testTag = "settings_floating_back_button",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 16.dp, top = statusBarTop + 14.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsHubHome(
    state: LibraryUiState,
    onNavigate: (SettingsSubpage) -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val effective = state.resolvedSettings.effective
    val activeRulesCount = state.resolvedSettings.activeRuleSummaries.size

    // Telemetry summary pills reflecting effective policy state
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingsSummaryPill(
            label = "Biblioteca",
            value = "${state.catalogTitles.size} títulos",
            accent = accent,
            modifier = Modifier.weight(1f),
        )
        SettingsSummaryPill(
            label = "Caché",
            value = FormatUtils.formatFileSize(state.thumbnailCacheBytes),
            accent = accent,
            modifier = Modifier.weight(1f),
        )
        SettingsSummaryPill(
            label = "Pantalla",
            value = when (effective.refreshRatePolicy) {
                RefreshRatePolicy.MAX_120HZ -> "120 Hz"
                RefreshRatePolicy.BATTERY_60HZ -> "60 Hz"
                RefreshRatePolicy.SYSTEM_AUTO -> "Auto"
            },
            accent = accent,
            modifier = Modifier.weight(1f),
        )
    }

    if (activeRulesCount > 0) {
        RuleNoticeBanner(
            text = "$activeRulesCount regla(s) de coherencia o ahorro activas automáticamente",
            isLockNotice = false,
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { onNavigate(SettingsSubpage.SYSTEM_DIAGNOSTICS) }
                .testTag("settings_hub_rules_banner"),
        )
    }

    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerAlpha = 0.58f,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HubCategoryRow(
                icon = Icons.Rounded.Palette,
                iconTint = accent,
                title = "Apariencia y núcleo visual",
                subtitle = "${effective.backdropMode.label} • ${effective.transitionStyle.label} • ${effective.fontPreset.label}",
                testTag = "settings_cat_appearance",
                onClick = { onNavigate(SettingsSubpage.APPEARANCE) },
            )
            HubDivider()
            HubCategoryRow(
                icon = Icons.Rounded.Memory,
                iconTint = visualConfig.amberAccent,
                title = "Motor de video y recursos",
                subtitle = "${effective.resourcePowerMode.label} • ${effective.decoderPreference.label}",
                testTag = "settings_cat_engine",
                onClick = { onNavigate(SettingsSubpage.ENGINE_RESOURCES) },
            )
            HubDivider()
            HubCategoryRow(
                icon = Icons.Rounded.PlayCircleOutline,
                iconTint = accent,
                title = "Reproductor y gestos",
                subtitle = "Salto ${effective.seekStepSeconds}s • ${effective.defaultAspectMode.label} • ${effective.orientationMode.label}",
                testTag = "settings_cat_player",
                onClick = { onNavigate(SettingsSubpage.PLAYER_BEHAVIOR) },
            )
            HubDivider()
            HubCategoryRow(
                icon = Icons.Rounded.FolderOpen,
                iconTint = visualConfig.emeraldAccent,
                title = "Biblioteca y carpetas",
                subtitle = "${state.linkedFolders.size} carpetas • Orden ${effective.defaultCatalogSort.label}",
                testTag = "settings_cat_storage",
                onClick = { onNavigate(SettingsSubpage.STORAGE_LIBRARY) },
            )
            HubDivider()
            val keyStatus = if (effective.geminiApiKey.isNotBlank()) "Gemini activo" else "Solo catálogos gratis"
            HubCategoryRow(
                icon = Icons.Rounded.AutoAwesome,
                iconTint = visualConfig.amberAccent,
                title = "Motor IA y Metadatos",
                subtitle = "$keyStatus • ${effective.aiMetadataMode.label}",
                testTag = "settings_cat_ai_metadata",
                onClick = { onNavigate(SettingsSubpage.AI_METADATA) },
            )
            HubDivider()
            val allHealthy = state.sandboxDiagnostics.values.all { it.status == SandboxStatus.HEALTHY }
            HubCategoryRow(
                icon = Icons.Rounded.Shield,
                iconTint = if (allHealthy) visualConfig.emeraldAccent else visualConfig.coralAccent,
                title = "Sistema y diagnóstico",
                subtitle = if (allHealthy) {
                    if (activeRulesCount > 0) "Módulos OK • $activeRulesCount regla(s) activas" else "Todos los módulos operativos"
                } else {
                    "Atención requerida en un módulo"
                },
                testTag = "settings_cat_system",
                onClick = { onNavigate(SettingsSubpage.SYSTEM_DIAGNOSTICS) },
            )
        }
    }
}

@Composable
internal fun SubpageHeader(
    title: String,
    onBack: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val inlineProgress = LocalInlineHeaderBackProgress.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            enabled = inlineProgress > 0.25f,
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .graphicsLayer {
                    alpha = inlineProgress.coerceIn(0f, 1f)
                    val s = 0.72f + 0.28f * inlineProgress
                    scaleX = s
                    scaleY = s
                }
                .testTag("settings_subpage_back"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = visualConfig.inkPrimary,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = visualConfig.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsSummaryPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        containerAlpha = 0.56f,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = visualConfig.inkTertiary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun HubCategoryRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(21.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = visualConfig.inkPrimary)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = visualConfig.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = visualConfig.inkTertiary,
        )
    }
}

@Composable
private fun HubDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
        color = LocalLumaVisualConfig.current.subtleBorderColor,
    )
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    FrostedGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerAlpha = 0.58f,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = visualConfig.inkPrimary,
            )
            content()
        }
    }
}

@Composable
internal fun RuleNoticeBanner(
    text: String,
    isLockNotice: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val tint = if (isLockNotice) visualConfig.amberAccent else visualConfig.accentColor
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (isLockNotice) Icons.Rounded.Lock else Icons.Rounded.Info,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = visualConfig.inkPrimary,
        )
    }
}

@Composable
internal fun <T> SegmentedOptionRow(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
    ruleReason: String? = null,
    tagPrefix: String? = null,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.48f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEachIndexed { idx, option ->
                val isSelected = option == selected
                val optionTag = tagPrefix?.let { "${it}_$idx" }
                Surface(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled) { onSelect(option) }
                        .then(if (optionTag != null) Modifier.testTag(optionTag) else Modifier),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accent else visualConfig.subtleSurfaceFill,
                    border = if (isSelected) null else BorderStroke(1.dp, visualConfig.subtleBorderColor),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = labelOf(option),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) visualConfig.onAccentColor else visualConfig.inkPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (!ruleReason.isNullOrBlank()) {
            RuleNoticeBanner(text = ruleReason, isLockNotice = !enabled)
        }
    }
}

@Composable
internal fun SelectableOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 52.dp)
            .alpha(if (enabled) 1f else 0.48f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.13f) else visualConfig.subtleSurfaceFill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = if (selected) accent else visualConfig.inkPrimary,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                )
            }
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun SettingSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true,
    ruleReason: String? = null,
    testTag: String? = null,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = visualConfig.inkSecondary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            enabled = enabled,
            valueRange = range,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = visualConfig.trackSubtle,
            ),
        )
        if (!ruleReason.isNullOrBlank()) {
            RuleNoticeBanner(text = ruleReason, isLockNotice = !enabled)
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    ruleReason: String? = null,
    testTag: String? = null,
) {
    val visualConfig = LocalLumaVisualConfig.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 52.dp)
                .alpha(if (enabled) 1f else 0.48f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(vertical = 4.dp)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = visualConfig.inkPrimary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = visualConfig.inkSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = visualConfig.onAccentColor,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = visualConfig.inkSecondary,
                    uncheckedTrackColor = visualConfig.trackSubtle,
                    uncheckedBorderColor = visualConfig.subtleBorderColor,
                ),
            )
        }
        if (!ruleReason.isNullOrBlank()) {
            RuleNoticeBanner(text = ruleReason, isLockNotice = !enabled)
        }
    }
}
