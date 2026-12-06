package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.model.AppBackdropMode
import com.example.ui.theme.AbyssalObsidian
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import com.example.ui.theme.PearlCanvas
import com.example.ui.theme.PearlSurface
import com.example.ui.theme.PureBlackAmoled

/**
 * Dynamic ambient background layer that reacts to the active backdrop mode,
 * effective blur intensity, ambient glow multiplier, and global accent color.
 */
@Composable
fun DynamicAmbientBackdrop(
    accentColor: Color,
    blurIntensity: Float,
    modifier: Modifier = Modifier,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val baseBg by animateColorAsState(
        targetValue = visualConfig.canvasColor,
        animationSpec = LumaTransitions.colorSpec(visualConfig, baseMs = 340),
        label = "ambient_canvas_bg",
    )

    val effectiveGlow = visualConfig.ambientGlowIntensity.coerceIn(0f, 1.4f)
    if (visualConfig.backdropMode == AppBackdropMode.AMOLED_PURE || effectiveGlow <= 0.01f) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(baseBg),
        )
        return
    }

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = LumaTransitions.colorSpec(visualConfig, baseMs = 340),
        label = "ambient_accent",
    )
    val animatedSecondaryGlow by animateColorAsState(
        targetValue = visualConfig.secondaryAccentColor,
        animationSpec = LumaTransitions.colorSpec(visualConfig, baseMs = 340),
        label = "ambient_secondary_glow",
    )

    val effectiveBlur = minOf(blurIntensity, visualConfig.glassBlurIntensity).coerceIn(0.3f, 1.4f)
    val blurRadiusPx = 90f * effectiveBlur
    val isObsidianDynamic = visualConfig.backdropMode == AppBackdropMode.DYNAMIC_OBSIDIAN
    val primaryGlowAlpha = ((when {
        visualConfig.isLight -> 0.22f
        isObsidianDynamic -> 0.44f
        else -> 0.34f
    }) * effectiveGlow).coerceIn(0f, 0.74f)
    val secondaryGlowAlpha = ((if (visualConfig.isLight) 0.14f else 0.18f) * effectiveGlow).coerceIn(0f, 0.48f)
    val companionGlowAlpha = ((if (visualConfig.isLight) 0.11f else 0.14f) * effectiveGlow).coerceIn(0f, 0.36f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        renderEffect = RenderEffect
                            .createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
                            .asComposeRenderEffect()
                    }
                }
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                animatedAccent.copy(alpha = primaryGlowAlpha),
                                visualConfig.accentColor.copy(alpha = secondaryGlowAlpha),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.24f, size.height * 0.14f),
                            radius = size.maxDimension * 0.72f,
                        ),
                        radius = size.maxDimension * 0.72f,
                        center = Offset(size.width * 0.24f, size.height * 0.14f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                animatedSecondaryGlow.copy(alpha = companionGlowAlpha),
                                animatedAccent.copy(alpha = secondaryGlowAlpha * 0.85f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.84f, size.height * 0.76f),
                            radius = size.maxDimension * 0.65f,
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.84f, size.height * 0.76f),
                    )
                },
        )
    }
}

/**
 * High-craft translucent frosted glass surface honoring live user opacity,
 * border brightness, specular highlight toggle, AMOLED contrast, Dynamic Obsidian tinting, and light porcelain surfaces.
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerAlpha: Float = 0.62f,
    tintColor: Color? = null,
    borderThickness: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current
    val isLight = visualConfig.isLight

    val effectiveTint = tintColor ?: visualConfig.glassSurfaceTint

    val effectiveAlpha = if (isLight) {
        val t = ((visualConfig.glassCardOpacity - 0.25f) / 0.65f).coerceIn(0f, 1f)
        (0.46f + t * 0.48f).coerceIn(0.44f, 0.96f)
    } else {
        (containerAlpha * (visualConfig.glassCardOpacity / 0.60f)).coerceIn(0.18f, 0.96f)
    }

    val borderAlpha = visualConfig.glassBorderOpacity.coerceIn(0f, 0.45f)
    val borderBrush = if (isLight) {
        val whiteRimAlpha = (borderAlpha * 2.10f).coerceIn(0f, 0.92f)
        val coolIceRimAlpha = (borderAlpha * 0.78f).coerceIn(0f, 0.34f)
        val accentRimAlpha = (borderAlpha * 1.05f).coerceIn(0f, 0.46f)
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = whiteRimAlpha),
                Color(0xFFCBD5E1).copy(alpha = coolIceRimAlpha),
                visualConfig.accentColor.copy(alpha = accentRimAlpha),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = borderAlpha),
                Color.White.copy(alpha = borderAlpha * 0.35f),
                visualConfig.accentColor.copy(alpha = borderAlpha * 0.55f),
            ),
        )
    }

    val surfaceModifier = if (visualConfig.showGlassSpecularHighlight) {
        Modifier.background(
            brush = if (isLight) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.62f),
                        Color.Transparent,
                    ),
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.12f),
                    ),
                )
            },
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = effectiveTint.copy(alpha = effectiveAlpha),
        border = if (borderAlpha > 0.01f) BorderStroke(borderThickness, borderBrush) else null,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = surfaceModifier,
            content = content,
        )
    }
}

/**
 * Scroll-reactive circular floating back button anchored top-left.
 * Smoothly morphs in when scrolling down and returns into its header origin when scrolled back to top,
 * honoring active backdrop mode, frosted opacity/specular tokens, dual accent tint, and LumaTransitions.
 */
@Composable
fun FloatingCircularBackButton(
    visible: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String = "floating_back_button",
) {
    val visualConfig = LocalLumaVisualConfig.current
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = LumaTransitions.floatSpec(
            config = visualConfig,
            baseMs = 240,
            dampingRatio = 0.78f,
            stiffness = 460f,
        ),
        label = "floating_back_morph",
    )

    if (progress <= 0.01f && !visible) return

    val travelPx = with(density) { 10.dp.toPx() }
    val scale = 0.70f + (0.30f * progress)
    val baseAlpha = when {
        visualConfig.isLight -> maxOf(0.88f, visualConfig.glassCardOpacity)
        visualConfig.backdropMode == AppBackdropMode.AMOLED_PURE -> 0.90f
        else -> maxOf(0.76f, visualConfig.glassCardOpacity)
    }

    FrostedGlassSurface(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                alpha = progress.coerceIn(0f, 1f)
                scaleX = scale
                scaleY = scale
                translationY = (1f - progress) * -travelPx
            },
        shape = CircleShape,
        containerAlpha = baseAlpha,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(enabled = visible, onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = contentDescription,
                tint = visualConfig.inkPrimary,
            )
        }
    }
}
