package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.AppBackdropMode
import com.example.core.model.BottomBarStyle
import com.example.core.model.CardDensityMode
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.HeroBannerStyle
import com.example.core.model.MotionProfile
import com.example.core.model.ResourcePowerMode
import com.example.core.model.SettingsPolicyResolver
import com.example.core.model.TransitionStyle
import com.example.core.model.UserPlayerSettings

@Immutable
data class LumaVisualConfig(
    val isLight: Boolean = false,
    val accentColor: Color = GlacialCyan,
    val secondaryAccentColor: Color = GlacialIndigoGlow,
    val posterAccentColor: Color = GlacialCyan,
    val onAccentColor: Color = AbyssalObsidian,
    val canvasColor: Color = AbyssalObsidian,
    val glassSurfaceTint: Color = Color(0xFF141C2B),
    val dynamicSeedColor: Color = GlacialCyan,
    val inkPrimary: Color = InkPrimary,
    val inkSecondary: Color = InkSecondary,
    val inkTertiary: Color = InkTertiary,
    val emeraldAccent: Color = EmeraldHealthy,
    val amberAccent: Color = ProjectorAmber,
    val coralAccent: Color = CoralAlert,
    val subtleSurfaceFill: Color = Color(0x0FFFFFFF),
    val subtleBorderColor: Color = Color(0x16FFFFFF),
    val trackSubtle: Color = Color(0x1EFFFFFF),
    val backdropMode: AppBackdropMode = AppBackdropMode.DYNAMIC_OBSIDIAN,
    val glassBlurIntensity: Float = 1.0f,
    val glassCardOpacity: Float = 0.60f,
    val glassBorderOpacity: Float = 0.22f,
    val showGlassSpecularHighlight: Boolean = true,
    val ambientGlowIntensity: Float = 1.0f,
    val posterCornerRadiusDp: Int = 20,
    val showPosterProgressBars: Boolean = true,
    val showPosterBadges: Boolean = true,
    val motionProfile: MotionProfile = MotionProfile.FLUID_120HZ,
    val transitionStyle: TransitionStyle = TransitionStyle.CINEMA_SPRING,
    val animationCurve: AnimationCurvePreset = AnimationCurvePreset.SPRING_ORGANIC,
    val animationSpeedScale: Float = 1.0f,
    val heroBannerStyle: HeroBannerStyle = HeroBannerStyle.IMMERSIVE,
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.FLOATING_PILL,
    val cardDensity: CardDensityMode = CardDensityMode.BALANCED,
    val resourcePowerMode: ResourcePowerMode = ResourcePowerMode.BALANCED,
)

val LocalLumaVisualConfig: ProvidableCompositionLocal<LumaVisualConfig> =
    staticCompositionLocalOf { LumaVisualConfig() }

fun resolveAccentColor(
    preset: GlobalAccentPreset,
    dynamicPosterAccent: Color = GlacialCyan,
    isLight: Boolean = false,
): Color = DynamicColorEngine.resolveDualAccentPair(
    preset = preset,
    dynamicPosterAccent = dynamicPosterAccent,
    isLight = isLight,
).primary

val LumaCineShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LumaCineTheme(
    settings: UserPlayerSettings = UserPlayerSettings(),
    dynamicPosterAccent: Color = GlacialCyan,
    content: @Composable () -> Unit,
) {
    val resolved = remember(settings) { SettingsPolicyResolver.resolve(settings) }
    val effective = resolved.effective
    val isLight = effective.backdropMode.isLight

    val dualPair = remember(effective.accentPreset, dynamicPosterAccent, isLight) {
        DynamicColorEngine.resolveDualAccentPair(
            preset = effective.accentPreset,
            dynamicPosterAccent = dynamicPosterAccent,
            isLight = isLight,
        )
    }
    val posterAccent = remember(effective.accentPreset, dynamicPosterAccent) {
        DynamicColorEngine.resolveDualAccentPair(
            preset = effective.accentPreset,
            dynamicPosterAccent = dynamicPosterAccent,
            isLight = false,
        ).primary
    }
    val resolvedAccent = dualPair.primary
    val onAccent = dualPair.onPrimary
    val canvasColor = remember(effective.backdropMode, dynamicPosterAccent) {
        DynamicColorEngine.resolveCanvasColor(effective.backdropMode, dynamicPosterAccent)
    }
    val glassSurfaceTint = remember(effective.backdropMode, dynamicPosterAccent) {
        DynamicColorEngine.resolveGlassSurfaceTint(effective.backdropMode, dynamicPosterAccent)
    }

    val colorScheme = remember(dualPair, canvasColor, effective.backdropMode, isLight) {
        if (isLight) {
            lightColorScheme(
                primary = resolvedAccent,
                onPrimary = onAccent,
                primaryContainer = resolvedAccent.copy(alpha = 0.14f),
                onPrimaryContainer = resolvedAccent,
                secondary = dualPair.secondaryGlow,
                onSecondary = Color.White,
                secondaryContainer = dualPair.secondaryGlow.copy(alpha = 0.14f),
                onSecondaryContainer = dualPair.secondaryGlow,
                background = PearlCanvas,
                onBackground = InkDarkPrimary,
                surface = PearlSurface,
                onSurface = InkDarkPrimary,
                surfaceVariant = PearlSurfaceElevated,
                onSurfaceVariant = InkDarkSecondary,
                outline = LightBorderSubtle,
                outlineVariant = LightBorderHairline,
                error = CoralLightMode,
                onError = Color.White,
            )
        } else {
            val surfaceHex = when (effective.backdropMode) {
                AppBackdropMode.AMOLED_PURE -> PureBlackAmoled
                AppBackdropMode.DYNAMIC_OBSIDIAN -> glassSurfaceTint
                AppBackdropMode.DEEP_SLATE -> FrostedCardSurface
                AppBackdropMode.PEARL_LIGHT -> DeepSlate
            }
            darkColorScheme(
                primary = resolvedAccent,
                onPrimary = onAccent,
                primaryContainer = resolvedAccent.copy(alpha = 0.22f),
                onPrimaryContainer = resolvedAccent,
                secondary = dualPair.secondaryGlow,
                onSecondary = if (dualPair.secondaryGlow.luminance() > 0.44f) AbyssalObsidian else Color.White,
                secondaryContainer = dualPair.secondaryGlow.copy(alpha = 0.20f),
                onSecondaryContainer = dualPair.secondaryGlow,
                background = canvasColor,
                onBackground = InkPrimary,
                surface = surfaceHex,
                onSurface = InkPrimary,
                surfaceVariant = FrostedCardSurface,
                onSurfaceVariant = InkSecondary,
                outline = FrostedBorderLight,
                outlineVariant = FrostedBorderSubtle,
                error = CoralAlert,
                onError = AbyssalObsidian,
            )
        }
    }

    val typography = remember(effective.fontPreset, effective.uiTextScale) {
        buildLumaCineTypography(effective.fontPreset, effective.uiTextScale)
    }

    val visualConfig = remember(
        isLight,
        dualPair,
        posterAccent,
        canvasColor,
        glassSurfaceTint,
        dynamicPosterAccent,
        effective,
    ) {
        LumaVisualConfig(
            isLight = isLight,
            accentColor = resolvedAccent,
            secondaryAccentColor = dualPair.secondaryGlow,
            posterAccentColor = posterAccent,
            onAccentColor = onAccent,
            canvasColor = canvasColor,
            glassSurfaceTint = glassSurfaceTint,
            dynamicSeedColor = dynamicPosterAccent,
            inkPrimary = if (isLight) InkDarkPrimary else InkPrimary,
            inkSecondary = if (isLight) InkDarkSecondary else InkSecondary,
            inkTertiary = if (isLight) InkDarkTertiary else InkTertiary,
            emeraldAccent = if (isLight) EmeraldLight else EmeraldHealthy,
            amberAccent = if (isLight) AmberLightMode else ProjectorAmber,
            coralAccent = if (isLight) CoralLightMode else CoralAlert,
            subtleSurfaceFill = if (isLight) Color(0x0E64748B) else Color(0x0DFFFFFF),
            subtleBorderColor = if (isLight) Color(0x2A94A3B8) else Color(0x14FFFFFF),
            trackSubtle = if (isLight) Color(0x2694A3B8) else Color(0x1EFFFFFF),
            backdropMode = effective.backdropMode,
            glassBlurIntensity = effective.glassBlurIntensity,
            glassCardOpacity = effective.glassCardOpacity,
            glassBorderOpacity = effective.glassBorderOpacity,
            showGlassSpecularHighlight = effective.showGlassSpecularHighlight,
            ambientGlowIntensity = effective.ambientGlowIntensity,
            posterCornerRadiusDp = effective.posterCornerRadiusDp,
            showPosterProgressBars = effective.showPosterProgressBars,
            showPosterBadges = effective.showPosterBadges,
            motionProfile = effective.motionProfile,
            transitionStyle = effective.transitionStyle,
            animationCurve = effective.animationCurve,
            animationSpeedScale = effective.animationSpeedScale,
            heroBannerStyle = effective.heroBannerStyle,
            bottomBarStyle = effective.bottomBarStyle,
            cardDensity = effective.cardDensity,
            resourcePowerMode = effective.resourcePowerMode,
        )
    }

    CompositionLocalProvider(LocalLumaVisualConfig provides visualConfig) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = LumaCineShapes,
            content = content,
        )
    }
}

private object ColorTokens {
    val SecondaryContainer = Color(0xFF312208)
    val AmberLight = Color(0xFFFDE68A)
}
