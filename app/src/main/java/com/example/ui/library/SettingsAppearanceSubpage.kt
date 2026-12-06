package com.example.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.AppBackdropMode
import com.example.core.model.AppFontPreset
import com.example.core.model.BottomBarStyle
import com.example.core.model.CardDensityMode
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.HeroBannerStyle
import com.example.core.model.MotionProfile
import com.example.core.model.SettingRuleKey
import com.example.core.model.TransitionStyle
import com.example.core.model.VisualThemePreset
import com.example.ui.theme.DynamicColorEngine
import com.example.ui.theme.LocalLumaVisualConfig
import java.util.Locale

@Composable
internal fun AppearanceSubpage(
    state: LibraryUiState,
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
) {
    val resolved = state.resolvedSettings
    val raw = resolved.raw
    val effective = resolved.effective
    val visualConfig = LocalLumaVisualConfig.current
    val accent = visualConfig.accentColor

    SubpageHeader(title = "Apariencia y núcleo visual", onBack = onBack)

    AppearanceLivePreview(
        catalogTitles = state.catalogTitles,
        resolvedSettings = resolved,
    )

    SettingsSectionCard(title = "Estilos visuales rápidos") {
        Text(
            text = "Aplica una identidad completa de cristal, transiciones, curvatura y tipografía sin cambiar tu tema claro/oscuro ni acento.",
            style = MaterialTheme.typography.bodySmall,
            color = visualConfig.inkSecondary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VisualThemePreset.entries.forEach { preset ->
                val isSelected = raw.activeVisualPreset == preset
                val isCustomized = isSelected && (
                    kotlin.math.abs(raw.glassCardOpacity - preset.cardOpacity) > 0.02f ||
                        kotlin.math.abs(raw.glassBlurIntensity - preset.blurIntensity) > 0.04f ||
                        kotlin.math.abs(raw.glassBorderOpacity - preset.borderOpacity) > 0.02f ||
                        raw.showGlassSpecularHighlight != preset.specularHighlight ||
                        kotlin.math.abs(raw.ambientGlowIntensity - preset.ambientGlow) > 0.04f ||
                        raw.transitionStyle != preset.transitionStyle ||
                        raw.animationCurve != preset.animationCurve ||
                        raw.fontPreset != preset.fontPreset ||
                        raw.posterCornerRadiusDp != preset.posterCornerRadiusDp ||
                        raw.cardDensity != preset.cardDensity ||
                        raw.heroBannerStyle != preset.heroBannerStyle ||
                        raw.bottomBarStyle != preset.bottomBarStyle
                    )
                Surface(
                    modifier = Modifier
                        .sizeIn(minWidth = 164.dp, minHeight = 76.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { viewModel.applyVisualThemePreset(preset) }
                        .testTag("preset_${preset.name.lowercase()}"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) accent.copy(alpha = 0.16f) else visualConfig.subtleSurfaceFill,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) accent else visualConfig.subtleBorderColor,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape((preset.posterCornerRadiusDp / 5).coerceIn(2, 5).dp))
                                    .background(
                                        if (isSelected) accent else visualConfig.inkTertiary.copy(alpha = 0.45f),
                                    ),
                            )
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSelected) accent else visualConfig.inkPrimary,
                                maxLines = 1,
                            )
                            if (isCustomized) {
                                Text(
                                    text = "• ajustado",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.copy(alpha = 0.85f),
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = visualConfig.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${preset.posterCornerRadiusDp}dp • ${preset.fontPreset.label} • ${preset.transitionStyle.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = visualConfig.inkTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    SettingsSectionCard(title = "Fondo y color de acento") {
        Text("Tema de pantalla", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = AppBackdropMode.entries,
            selected = raw.backdropMode,
            labelOf = { it.label },
            onSelect = viewModel::updateBackdropMode,
            tagPrefix = "backdrop_mode",
        )
        val backdropExplanation = when (raw.backdropMode) {
            AppBackdropMode.DYNAMIC_OBSIDIAN -> "Lienzo obsidiana OLED tintado suavemente según tu título activo o reciente."
            AppBackdropMode.AMOLED_PURE -> "Negro puro #000000 sin halo GPU para máximo ahorro energético OLED."
            AppBackdropMode.DEEP_SLATE -> "Pizarra nocturna fría de brillo constante e iluminación dual equilibrada."
            AppBackdropMode.PEARL_LIGHT -> "Porcelana luminosa con bordes claros de alta definición."
        }
        RuleNoticeBanner(text = backdropExplanation, isLockNotice = false)

        Text("Color de acento global", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlobalAccentPreset.entries.forEach { preset ->
                val dualPair = DynamicColorEngine.resolveDualAccentPair(
                    preset = preset,
                    dynamicPosterAccent = visualConfig.dynamicSeedColor,
                    isLight = visualConfig.isLight,
                )
                val isSelected = raw.accentPreset == preset
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .sizeIn(minWidth = 64.dp, minHeight = 62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) dualPair.primary.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .clickable { viewModel.updateAccentPreset(preset) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("accent_${preset.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (preset == GlobalAccentPreset.DYNAMIC_POSTER) {
                                    Brush.sweepGradient(
                                        listOf(
                                            dualPair.primary,
                                            dualPair.secondaryGlow,
                                            visualConfig.amberAccent,
                                            dualPair.primary,
                                        ),
                                    )
                                } else {
                                    Brush.linearGradient(
                                        listOf(dualPair.primary, dualPair.secondaryGlow),
                                    )
                                },
                            )
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) visualConfig.inkPrimary else visualConfig.subtleBorderColor,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = dualPair.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (isSelected) visualConfig.inkPrimary else visualConfig.inkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        // Personality & Dual Palette Preview Chip for Active Accent
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = accent.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(accent, visualConfig.secondaryAccentColor)),
                        ),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${raw.accentPreset.label} • Paleta dual armónica",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = visualConfig.inkPrimary,
                    )
                    Text(
                        text = raw.accentPreset.moodSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = visualConfig.inkSecondary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = visualConfig.secondaryAccentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }

    SettingsSectionCard(title = "Material de cristal y halo ambiental") {
        SettingSliderRow(
            label = "Opacidad de tarjetas",
            valueText = "${(effective.glassCardOpacity * 100).toInt()}%",
            value = raw.glassCardOpacity,
            range = 0.25f..0.90f,
            accent = accent,
            onValueChange = viewModel::updateGlassCardOpacity,
            testTag = "slider_glass_opacity",
        )
        SettingSliderRow(
            label = "Intensidad de desenfoque",
            valueText = "${(effective.glassBlurIntensity * 100).toInt()}%",
            value = raw.glassBlurIntensity,
            range = 0.3f..1.4f,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.GLASS_BLUR),
            ruleReason = resolved.reason(SettingRuleKey.GLASS_BLUR),
            onValueChange = viewModel::updateGlassBlurIntensity,
            testTag = "slider_glass_blur",
        )
        SettingSliderRow(
            label = "Brillo de bordes",
            valueText = "${(effective.glassBorderOpacity * 100).toInt()}%",
            value = raw.glassBorderOpacity,
            range = 0f..0.45f,
            accent = accent,
            onValueChange = viewModel::updateGlassBorderOpacity,
            testTag = "slider_glass_border",
        )
        SettingSliderRow(
            label = "Resplandor ambiental (Halo)",
            valueText = "${(effective.ambientGlowIntensity * 100).toInt()}%",
            value = raw.ambientGlowIntensity,
            range = 0.15f..1.4f,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.AMBIENT_GLOW),
            ruleReason = resolved.reason(SettingRuleKey.AMBIENT_GLOW),
            onValueChange = viewModel::updateAmbientGlowIntensity,
            testTag = "slider_ambient_glow",
        )
        SettingSwitchRow(
            title = "Reflejo especular en cristales",
            subtitle = "Añade un brillo superior diagonal al borde de tarjetas y pósters",
            checked = effective.showGlassSpecularHighlight,
            accent = accent,
            onCheckedChange = viewModel::updateShowGlassSpecularHighlight,
            testTag = "switch_specular_highlight",
        )
    }

    SettingsSectionCard(title = "Tipografía") {
        SegmentedOptionRow(
            options = AppFontPreset.entries,
            selected = raw.fontPreset,
            labelOf = { it.label },
            onSelect = viewModel::updateFontPreset,
            tagPrefix = "font_preset",
        )
        SettingSliderRow(
            label = "Escala global de texto",
            valueText = "${(effective.uiTextScale * 100).toInt()}%",
            value = raw.uiTextScale,
            range = 0.85f..1.20f,
            accent = accent,
            onValueChange = viewModel::updateUiTextScale,
            testTag = "slider_ui_text_scale",
        )
    }

    SettingsSectionCard(title = "Animaciones y transiciones") {
        Text("Cadencia del motor", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = MotionProfile.entries,
            selected = raw.motionProfile,
            labelOf = { it.label },
            onSelect = viewModel::updateMotionProfile,
            tagPrefix = "motion_profile",
        )

        val transitionsEnabled = resolved.isEnabled(SettingRuleKey.TRANSITION_STYLE)
        Text("Estilo de transiciones", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        TransitionStyle.entries.forEach { style ->
            SelectableOptionTile(
                title = style.label,
                subtitle = style.subtitle,
                selected = effective.transitionStyle == style,
                accent = accent,
                enabled = transitionsEnabled,
                onClick = { viewModel.updateTransitionStyle(style) },
                testTag = "transition_style_${style.name.lowercase()}",
            )
        }
        resolved.reason(SettingRuleKey.TRANSITION_STYLE)?.let { reason ->
            RuleNoticeBanner(text = reason, isLockNotice = !transitionsEnabled)
        }

        Text("Curva de movimiento", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = AnimationCurvePreset.entries,
            selected = raw.animationCurve,
            labelOf = { it.label },
            onSelect = viewModel::updateAnimationCurve,
            enabled = resolved.isEnabled(SettingRuleKey.ANIMATION_CURVE),
            ruleReason = resolved.reason(SettingRuleKey.ANIMATION_CURVE),
            tagPrefix = "animation_curve",
        )

        SettingSliderRow(
            label = "Velocidad de animaciones",
            valueText = if (effective.motionProfile == MotionProfile.INSTANT) {
                "0.0x"
            } else {
                String.format(Locale.US, "%.2gx", effective.animationSpeedScale)
            },
            value = raw.animationSpeedScale,
            range = 0.5f..1.6f,
            accent = accent,
            enabled = resolved.isEnabled(SettingRuleKey.ANIMATION_SPEED),
            ruleReason = resolved.reason(SettingRuleKey.ANIMATION_SPEED),
            onValueChange = viewModel::updateAnimationSpeedScale,
            testTag = "slider_animation_speed",
        )
    }

    SettingsSectionCard(title = "Interfaz, barra inferior y pósters") {
        Text("Portada destacada en Inicio", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = HeroBannerStyle.entries,
            selected = raw.heroBannerStyle,
            labelOf = { it.label },
            onSelect = viewModel::updateHeroBannerStyle,
            tagPrefix = "hero_style",
        )

        Text("Estilo de barra de navegación", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = BottomBarStyle.entries,
            selected = raw.bottomBarStyle,
            labelOf = { it.label },
            onSelect = viewModel::updateBottomBarStyle,
            tagPrefix = "bottom_bar_style",
        )

        Text("Densidad de tarjetas", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = CardDensityMode.entries,
            selected = raw.cardDensity,
            labelOf = { it.label },
            onSelect = viewModel::updateCardDensity,
            tagPrefix = "card_density",
        )

        Text("Columnas en rejilla", style = MaterialTheme.typography.bodySmall, color = visualConfig.inkSecondary)
        SegmentedOptionRow(
            options = listOf(0, 2, 3, 4),
            selected = raw.gridColumnOverride,
            labelOf = { if (it == 0) "Automático" else "$it col" },
            onSelect = viewModel::updateGridColumnOverride,
            tagPrefix = "grid_cols",
        )

        SettingSliderRow(
            label = "Curvatura de esquinas",
            valueText = "${effective.posterCornerRadiusDp} dp",
            value = raw.posterCornerRadiusDp.toFloat(),
            range = 8f..28f,
            accent = accent,
            onValueChange = { viewModel.updatePosterCornerRadiusDp(it.toInt()) },
            testTag = "slider_poster_radius",
        )

        SettingSwitchRow(
            title = "Barra de progreso en pósters",
            subtitle = "Muestra avance de reproducción debajo de cada tarjeta",
            checked = effective.showPosterProgressBars,
            accent = accent,
            onCheckedChange = viewModel::updateShowPosterProgressBars,
            testTag = "switch_poster_progress",
        )

        SettingSwitchRow(
            title = "Insignias de calidad y progreso",
            subtitle = "Muestra etiquetas como 4K, 1080p o episodio en las portadas",
            checked = effective.showPosterBadges,
            accent = accent,
            onCheckedChange = viewModel::updateShowPosterBadges,
            testTag = "switch_poster_badges",
        )
    }

    OutlinedButton(
        onClick = viewModel::resetAppearanceToDefaults,
        border = BorderStroke(1.dp, visualConfig.subtleBorderColor),
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .testTag("reset_appearance_defaults_button"),
    ) {
        Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Restaurar solo apariencia por defecto",
            color = accent,
        )
    }
}
