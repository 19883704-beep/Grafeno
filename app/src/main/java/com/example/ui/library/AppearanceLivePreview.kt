package com.example.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.AppBackdropMode
import com.example.core.model.BottomBarStyle
import com.example.core.model.CardDensityMode
import com.example.core.model.CatalogTitle
import com.example.core.model.HeroBannerStyle
import com.example.core.model.MotionProfile
import com.example.core.model.ResolvedPlayerSettings
import com.example.ui.components.DynamicAmbientBackdrop
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.DynamicColorEngine
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.PearlSurface

@Immutable
private data class CanvasSceneSample(
    val title: String,
    val badge: String,
    val progress: Float,
    val seedArgb: Long,
)

/**
 * Compact architectural design canvas for testing all Appearance settings in real time:
 * renders backdrop/halo, glass opacity & specular highlights, hero layout, column grid,
 * corner curvature, typography scale, bottom bar geometry, and transition motion.
 */
@Composable
fun AppearanceLivePreview(
    catalogTitles: List<CatalogTitle>,
    resolvedSettings: ResolvedPlayerSettings,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val effective = resolvedSettings.effective

    var sceneIndex by remember { mutableIntStateOf(0) }
    val scenes = remember(catalogTitles) { buildCanvasScenes(catalogTitles) }
    val safeIndex = sceneIndex % scenes.size
    val activeScene = scenes[safeIndex]

    val canvasGlowAccent by animateColorAsState(
        targetValue = if (visualConfig.backdropMode == AppBackdropMode.DYNAMIC_OBSIDIAN) {
            DynamicColorEngine.normalizeDynamicAccent(
                seed = Color(activeScene.seedArgb),
                isLight = false,
            )
        } else {
            accent
        },
        animationSpec = LumaTransitions.colorSpec(visualConfig, baseMs = 280),
        label = "canvas_preview_glow",
    )

    val outerShape = RoundedCornerShape(visualConfig.posterCornerRadiusDp.dp.coerceIn(14.dp, 26.dp))

    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("appearance_live_preview_card"),
        shape = outerShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CanvasPreviewHeader(
                accent = accent,
                fontLabel = effective.fontPreset.label,
                onCycleScene = { sceneIndex = (sceneIndex + 1) % scenes.size },
            )

            // Real-time visual layout canvas
            val canvasShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(226.dp)
                    .clip(canvasShape)
                    .border(
                        width = 1.dp,
                        color = if (visualConfig.isLight) {
                            Color.White.copy(alpha = 0.88f)
                        } else {
                            visualConfig.subtleBorderColor
                        },
                        shape = canvasShape,
                    )
                    .testTag("appearance_preview_canvas"),
            ) {
                DynamicAmbientBackdrop(
                    accentColor = canvasGlowAccent,
                    blurIntensity = visualConfig.glassBlurIntensity,
                    modifier = Modifier.fillMaxSize(),
                )

                // Precision subtle grid dots on canvas for high-end tactile visual reference
                val dotColor = if (visualConfig.isLight) {
                    Color(0x140F172A)
                } else {
                    Color(0x10FFFFFF)
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 18.dp.toPx()
                    var y = step
                    while (y < size.height) {
                        var x = step
                        while (x < size.width) {
                            drawCircle(
                                color = dotColor,
                                radius = 1.dp.toPx(),
                                center = Offset(x, y),
                            )
                            x += step
                        }
                        y += step
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = { LumaTransitions.contentTransform(visualConfig) },
                        label = "canvas_scene_transition",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { idx ->
                        val scene = scenes[idx % scenes.size]
                        CanvasWireframeBody(
                            scene = scene,
                            allScenes = scenes,
                            columns = effective.gridColumnOverride.takeIf { it in 2..4 } ?: 3,
                            heroStyle = visualConfig.heroBannerStyle,
                            density = visualConfig.cardDensity,
                        )
                    }

                    CanvasBottomBarSilhouette(
                        bottomBarStyle = visualConfig.bottomBarStyle,
                        accent = accent,
                    )
                }
            }

            CanvasFooterTelemetry(
                sceneIndex = safeIndex,
                sceneCount = scenes.size,
                resolvedSettings = resolvedSettings,
                accent = accent,
            )
        }
    }
}

@Composable
private fun CanvasPreviewHeader(
    accent: Color,
    fontLabel: String,
    onCycleScene: () -> Unit,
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
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.24f),
                                visualConfig.secondaryAccentColor.copy(alpha = 0.24f),
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Column {
                Text(
                    text = "Vista previa en vivo",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = visualConfig.inkPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "${visualConfig.backdropMode.label} • $fontLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = visualConfig.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onCycleScene)
                .testTag("appearance_preview_cycle_button"),
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
        ) {
            Text(
                text = "Probar transición",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun CanvasWireframeBody(
    scene: CanvasSceneSample,
    allScenes: List<CanvasSceneSample>,
    columns: Int,
    heroStyle: HeroBannerStyle,
    density: CardDensityMode,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor
    val secondary = visualConfig.secondaryAccentColor
    val gap: Dp = when (density) {
        CardDensityMode.COMPACT -> 5.dp
        CardDensityMode.BALANCED -> 7.dp
        CardDensityMode.COMFORT -> 10.dp
    }
    val cardCorner = (visualConfig.posterCornerRadiusDp * 0.55f).dp.coerceIn(5.dp, 16.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        // Abstract Top Filter + Search Capsule
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FrostedGlassSurface(
                shape = CircleShape,
                containerAlpha = 0.72f,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(visualConfig.inkTertiary.copy(alpha = 0.32f)),
                    )
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(visualConfig.inkTertiary.copy(alpha = 0.32f)),
                    )
                }
            }
            FrostedGlassSurface(
                shape = CircleShape,
                containerAlpha = 0.72f,
            ) {
                Box(
                    modifier = Modifier.padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = visualConfig.inkSecondary,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }

        // Hero Banner Block reacting to HeroBannerStyle (IMMERSIVE / COMPACT / HIDDEN)
        AnimatedVisibility(
            visible = heroStyle != HeroBannerStyle.HIDDEN,
            enter = fadeIn(LumaTransitions.floatSpec(visualConfig, 180)) + expandVertically(),
            exit = fadeOut(LumaTransitions.floatSpec(visualConfig, 160)) + shrinkVertically(),
        ) {
            val heroHeight by animateDpAsState(
                targetValue = if (heroStyle == HeroBannerStyle.IMMERSIVE) 62.dp else 38.dp,
                animationSpec = LumaTransitions.dpSpec(visualConfig, baseMs = 200),
                label = "canvas_hero_height",
            )
            FrostedGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight),
                shape = RoundedCornerShape(cardCorner),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    accent.copy(alpha = if (visualConfig.isLight) 0.14f else 0.22f),
                                    secondary.copy(alpha = if (visualConfig.isLight) 0.08f else 0.14f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (visualConfig.showPosterBadges && heroStyle == HeroBannerStyle.IMMERSIVE) {
                                Text(
                                    text = scene.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = scene.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = visualConfig.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = visualConfig.onAccentColor,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }

        // Poster Card Blocks reflecting columns, density, radius, specular edge, badges & progress
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            repeat(columns) { idx ->
                val blockScene = allScenes[(allScenes.indexOf(scene) + idx) % allScenes.size]
                val blockAccent = if (idx == 0) accent else if (idx == 1) secondary else visualConfig.posterAccentColor
                FrostedGlassSurface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(cardCorner),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        blockAccent.copy(alpha = if (visualConfig.isLight) 0.14f else 0.24f),
                                        Color.Transparent,
                                    ),
                                ),
                            )
                            .padding(5.dp),
                    ) {
                        if (visualConfig.showPosterBadges) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (visualConfig.isLight) {
                                            accent.copy(alpha = 0.16f)
                                        } else {
                                            Color.Black.copy(alpha = 0.45f)
                                        },
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = blockScene.badge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp, fontWeight = FontWeight.Bold),
                                    color = if (visualConfig.isLight) accent else Color.White,
                                )
                            }
                        }

                        // Abstract title bars inside card
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(visualConfig.inkPrimary.copy(alpha = 0.45f)),
                            )
                            if (visualConfig.showPosterProgressBars) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(visualConfig.trackSubtle),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(blockScene.progress)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(blockAccent),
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
private fun CanvasBottomBarSilhouette(
    bottomBarStyle: BottomBarStyle,
    accent: Color,
) {
    val visualConfig = LocalLumaVisualConfig.current
    AnimatedContent(
        targetState = bottomBarStyle,
        transitionSpec = { LumaTransitions.contentTransform(visualConfig) },
        label = "canvas_bottom_bar_style",
    ) { style ->
        if (style == BottomBarStyle.DOCKED_BAR) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = if (visualConfig.isLight) PearlSurface.copy(alpha = 0.92f) else Color(0xE60B111E),
                border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { idx ->
                        Box(
                            modifier = Modifier
                                .width(if (idx == 0) 20.dp else 10.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == 0) accent else visualConfig.inkTertiary.copy(alpha = 0.40f),
                                ),
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                FrostedGlassSurface(
                    modifier = Modifier.fillMaxWidth(0.58f),
                    shape = CircleShape,
                    containerAlpha = if (visualConfig.isLight) 0.90f else 0.78f,
                    tintColor = if (visualConfig.isLight) PearlSurface else visualConfig.glassSurfaceTint,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(4) { idx ->
                            Box(
                                modifier = Modifier
                                    .width(if (idx == 0) 18.dp else 8.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == 0) accent else visualConfig.inkTertiary.copy(alpha = 0.36f),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CanvasFooterTelemetry(
    sceneIndex: Int,
    sceneCount: Int,
    resolvedSettings: ResolvedPlayerSettings,
    accent: Color,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val effective = resolvedSettings.effective
    val colsLabel = if (effective.gridColumnOverride in 2..4) {
        "${effective.gridColumnOverride} col"
    } else {
        "Auto"
    }
    val motionLabel = if (effective.motionProfile == MotionProfile.INSTANT) {
        "Sin anim."
    } else {
        effective.transitionStyle.label
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${(effective.glassCardOpacity * 100).toInt()}% • ${effective.posterCornerRadiusDp}dp • $colsLabel • $motionLabel",
            style = MaterialTheme.typography.labelSmall,
            color = visualConfig.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(sceneCount) { idx ->
                val active = idx == sceneIndex
                Box(
                    modifier = Modifier
                        .width(if (active) 16.dp else 6.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (active) accent else visualConfig.inkTertiary.copy(alpha = 0.35f)),
                )
            }
        }
    }
}

private fun buildCanvasScenes(catalogTitles: List<CatalogTitle>): List<CanvasSceneSample> {
    val fromLibrary = catalogTitles.take(3).map { title ->
        CanvasSceneSample(
            title = title.displayTitle,
            badge = title.primaryPlayableVideo.resolutionLabel,
            progress = title.overallProgress.coerceIn(0.22f, 0.90f),
            seedArgb = title.accentColorArgb,
        )
    }
    if (fromLibrary.size >= 3) return fromLibrary
    val defaults = listOf(
        CanvasSceneSample("Horizonte Nocturno", "4K", 0.68f, 0xFF38BDF8L),
        CanvasSceneSample("Nebula Zero", "HDR", 0.44f, 0xFFFB7185L),
        CanvasSceneSample("Ecos de Kioto", "1080p", 0.82f, 0xFFA855F7L),
    )
    return (fromLibrary + defaults).take(3)
}
