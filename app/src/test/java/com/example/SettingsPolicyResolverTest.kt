package com.example

import com.example.core.model.AiMetadataMode
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.AppBackdropMode
import com.example.core.model.BufferProfile
import com.example.core.model.DecoderPreference
import com.example.core.model.EngineResourceWeightEvaluator
import com.example.core.model.FrameRateMatchMode
import com.example.core.model.MotionProfile
import com.example.core.model.RefreshRatePolicy
import com.example.core.model.ResourcePowerMode
import com.example.core.model.SeekPrecisionMode
import com.example.core.model.SettingRuleKey
import com.example.core.model.SettingsPolicyResolver
import com.example.core.model.ThumbnailQualityMode
import com.example.core.model.TransitionStyle
import com.example.core.model.UserPlayerSettings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.VisualThemePreset
import com.example.ui.theme.AbyssalObsidian
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.DynamicColorEngine
import com.example.ui.theme.PureBlackAmoled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyResolverTest {

    @Test
    fun `amoled pure locks glass blur and ambient glow without mutating raw intent`() {
        val raw = UserPlayerSettings(
            backdropMode = AppBackdropMode.AMOLED_PURE,
            glassBlurIntensity = 1.25f,
            ambientGlowIntensity = 1.3f,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.GLASS_BLUR))
        assertFalse(resolved.isEnabled(SettingRuleKey.AMBIENT_GLOW))
        assertEquals(0.3f, resolved.effective.glassBlurIntensity, 0.001f)
        assertEquals(0f, resolved.effective.ambientGlowIntensity, 0.001f)
        assertEquals(1.25f, resolved.raw.glassBlurIntensity, 0.001f)
        assertEquals(1.3f, resolved.raw.ambientGlowIntensity, 0.001f)
    }

    @Test
    fun `instant motion profile disables transition style curve and speed`() {
        val raw = UserPlayerSettings(
            motionProfile = MotionProfile.INSTANT,
            transitionStyle = TransitionStyle.IRIS_SCALE,
            animationCurve = AnimationCurvePreset.SPRING_ORGANIC,
            animationSpeedScale = 1.4f,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.TRANSITION_STYLE))
        assertFalse(resolved.isEnabled(SettingRuleKey.ANIMATION_CURVE))
        assertFalse(resolved.isEnabled(SettingRuleKey.ANIMATION_SPEED))
        assertEquals(0f, resolved.effective.animationSpeedScale, 0.001f)
        assertTrue(resolved.activeRuleSummaries.isNotEmpty())
    }

    @Test
    fun `reduced motion caps excessive animation speed smoothly`() {
        val raw = UserPlayerSettings(
            motionProfile = MotionProfile.REDUCED,
            animationSpeedScale = 1.5f,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertTrue(resolved.isEnabled(SettingRuleKey.ANIMATION_SPEED))
        assertTrue(resolved.isOverridden(SettingRuleKey.ANIMATION_SPEED))
        assertEquals(0.75f, resolved.effective.animationSpeedScale, 0.001f)
    }

    @Test
    fun `battery saver forces 60hz caps blur and glow disables frame rate match and pauses thumbs`() {
        val raw = UserPlayerSettings(
            backdropMode = AppBackdropMode.DYNAMIC_OBSIDIAN,
            resourcePowerMode = ResourcePowerMode.BATTERY_SAVER,
            refreshRatePolicy = RefreshRatePolicy.MAX_120HZ,
            frameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
            pauseThumbnailsDuringPlayback = false,
            bufferProfile = BufferProfile.CINEMA_4K,
            glassBlurIntensity = 1.3f,
            ambientGlowIntensity = 1.2f,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.REFRESH_RATE))
        assertFalse(resolved.isEnabled(SettingRuleKey.FRAME_RATE_MATCH))
        assertFalse(resolved.isEnabled(SettingRuleKey.PAUSE_THUMBS_PLAYBACK))
        assertEquals(RefreshRatePolicy.BATTERY_60HZ, resolved.effective.refreshRatePolicy)
        assertEquals(FrameRateMatchMode.OFF, resolved.effective.frameRateMatchMode)
        assertTrue(resolved.effective.pauseThumbnailsDuringPlayback)
        assertEquals(BufferProfile.BALANCED, resolved.effective.bufferProfile)
        assertEquals(0.55f, resolved.effective.glassBlurIntensity, 0.001f)
        assertEquals(0.50f, resolved.effective.ambientGlowIntensity, 0.001f)
        assertEquals(1, resolved.effective.resourcePowerMode.maxThumbnailPermits)
    }

    @Test
    fun `60hz refresh policy disables seamless frame rate matching`() {
        val resolved = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                resourcePowerMode = ResourcePowerMode.BALANCED,
                refreshRatePolicy = RefreshRatePolicy.BATTERY_60HZ,
                frameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
            ),
        )
        assertFalse(resolved.isEnabled(SettingRuleKey.FRAME_RATE_MATCH))
        assertEquals(FrameRateMatchMode.OFF, resolved.effective.frameRateMatchMode)
    }

    @Test
    fun `hardware only honors explicit disable of software fallback while ffmpeg locks it on`() {
        val strictHw = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                decoderPreference = DecoderPreference.HARDWARE_ONLY,
                enableSoftwareDecoderFallback = false,
            ),
        )
        assertTrue(strictHw.isEnabled(SettingRuleKey.SOFTWARE_DECODER_FALLBACK))
        assertFalse(strictHw.effective.enableSoftwareDecoderFallback)

        val ffmpegLocked = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                decoderPreference = DecoderPreference.FFMPEG_PREFER,
                enableSoftwareDecoderFallback = false,
            ),
        )
        assertFalse(ffmpegLocked.isEnabled(SettingRuleKey.SOFTWARE_DECODER_FALLBACK))
        assertTrue(ffmpegLocked.effective.enableSoftwareDecoderFallback)
    }

    @Test
    fun `ffmpeg decoder disables video tunneling and dsp audio offload`() {
        val raw = UserPlayerSettings(
            decoderPreference = DecoderPreference.FFMPEG_PREFER,
            enableVideoTunneling = true,
            enableAudioOffload = true,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.VIDEO_TUNNELING))
        assertFalse(resolved.isEnabled(SettingRuleKey.AUDIO_OFFLOAD))
        assertFalse(resolved.effective.enableVideoTunneling)
        assertFalse(resolved.effective.enableAudioOffload)
        assertTrue(resolved.raw.enableVideoTunneling)
    }

    @Test
    fun `player seek gesture locks sensitivity when drag is off and warns when double tap is also off`() {
        val raw = UserPlayerSettings(
            enableSeekDragGesture = false,
            enableDoubleTapSeek = false,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.SEEK_GESTURE_SENSITIVITY))
        assertNotNull(resolved.reason(SettingRuleKey.SEEK_NAVIGATION_WARNING))
    }

    @Test
    fun `offline ai mode suspends online catalogs gemini model visual fallback and auto identify`() {
        val raw = UserPlayerSettings(
            aiMetadataMode = AiMetadataMode.OFFLINE_ONLY,
            geminiApiKey = "AIzaTest123",
            enableAniListSource = true,
            enableJikanSource = true,
            enableTvMazeSource = true,
            enableOpenMovieSource = true,
            enableWikipediaEsSource = true,
            enableVisualFrameFallback = true,
            autoIdentifyOnScan = true,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.ONLINE_CATALOGS))
        assertFalse(resolved.isEnabled(SettingRuleKey.METADATA_NETWORK_PROFILE))
        assertFalse(resolved.isEnabled(SettingRuleKey.METADATA_MAX_AI_BATCH))
        assertFalse(resolved.isEnabled(SettingRuleKey.GEMINI_MODEL))
        assertFalse(resolved.isEnabled(SettingRuleKey.VISUAL_FRAME_FALLBACK))
        assertFalse(resolved.isEnabled(SettingRuleKey.AUTO_IDENTIFY_ON_SCAN))
        assertFalse(resolved.effective.enableAniListSource)
        assertFalse(resolved.effective.enableJikanSource)
        assertFalse(resolved.effective.enableTvMazeSource)
        assertFalse(resolved.effective.enableOpenMovieSource)
        assertFalse(resolved.effective.enableWikipediaEsSource)
        assertFalse(resolved.effective.enableVisualFrameFallback)
        assertFalse(resolved.effective.autoIdentifyOnScan)
    }

    @Test
    fun `strict metadata confidence with auto identify emits informative threshold notice`() {
        val resolved = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                aiMetadataMode = AiMetadataMode.AUTO_SMART,
                geminiApiKey = "",
                metadataMinConfidence = 0.85f,
                autoIdentifyOnScan = true,
            ),
        )
        assertNotNull(resolved.reason(SettingRuleKey.METADATA_CONFIDENCE_THRESHOLD))
        assertFalse(resolved.isEnabled(SettingRuleKey.METADATA_MAX_AI_BATCH))
    }

    @Test
    fun `thumbnail quality presets have coherent resolution and compression bounds`() {
        assertTrue(ThumbnailQualityMode.ECO_480P.maxWidthPx < ThumbnailQualityMode.STANDARD_720P.maxWidthPx)
        assertTrue(ThumbnailQualityMode.STANDARD_720P.maxWidthPx < ThumbnailQualityMode.HIGH_960P.maxWidthPx)
        assertTrue(ThumbnailQualityMode.HIGH_960P.maxWidthPx < ThumbnailQualityMode.ULTRA_1440P.maxWidthPx)
        assertTrue(ThumbnailQualityMode.ECO_480P.jpegQuality in 50..95)
        assertTrue(ThumbnailQualityMode.ULTRA_1440P.jpegQuality in 50..95)
    }

    @Test
    fun `resource weight evaluator differentiates light battery config vs demanding 4k config`() {
        val lightResolved = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                backdropMode = AppBackdropMode.AMOLED_PURE,
                resourcePowerMode = ResourcePowerMode.BATTERY_SAVER,
                decoderPreference = DecoderPreference.HARDWARE_ONLY,
                enableSoftwareDecoderFallback = false,
                bufferProfile = BufferProfile.LOW_RAM,
                seekPrecisionMode = SeekPrecisionMode.FAST_KEYFRAME,
                enableVideoTunneling = true,
                enableAudioOffload = true,
                thumbnailQualityMode = ThumbnailQualityMode.ECO_480P,
            ),
        )
        val heavyResolved = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                backdropMode = AppBackdropMode.DYNAMIC_OBSIDIAN,
                resourcePowerMode = ResourcePowerMode.HIGH_PERFORMANCE,
                decoderPreference = DecoderPreference.FFMPEG_PREFER,
                bufferProfile = BufferProfile.CINEMA_4K,
                seekPrecisionMode = SeekPrecisionMode.EXACT_FRAME,
                thumbnailQualityMode = ThumbnailQualityMode.ULTRA_1440P,
                pauseThumbnailsDuringPlayback = false,
                glassBlurIntensity = 1.35f,
                ambientGlowIntensity = 1.35f,
            ),
        )

        val lightWeight = EngineResourceWeightEvaluator.evaluate(lightResolved.effective)
        val heavyWeight = EngineResourceWeightEvaluator.evaluate(heavyResolved.effective)

        assertTrue(heavyWeight.cpuFraction > lightWeight.cpuFraction)
        assertTrue(heavyWeight.gpuFraction > lightWeight.gpuFraction)
        assertTrue(heavyWeight.ramFraction > lightWeight.ramFraction)
        assertTrue(heavyWeight.batteryFraction > lightWeight.batteryFraction)
        assertEquals(4, heavyWeight.activePermitCount)
        assertEquals(1, lightWeight.activePermitCount)
    }

    @Test
    fun `active visual preset remains preserved across opacity changes in all backdrop modes`() {
        AppBackdropMode.entries.forEach { mode ->
            listOf(0.25f, 0.50f, 0.65f, 0.90f).forEach { opacity ->
                val raw = UserPlayerSettings(
                    backdropMode = mode,
                    activeVisualPreset = VisualThemePreset.CRYSTAL_LIQUID,
                    glassCardOpacity = opacity,
                )
                val resolved = SettingsPolicyResolver.resolve(raw)
                assertEquals(
                    VisualThemePreset.CRYSTAL_LIQUID,
                    resolved.effective.activeVisualPreset,
                )
                assertEquals(opacity, resolved.effective.glassCardOpacity, 0.001f)
            }
        }
    }

    @Test
    fun `all 6 visual theme presets are distinct and neon glow still obeys amoled pure locks`() {
        val signatures = VisualThemePreset.entries.map {
            "${it.fontPreset}_${it.transitionStyle}_${it.posterCornerRadiusDp}_${it.heroBannerStyle}_${it.bottomBarStyle}"
        }.toSet()
        assertEquals(VisualThemePreset.entries.size, signatures.size)

        val neon = VisualThemePreset.NEON_GLOW
        val resolved = SettingsPolicyResolver.resolve(
            UserPlayerSettings(
                backdropMode = AppBackdropMode.AMOLED_PURE,
                activeVisualPreset = neon,
                glassBlurIntensity = neon.blurIntensity,
                ambientGlowIntensity = neon.ambientGlow,
            ),
        )
        assertEquals(neon, resolved.effective.activeVisualPreset)
        assertEquals(0f, resolved.effective.ambientGlowIntensity, 0.001f)
        assertEquals(0.3f, resolved.effective.glassBlurIntensity, 0.001f)
    }

    @Test
    fun `dynamic color engine normalizes dark muddy and washed-out seeds and generates dual palettes`() {
        val darkMud = Color(0xFF0E293B)
        val normalizedDark = DynamicColorEngine.normalizeDynamicAccent(darkMud, isLight = false)
        assertTrue("Expected boosted luminance in dark mode, was ${normalizedDark.luminance()}", normalizedDark.luminance() > 0.16f)

        val washedPastel = Color(0xFFF5F8FA)
        val normalizedLight = DynamicColorEngine.normalizeDynamicAccent(washedPastel, isLight = true)
        assertTrue("Expected strong contrast in light mode, was ${normalizedLight.luminance()}", normalizedLight.luminance() < 0.35f)

        GlobalAccentPreset.entries.forEach { preset ->
            val darkPair = DynamicColorEngine.resolveDualAccentPair(preset, darkMud, isLight = false)
            val lightPair = DynamicColorEngine.resolveDualAccentPair(preset, darkMud, isLight = true)
            assertNotEquals(darkPair.primary, darkPair.secondaryGlow)
            assertNotEquals(lightPair.primary, lightPair.secondaryGlow)
            assertTrue(lightPair.primary.luminance() < 0.45f)
        }
    }

    @Test
    fun `dynamic obsidian canvas tints smoothly while amoled stays pure black`() {
        val rubySeed = Color(0xFFE50914)
        val obsidianCanvas = DynamicColorEngine.resolveCanvasColor(AppBackdropMode.DYNAMIC_OBSIDIAN, rubySeed)
        val amoledCanvas = DynamicColorEngine.resolveCanvasColor(AppBackdropMode.AMOLED_PURE, rubySeed)
        val slateCanvas = DynamicColorEngine.resolveCanvasColor(AppBackdropMode.DEEP_SLATE, rubySeed)

        assertEquals(PureBlackAmoled, amoledCanvas)
        assertEquals(DeepSlate, slateCanvas)
        assertNotEquals(AbyssalObsidian, obsidianCanvas)
        assertTrue(obsidianCanvas.red > AbyssalObsidian.red)
    }

    @Test
    fun `disabling double tap or hold speed locks dependent gesture controls without mutating raw intent`() {
        val raw = UserPlayerSettings(
            enableDoubleTapSeek = false,
            enableCenterDoubleTapPlayPause = true,
            enableHoldSpeedGesture = false,
            holdSpeedMultiplier = 1.5f,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertFalse(resolved.isEnabled(SettingRuleKey.CENTER_DOUBLE_TAP_PLAY_PAUSE))
        assertFalse(resolved.effective.enableCenterDoubleTapPlayPause)
        assertTrue(resolved.raw.enableCenterDoubleTapPlayPause)
        assertFalse(resolved.isEnabled(SettingRuleKey.HOLD_SPEED_MULTIPLIER))
        assertEquals(1.5f, resolved.raw.holdSpeedMultiplier, 0.001f)
    }

    @Test
    fun `pinch zoom with video tunneling and hold speed with audio offload emit informative notices`() {
        val raw = UserPlayerSettings(
            decoderPreference = DecoderPreference.AUTO_HARDWARE_FIRST,
            enablePinchToZoom = true,
            enableVideoTunneling = true,
            enableHoldSpeedGesture = true,
            enableAudioOffload = true,
        )
        val resolved = SettingsPolicyResolver.resolve(raw)

        assertNotNull(resolved.reason(SettingRuleKey.PINCH_ZOOM_TUNNELING_NOTE))
        assertNotNull(resolved.reason(SettingRuleKey.HOLD_SPEED_OFFLOAD_NOTE))
    }
}
