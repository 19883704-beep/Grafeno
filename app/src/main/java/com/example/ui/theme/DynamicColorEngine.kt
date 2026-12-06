package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.example.core.model.AppBackdropMode
import com.example.core.model.ContinueWatchingEntry
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.VideoItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Immutable
data class DualAccentPair(
    val primary: Color,
    val secondaryGlow: Color,
    val onPrimary: Color,
)

/**
 * Pure deterministic chromatic engine powering Global Accent dual palettes,
 * Dynamic Poster contrast/vibrance normalization, and Dynamic Obsidian surface tinting.
 */
object DynamicColorEngine {

    private val PLACEHOLDER_DEFAULT_ARGBA = setOf(
        0L,
        0xFF0E293BL,
        0xFF0F2C3EL,
        0xFF102B3FL,
    )

    fun resolveActiveTitleSeedColor(
        videos: List<VideoItem>,
        continueWatching: List<ContinueWatchingEntry> = emptyList(),
        focusedAccentArgb: Long? = null,
    ): Color {
        if (focusedAccentArgb != null && focusedAccentArgb !in PLACEHOLDER_DEFAULT_ARGBA) {
            return Color(focusedAccentArgb)
        }
        val activePlayed = videos
            .filter { it.lastPlayedAt > 0L }
            .maxByOrNull { it.lastPlayedAt }
        val continueCandidate = continueWatching.firstOrNull()?.activeVideo
        val extractedCandidate = videos.firstOrNull {
            !it.thumbnailPath.isNullOrBlank() && it.accentColorArgb !in PLACEHOLDER_DEFAULT_ARGBA
        }
        val chosen = activePlayed ?: continueCandidate ?: extractedCandidate ?: videos.firstOrNull()
            ?: return GlacialCyan

        return if (chosen.thumbnailPath.isNullOrBlank() && chosen.accentColorArgb in PLACEHOLDER_DEFAULT_ARGBA) {
            GlacialCyan
        } else {
            Color(chosen.accentColorArgb)
        }
    }

    fun resolveDualAccentPair(
        preset: GlobalAccentPreset,
        dynamicPosterAccent: Color = GlacialCyan,
        isLight: Boolean = false,
    ): DualAccentPair {
        val (primary, secondary) = if (isLight) {
            when (preset) {
                GlobalAccentPreset.GLACIAL_CYAN -> GlacialCyanLight to GlacialIndigoLightGlow
                GlobalAccentPreset.NETFLIX_CRIMSON -> CrimsonLight to CrimsonAmberLightGlow
                GlobalAccentPreset.ELECTRIC_VIOLET -> ElectricVioletLight to VioletMagentaLightGlow
                GlobalAccentPreset.EMERALD_PULSE -> EmeraldLight to EmeraldAquaLightGlow
                GlobalAccentPreset.AMBER_GOLD -> AmberLightMode to AmberTerracottaLightGlow
                GlobalAccentPreset.SAKURA_NEON -> SakuraPinkLight to SakuraLavenderLightGlow
                GlobalAccentPreset.COBALT_BLUE -> CobaltBlueLight to CobaltPolarLightGlow
                GlobalAccentPreset.ABYSSAL_TEAL -> AbyssalTealLight to TealSkyLightGlow
                GlobalAccentPreset.TITANIUM_SILVER -> TitaniumSilverLight to TitaniumSlateLightGlow
                GlobalAccentPreset.DYNAMIC_POSTER -> {
                    val normalized = normalizeDynamicAccent(dynamicPosterAccent, isLight = true)
                    normalized to computeHarmonicSecondary(normalized, isLight = true)
                }
            }
        } else {
            when (preset) {
                GlobalAccentPreset.GLACIAL_CYAN -> GlacialCyan to GlacialIndigoGlow
                GlobalAccentPreset.NETFLIX_CRIMSON -> NetflixRed to CrimsonAmberGlow
                GlobalAccentPreset.ELECTRIC_VIOLET -> ElectricViolet to VioletMagentaGlow
                GlobalAccentPreset.EMERALD_PULSE -> EmeraldHealthy to EmeraldAquaGlow
                GlobalAccentPreset.AMBER_GOLD -> ProjectorAmber to AmberTerracottaGlow
                GlobalAccentPreset.SAKURA_NEON -> SakuraPink to SakuraLavenderGlow
                GlobalAccentPreset.COBALT_BLUE -> CobaltBlue to CobaltPolarGlow
                GlobalAccentPreset.ABYSSAL_TEAL -> AbyssalTeal to TealSkyGlow
                GlobalAccentPreset.TITANIUM_SILVER -> TitaniumSilver to TitaniumSlateGlow
                GlobalAccentPreset.DYNAMIC_POSTER -> {
                    val normalized = normalizeDynamicAccent(dynamicPosterAccent, isLight = false)
                    normalized to computeHarmonicSecondary(normalized, isLight = false)
                }
            }
        }

        val onPrimary = if (primary.luminance() > 0.44f) AbyssalObsidian else Color.White
        return DualAccentPair(
            primary = primary,
            secondaryGlow = secondary,
            onPrimary = onPrimary,
        )
    }

    /**
     * Guards dynamic poster colors against dark-on-dark mud (e.g. #0E293B) or
     * washed-out low-contrast pastels in Claro Cristal.
     */
    fun normalizeDynamicAccent(seed: Color, isLight: Boolean): Color {
        val (h, s, l) = rgbToHsl(seed.red, seed.green, seed.blue)
        // If frame is almost pure neutral grayscale, shift toward crisp glacial/slate tone
        val isNeutral = s < 0.08f
        val targetHue = if (isNeutral) 202f else h
        val targetSat = if (isLight) {
            if (isNeutral) 0.52f else s.coerceIn(0.62f, 0.88f)
        } else {
            if (isNeutral) 0.65f else s.coerceIn(0.64f, 0.92f)
        }
        val targetLight = if (isLight) {
            l.coerceIn(0.32f, 0.43f)
        } else {
            l.coerceIn(0.56f, 0.70f)
        }
        return hslToColor(targetHue, targetSat, targetLight)
    }

    /**
     * Generates an analogous/split harmonic secondary glow (+34 deg hue shift)
     * so Dynamic mode always exhibits rich two-tone depth.
     */
    fun computeHarmonicSecondary(primary: Color, isLight: Boolean): Color {
        val (h, s, l) = rgbToHsl(primary.red, primary.green, primary.blue)
        val shiftedHue = (h + 34f) % 360f
        val shiftedSat = (s * 0.94f).coerceIn(0.55f, 0.90f)
        val shiftedLight = if (isLight) {
            (l + 0.04f).coerceIn(0.36f, 0.48f)
        } else {
            (l + 0.05f).coerceIn(0.58f, 0.74f)
        }
        return hslToColor(shiftedHue, shiftedSat, shiftedLight)
    }

    /**
     * Produces the deep obsidian background canvas for AppBackdropMode.DYNAMIC_OBSIDIAN,
     * subtly infused (~6%) with the active title's harmonic color while preserving OLED-deep blacks.
     */
    fun resolveCanvasColor(backdropMode: AppBackdropMode, dynamicSeed: Color): Color {
        return when (backdropMode) {
            AppBackdropMode.AMOLED_PURE -> PureBlackAmoled
            AppBackdropMode.DEEP_SLATE -> DeepSlate
            AppBackdropMode.PEARL_LIGHT -> PearlCanvas
            AppBackdropMode.DYNAMIC_OBSIDIAN -> {
                val vibrantSeed = normalizeDynamicAccent(dynamicSeed, isLight = false)
                lerp(AbyssalObsidian, vibrantSeed, 0.065f)
            }
        }
    }

    /**
     * Subtle obsidian surface tint for frosted cards under DYNAMIC_OBSIDIAN.
     */
    fun resolveGlassSurfaceTint(backdropMode: AppBackdropMode, dynamicSeed: Color): Color {
        return when (backdropMode) {
            AppBackdropMode.PEARL_LIGHT -> PearlSurface
            AppBackdropMode.AMOLED_PURE -> Color(0xFF0A0C10)
            AppBackdropMode.DEEP_SLATE -> Color(0xFF151E2E)
            AppBackdropMode.DYNAMIC_OBSIDIAN -> {
                val vibrantSeed = normalizeDynamicAccent(dynamicSeed, isLight = false)
                lerp(Color(0xFF111724), vibrantSeed, 0.09f)
            }
        }
    }

    private fun rgbToHsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val l = (maxC + minC) / 2f
        if (maxC == minC) {
            return Triple(0f, 0f, l)
        }
        val d = maxC - minC
        val s = if (l > 0.5f) d / (2f - maxC - minC) else d / (maxC + minC)
        val hRaw = when (maxC) {
            r -> ((g - b) / d) + (if (g < b) 6f else 0f)
            g -> ((b - r) / d) + 2f
            else -> ((r - g) / d) + 4f
        }
        val h = ((hRaw * 60f) % 360f + 360f) % 360f
        return Triple(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hslToColor(h: Float, s: Float, l: Float): Color {
        if (s <= 0.001f) {
            return Color(l, l, l, 1f)
        }
        val c = (1f - abs(2f * l - 1f)) * s
        val hueSegment = (((h % 360f) + 360f) % 360f) / 60f
        val x = c * (1f - abs(hueSegment % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            hueSegment < 1f -> Triple(c, x, 0f)
            hueSegment < 2f -> Triple(x, c, 0f)
            hueSegment < 3f -> Triple(0f, c, x)
            hueSegment < 4f -> Triple(0f, x, c)
            hueSegment < 5f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
}
