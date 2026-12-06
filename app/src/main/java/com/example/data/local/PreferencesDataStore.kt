package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AiMetadataMode
import com.example.core.model.AnimationCurvePreset
import com.example.core.model.AppBackdropMode
import com.example.core.model.AppFontPreset
import com.example.core.model.BottomBarStyle
import com.example.core.model.BufferProfile
import com.example.core.model.CardDensityMode
import com.example.core.model.DecoderPreference
import com.example.core.model.FrameRateMatchMode
import com.example.core.model.GeminiFreeModel
import com.example.core.model.GlobalAccentPreset
import com.example.core.model.HeroBannerStyle
import com.example.core.model.MetadataLanguagePreference
import com.example.core.model.MetadataNetworkProfile
import com.example.core.model.MotionProfile
import com.example.core.model.PlayerOrientationMode
import com.example.core.model.RefreshRatePolicy
import com.example.core.model.ResolvedPlayerSettings
import com.example.core.model.ResourcePowerMode
import com.example.core.model.ResumePolicy
import com.example.core.model.SeekPrecisionMode
import com.example.core.model.SettingsPolicyResolver
import com.example.core.model.SortOption
import com.example.core.model.ThumbnailQualityMode
import com.example.core.model.TransitionStyle
import com.example.core.model.UserPlayerSettings
import com.example.core.model.VideoAspectMode
import com.example.core.model.VisualThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.lumaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lumacine_settings",
)

class PreferencesDataStore(private val context: Context) {
    private object Keys {
        val BACKDROP_MODE = stringPreferencesKey("backdrop_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val GLASS_BLUR = floatPreferencesKey("glass_blur_intensity")
        val GLASS_CARD_OPACITY = floatPreferencesKey("glass_card_opacity")
        val GLASS_BORDER_OPACITY = floatPreferencesKey("glass_border_opacity")
        val FONT_PRESET = stringPreferencesKey("font_preset")
        val UI_TEXT_SCALE = floatPreferencesKey("ui_text_scale")
        val MOTION_PROFILE = stringPreferencesKey("motion_profile")
        val TRANSITION_STYLE = stringPreferencesKey("transition_style")
        val ANIMATION_CURVE = stringPreferencesKey("animation_curve")
        val ANIMATION_SPEED_SCALE = floatPreferencesKey("animation_speed_scale")
        val HERO_BANNER_STYLE = stringPreferencesKey("hero_banner_style")
        val BOTTOM_BAR_STYLE = stringPreferencesKey("bottom_bar_style")
        val CARD_DENSITY = stringPreferencesKey("card_density")
        val ACTIVE_VISUAL_PRESET = stringPreferencesKey("active_visual_preset")
        val SHOW_SPECULAR_HIGHLIGHT = booleanPreferencesKey("show_glass_specular_highlight")
        val AMBIENT_GLOW_INTENSITY = floatPreferencesKey("ambient_glow_intensity")
        val GRID_COLUMNS = intPreferencesKey("grid_column_override")
        val POSTER_RADIUS = intPreferencesKey("poster_corner_radius_dp")
        val SHOW_PROGRESS_BARS = booleanPreferencesKey("show_poster_progress_bars")
        val SHOW_POSTER_BADGES = booleanPreferencesKey("show_poster_badges")

        val RESOURCE_POWER_MODE = stringPreferencesKey("resource_power_mode")
        val DECODER_PREF = stringPreferencesKey("decoder_preference")
        val SOFTWARE_DECODER_FALLBACK = booleanPreferencesKey("enable_software_decoder_fallback")
        val BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        val REFRESH_RATE_POLICY = stringPreferencesKey("refresh_rate_policy")
        val FRAME_RATE_MATCH = stringPreferencesKey("frame_rate_match_mode")
        val SEEK_PRECISION_MODE = stringPreferencesKey("seek_precision_mode")
        val VIDEO_TUNNELING = booleanPreferencesKey("enable_video_tunneling")
        val AUDIO_OFFLOAD = booleanPreferencesKey("enable_audio_offload")
        val THUMBNAIL_QUALITY_MODE = stringPreferencesKey("thumbnail_quality_mode")
        val MAX_THUMBNAIL_CACHE_MB = intPreferencesKey("max_thumbnail_cache_mb")
        val PAUSE_THUMBS_DURING_PLAYBACK = booleanPreferencesKey("pause_thumbnails_during_playback")

        val SEEK_STEP = intPreferencesKey("seek_step_seconds")
        val DOUBLE_TAP_SEEK = booleanPreferencesKey("enable_double_tap_seek")
        val CENTER_DOUBLE_TAP_PLAY_PAUSE = booleanPreferencesKey("enable_center_double_tap_play_pause")
        val HOLD_SPEED_GESTURE = booleanPreferencesKey("enable_hold_speed_gesture")
        val HOLD_SPEED_MULTIPLIER = floatPreferencesKey("hold_speed_multiplier")
        val PINCH_TO_ZOOM = booleanPreferencesKey("enable_pinch_to_zoom")
        val GESTURE_BRIGHTNESS = booleanPreferencesKey("enable_brightness_gesture")
        val GESTURE_VOLUME = booleanPreferencesKey("enable_volume_gesture")
        val GESTURE_SEEK_DRAG = booleanPreferencesKey("enable_seek_drag_gesture")
        val SEEK_SENSITIVITY = floatPreferencesKey("seek_gesture_sensitivity")
        val GESTURE_EDGE_GUARD = booleanPreferencesKey("enable_gesture_edge_guard")
        val PLAYER_HAPTICS = booleanPreferencesKey("enable_player_haptics")
        val HUD_AUTO_HIDE_MS = longPreferencesKey("hud_auto_hide_ms")
        val ORIENTATION_MODE = stringPreferencesKey("orientation_mode")
        val RESUME_POLICY = stringPreferencesKey("resume_policy")
        val DEFAULT_ASPECT_MODE = stringPreferencesKey("default_aspect_mode")
        val REMEMBER_LAST_BRIGHTNESS = booleanPreferencesKey("remember_last_brightness")
        val SAVED_PLAYER_BRIGHTNESS = floatPreferencesKey("saved_player_brightness")
        val REQUIRE_LONG_PRESS_UNLOCK = booleanPreferencesKey("require_long_press_to_unlock")
        val AUTO_HIDE_LOCK_PILL = booleanPreferencesKey("auto_hide_lock_pill")
        val USE_GLOBAL_ACCENT_PLAYER = booleanPreferencesKey("use_global_accent_in_player")
        val AUTO_PLAY_NEXT_EPISODE = booleanPreferencesKey("auto_play_next_episode")
        val REMEMBER_SPEED_PER_VIDEO = booleanPreferencesKey("remember_speed_per_video")
        val AUTO_ENTER_PIP_ON_LEAVE = booleanPreferencesKey("auto_enter_pip_on_leave")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val SUB_SCALE = floatPreferencesKey("subtitle_text_scale")
        val SUB_BACKDROP = floatPreferencesKey("subtitle_backdrop_opacity")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")

        val DEFAULT_CATALOG_SORT = stringPreferencesKey("default_catalog_sort")
        val SCAN_MEDIASTORE_VIDEOS = booleanPreferencesKey("scan_mediastore_videos")
        val MIN_VIDEO_DURATION_SEC = intPreferencesKey("min_video_duration_seconds")
        val AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")

        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL_ID = stringPreferencesKey("gemini_model_id")
        val AI_METADATA_MODE = stringPreferencesKey("ai_metadata_mode")
        val VISUAL_FRAME_FALLBACK = booleanPreferencesKey("enable_visual_frame_fallback")
        val SOURCE_ANILIST = booleanPreferencesKey("enable_anilist_source")
        val SOURCE_JIKAN = booleanPreferencesKey("enable_jikan_source")
        val SOURCE_TVMAZE = booleanPreferencesKey("enable_tvmaze_source")
        val SOURCE_OPEN_MOVIE = booleanPreferencesKey("enable_open_movie_source")
        val SOURCE_WIKIPEDIA_ES = booleanPreferencesKey("enable_wikipedia_es_source")
        val METADATA_LANGUAGE_PREF = stringPreferencesKey("metadata_language_preference")
        val METADATA_MIN_CONFIDENCE = floatPreferencesKey("metadata_min_confidence")
        val METADATA_NETWORK_PROFILE = stringPreferencesKey("metadata_network_profile")
        val MAX_AI_CALLS_PER_BATCH = intPreferencesKey("max_ai_calls_per_batch")
        val PROTECT_EDITED_METADATA = booleanPreferencesKey("protect_edited_metadata")
        val SYNC_NFO_SIDECAR = booleanPreferencesKey("sync_nfo_sidecar_files")
        val AUTO_IDENTIFY_ON_SCAN = booleanPreferencesKey("auto_identify_on_scan")
    }

    val settings: Flow<UserPlayerSettings> = context.lumaPrefsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            UserPlayerSettings(
                backdropMode = enumOrDefault(prefs[Keys.BACKDROP_MODE], AppBackdropMode.DYNAMIC_OBSIDIAN),
                accentPreset = enumOrDefault(prefs[Keys.ACCENT_PRESET], GlobalAccentPreset.GLACIAL_CYAN),
                glassBlurIntensity = prefs[Keys.GLASS_BLUR] ?: 1.0f,
                glassCardOpacity = prefs[Keys.GLASS_CARD_OPACITY] ?: 0.60f,
                glassBorderOpacity = prefs[Keys.GLASS_BORDER_OPACITY] ?: 0.22f,
                fontPreset = enumOrDefault(prefs[Keys.FONT_PRESET], AppFontPreset.SPACE_JAKARTA),
                uiTextScale = prefs[Keys.UI_TEXT_SCALE] ?: 1.0f,
                motionProfile = enumOrDefault(prefs[Keys.MOTION_PROFILE], MotionProfile.FLUID_120HZ),
                transitionStyle = enumOrDefault(prefs[Keys.TRANSITION_STYLE], TransitionStyle.CINEMA_SPRING),
                animationCurve = enumOrDefault(prefs[Keys.ANIMATION_CURVE], AnimationCurvePreset.SPRING_ORGANIC),
                animationSpeedScale = prefs[Keys.ANIMATION_SPEED_SCALE] ?: 1.0f,
                heroBannerStyle = enumOrDefault(prefs[Keys.HERO_BANNER_STYLE], HeroBannerStyle.IMMERSIVE),
                bottomBarStyle = enumOrDefault(prefs[Keys.BOTTOM_BAR_STYLE], BottomBarStyle.FLOATING_PILL),
                cardDensity = enumOrDefault(prefs[Keys.CARD_DENSITY], CardDensityMode.BALANCED),
                activeVisualPreset = enumOrDefault(
                    prefs[Keys.ACTIVE_VISUAL_PRESET],
                    inferVisualPreset(
                        cardOpacity = prefs[Keys.GLASS_CARD_OPACITY] ?: 0.60f,
                        blurIntensity = prefs[Keys.GLASS_BLUR] ?: 1.0f,
                        specular = prefs[Keys.SHOW_SPECULAR_HIGHLIGHT] ?: true,
                    ),
                ),
                showGlassSpecularHighlight = prefs[Keys.SHOW_SPECULAR_HIGHLIGHT] ?: true,
                ambientGlowIntensity = prefs[Keys.AMBIENT_GLOW_INTENSITY] ?: 1.0f,
                gridColumnOverride = prefs[Keys.GRID_COLUMNS] ?: 0,
                posterCornerRadiusDp = prefs[Keys.POSTER_RADIUS] ?: 20,
                showPosterProgressBars = prefs[Keys.SHOW_PROGRESS_BARS] ?: true,
                showPosterBadges = prefs[Keys.SHOW_POSTER_BADGES] ?: true,

                resourcePowerMode = enumOrDefault(prefs[Keys.RESOURCE_POWER_MODE], ResourcePowerMode.BALANCED),
                decoderPreference = enumOrDefault(prefs[Keys.DECODER_PREF], DecoderPreference.AUTO_HARDWARE_FIRST),
                enableSoftwareDecoderFallback = prefs[Keys.SOFTWARE_DECODER_FALLBACK] ?: true,
                bufferProfile = enumOrDefault(prefs[Keys.BUFFER_PROFILE], BufferProfile.BALANCED),
                refreshRatePolicy = enumOrDefault(prefs[Keys.REFRESH_RATE_POLICY], RefreshRatePolicy.MAX_120HZ),
                frameRateMatchMode = enumOrDefault(prefs[Keys.FRAME_RATE_MATCH], FrameRateMatchMode.SEAMLESS_ONLY),
                seekPrecisionMode = enumOrDefault(prefs[Keys.SEEK_PRECISION_MODE], SeekPrecisionMode.FAST_KEYFRAME),
                enableVideoTunneling = prefs[Keys.VIDEO_TUNNELING] ?: false,
                enableAudioOffload = prefs[Keys.AUDIO_OFFLOAD] ?: false,
                thumbnailQualityMode = enumOrDefault(prefs[Keys.THUMBNAIL_QUALITY_MODE], ThumbnailQualityMode.STANDARD_720P),
                maxThumbnailCacheMb = prefs[Keys.MAX_THUMBNAIL_CACHE_MB] ?: 250,
                pauseThumbnailsDuringPlayback = prefs[Keys.PAUSE_THUMBS_DURING_PLAYBACK] ?: true,

                seekStepSeconds = prefs[Keys.SEEK_STEP] ?: 10,
                enableDoubleTapSeek = prefs[Keys.DOUBLE_TAP_SEEK] ?: true,
                enableCenterDoubleTapPlayPause = prefs[Keys.CENTER_DOUBLE_TAP_PLAY_PAUSE] ?: true,
                enableHoldSpeedGesture = prefs[Keys.HOLD_SPEED_GESTURE] ?: true,
                holdSpeedMultiplier = (prefs[Keys.HOLD_SPEED_MULTIPLIER] ?: 2.0f).coerceIn(1.5f, 2.5f),
                enablePinchToZoom = prefs[Keys.PINCH_TO_ZOOM] ?: true,
                enableBrightnessGesture = prefs[Keys.GESTURE_BRIGHTNESS] ?: true,
                enableVolumeGesture = prefs[Keys.GESTURE_VOLUME] ?: true,
                enableSeekDragGesture = prefs[Keys.GESTURE_SEEK_DRAG] ?: true,
                seekGestureSensitivity = prefs[Keys.SEEK_SENSITIVITY] ?: 1.0f,
                enableGestureEdgeGuard = prefs[Keys.GESTURE_EDGE_GUARD] ?: true,
                enablePlayerHaptics = prefs[Keys.PLAYER_HAPTICS] ?: true,
                hudAutoHideMs = prefs[Keys.HUD_AUTO_HIDE_MS] ?: 3500L,
                orientationMode = enumOrDefault(prefs[Keys.ORIENTATION_MODE], PlayerOrientationMode.LANDSCAPE_LOCK),
                resumePolicy = enumOrDefault(prefs[Keys.RESUME_POLICY], ResumePolicy.CONTINUE_WHERE_LEFT),
                defaultAspectMode = enumOrDefault(prefs[Keys.DEFAULT_ASPECT_MODE], VideoAspectMode.FIT),
                rememberLastBrightness = prefs[Keys.REMEMBER_LAST_BRIGHTNESS] ?: true,
                savedPlayerBrightness = prefs[Keys.SAVED_PLAYER_BRIGHTNESS] ?: -1f,
                requireLongPressToUnlock = prefs[Keys.REQUIRE_LONG_PRESS_UNLOCK] ?: true,
                autoHideLockPill = prefs[Keys.AUTO_HIDE_LOCK_PILL] ?: true,
                useGlobalAccentInPlayer = prefs[Keys.USE_GLOBAL_ACCENT_PLAYER] ?: true,
                autoPlayNextEpisode = prefs[Keys.AUTO_PLAY_NEXT_EPISODE] ?: true,
                rememberSpeedPerVideo = prefs[Keys.REMEMBER_SPEED_PER_VIDEO] ?: true,
                autoEnterPipOnLeave = prefs[Keys.AUTO_ENTER_PIP_ON_LEAVE] ?: true,
                defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
                subtitleTextScale = prefs[Keys.SUB_SCALE] ?: 1.0f,
                subtitleBackdropOpacity = prefs[Keys.SUB_BACKDROP] ?: 0.58f,
                dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MINUTES] ?: 60,

                defaultCatalogSort = enumOrDefault(prefs[Keys.DEFAULT_CATALOG_SORT], SortOption.RECENT),
                scanMediaStoreVideos = prefs[Keys.SCAN_MEDIASTORE_VIDEOS] ?: true,
                minVideoDurationSeconds = prefs[Keys.MIN_VIDEO_DURATION_SEC] ?: 0,
                autoScanOnLaunch = prefs[Keys.AUTO_SCAN_ON_LAUNCH] ?: true,

                geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
                geminiModelId = prefs[Keys.GEMINI_MODEL_ID]?.takeIf { it.isNotBlank() }
                    ?: GeminiFreeModel.FLASH_LITE_35.modelId,
                aiMetadataMode = enumOrDefault(prefs[Keys.AI_METADATA_MODE], AiMetadataMode.AUTO_SMART),
                enableVisualFrameFallback = prefs[Keys.VISUAL_FRAME_FALLBACK] ?: true,
                enableAniListSource = prefs[Keys.SOURCE_ANILIST] ?: true,
                enableJikanSource = prefs[Keys.SOURCE_JIKAN] ?: true,
                enableTvMazeSource = prefs[Keys.SOURCE_TVMAZE] ?: true,
                enableOpenMovieSource = prefs[Keys.SOURCE_OPEN_MOVIE] ?: true,
                enableWikipediaEsSource = prefs[Keys.SOURCE_WIKIPEDIA_ES] ?: true,
                metadataLanguagePreference = enumOrDefault(
                    prefs[Keys.METADATA_LANGUAGE_PREF],
                    MetadataLanguagePreference.SPANISH_FIRST,
                ),
                metadataMinConfidence = (prefs[Keys.METADATA_MIN_CONFIDENCE] ?: 0.70f).coerceIn(0.45f, 0.90f),
                metadataNetworkProfile = enumOrDefault(
                    prefs[Keys.METADATA_NETWORK_PROFILE],
                    MetadataNetworkProfile.BALANCED,
                ),
                maxAiCallsPerBatch = (prefs[Keys.MAX_AI_CALLS_PER_BATCH] ?: 15).coerceIn(0, 100),
                protectEditedMetadata = prefs[Keys.PROTECT_EDITED_METADATA] ?: true,
                syncNfoSidecarFiles = prefs[Keys.SYNC_NFO_SIDECAR] ?: true,
                autoIdentifyOnScan = prefs[Keys.AUTO_IDENTIFY_ON_SCAN] ?: false,
            )
        }

    val resolvedSettings: Flow<ResolvedPlayerSettings> = settings.map { SettingsPolicyResolver.resolve(it) }

    suspend fun updateBackdropMode(mode: AppBackdropMode) {
        context.lumaPrefsDataStore.edit { it[Keys.BACKDROP_MODE] = mode.name }
    }

    suspend fun updateAccentPreset(preset: GlobalAccentPreset) {
        context.lumaPrefsDataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun updateGlassBlurIntensity(intensity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.GLASS_BLUR] = intensity.coerceIn(0.3f, 1.4f) }
    }

    suspend fun updateGlassCardOpacity(opacity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.GLASS_CARD_OPACITY] = opacity.coerceIn(0.25f, 0.90f) }
    }

    suspend fun updateGlassBorderOpacity(opacity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.GLASS_BORDER_OPACITY] = opacity.coerceIn(0f, 0.45f) }
    }

    suspend fun updateFontPreset(preset: AppFontPreset) {
        context.lumaPrefsDataStore.edit { it[Keys.FONT_PRESET] = preset.name }
    }

    suspend fun updateUiTextScale(scale: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.UI_TEXT_SCALE] = scale.coerceIn(0.85f, 1.20f) }
    }

    suspend fun updateMotionProfile(profile: MotionProfile) {
        context.lumaPrefsDataStore.edit { it[Keys.MOTION_PROFILE] = profile.name }
    }

    suspend fun updateTransitionStyle(style: TransitionStyle) {
        context.lumaPrefsDataStore.edit { it[Keys.TRANSITION_STYLE] = style.name }
    }

    suspend fun updateAnimationCurve(curve: AnimationCurvePreset) {
        context.lumaPrefsDataStore.edit { it[Keys.ANIMATION_CURVE] = curve.name }
    }

    suspend fun updateAnimationSpeedScale(scale: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.ANIMATION_SPEED_SCALE] = scale.coerceIn(0.5f, 1.6f) }
    }

    suspend fun updateHeroBannerStyle(style: HeroBannerStyle) {
        context.lumaPrefsDataStore.edit { it[Keys.HERO_BANNER_STYLE] = style.name }
    }

    suspend fun updateBottomBarStyle(style: BottomBarStyle) {
        context.lumaPrefsDataStore.edit { it[Keys.BOTTOM_BAR_STYLE] = style.name }
    }

    suspend fun updateCardDensity(density: CardDensityMode) {
        context.lumaPrefsDataStore.edit { it[Keys.CARD_DENSITY] = density.name }
    }

    suspend fun updateShowGlassSpecularHighlight(show: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SHOW_SPECULAR_HIGHLIGHT] = show }
    }

    suspend fun updateAmbientGlowIntensity(intensity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.AMBIENT_GLOW_INTENSITY] = intensity.coerceIn(0.15f, 1.4f) }
    }

    suspend fun applyVisualThemePreset(preset: VisualThemePreset) {
        context.lumaPrefsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_VISUAL_PRESET] = preset.name
            prefs[Keys.GLASS_CARD_OPACITY] = preset.cardOpacity
            prefs[Keys.GLASS_BLUR] = preset.blurIntensity
            prefs[Keys.GLASS_BORDER_OPACITY] = preset.borderOpacity
            prefs[Keys.SHOW_SPECULAR_HIGHLIGHT] = preset.specularHighlight
            prefs[Keys.AMBIENT_GLOW_INTENSITY] = preset.ambientGlow
            prefs[Keys.TRANSITION_STYLE] = preset.transitionStyle.name
            prefs[Keys.ANIMATION_CURVE] = preset.animationCurve.name
            prefs[Keys.FONT_PRESET] = preset.fontPreset.name
            prefs[Keys.POSTER_RADIUS] = preset.posterCornerRadiusDp
            prefs[Keys.CARD_DENSITY] = preset.cardDensity.name
            prefs[Keys.HERO_BANNER_STYLE] = preset.heroBannerStyle.name
            prefs[Keys.BOTTOM_BAR_STYLE] = preset.bottomBarStyle.name
        }
    }

    suspend fun updateGridColumnOverride(columns: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.GRID_COLUMNS] = columns.coerceIn(0, 4) }
    }

    suspend fun updatePosterCornerRadiusDp(radiusDp: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.POSTER_RADIUS] = radiusDp.coerceIn(8, 28) }
    }

    suspend fun updateShowPosterProgressBars(show: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SHOW_PROGRESS_BARS] = show }
    }

    suspend fun updateShowPosterBadges(show: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SHOW_POSTER_BADGES] = show }
    }

    suspend fun updateResourcePowerMode(mode: ResourcePowerMode) {
        context.lumaPrefsDataStore.edit { it[Keys.RESOURCE_POWER_MODE] = mode.name }
    }

    suspend fun updateDecoderPreference(preference: DecoderPreference) {
        context.lumaPrefsDataStore.edit { it[Keys.DECODER_PREF] = preference.name }
    }

    suspend fun updateSoftwareDecoderFallback(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOFTWARE_DECODER_FALLBACK] = enabled }
    }

    suspend fun updateBufferProfile(profile: BufferProfile) {
        context.lumaPrefsDataStore.edit { it[Keys.BUFFER_PROFILE] = profile.name }
    }

    suspend fun updateRefreshRatePolicy(policy: RefreshRatePolicy) {
        context.lumaPrefsDataStore.edit { it[Keys.REFRESH_RATE_POLICY] = policy.name }
    }

    suspend fun updateFrameRateMatchMode(mode: FrameRateMatchMode) {
        context.lumaPrefsDataStore.edit { it[Keys.FRAME_RATE_MATCH] = mode.name }
    }

    suspend fun updateSeekPrecisionMode(mode: SeekPrecisionMode) {
        context.lumaPrefsDataStore.edit { it[Keys.SEEK_PRECISION_MODE] = mode.name }
    }

    suspend fun updateVideoTunneling(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.VIDEO_TUNNELING] = enabled }
    }

    suspend fun updateAudioOffload(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUDIO_OFFLOAD] = enabled }
    }

    suspend fun updateThumbnailQualityMode(mode: ThumbnailQualityMode) {
        context.lumaPrefsDataStore.edit { it[Keys.THUMBNAIL_QUALITY_MODE] = mode.name }
    }

    suspend fun updateMaxThumbnailCacheMb(limitMb: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.MAX_THUMBNAIL_CACHE_MB] = limitMb.coerceAtLeast(0) }
    }

    suspend fun updatePauseThumbnailsDuringPlayback(paused: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.PAUSE_THUMBS_DURING_PLAYBACK] = paused }
    }

    suspend fun updateSeekStepSeconds(seconds: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.SEEK_STEP] = seconds.coerceIn(5, 60) }
    }

    suspend fun updateDoubleTapSeek(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.DOUBLE_TAP_SEEK] = enabled }
    }

    suspend fun updateCenterDoubleTapPlayPause(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.CENTER_DOUBLE_TAP_PLAY_PAUSE] = enabled }
    }

    suspend fun updateHoldSpeedGesture(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.HOLD_SPEED_GESTURE] = enabled }
    }

    suspend fun updateHoldSpeedMultiplier(multiplier: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.HOLD_SPEED_MULTIPLIER] = multiplier.coerceIn(1.5f, 2.5f) }
    }

    suspend fun updatePinchToZoom(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.PINCH_TO_ZOOM] = enabled }
    }

    suspend fun updateBrightnessGesture(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.GESTURE_BRIGHTNESS] = enabled }
    }

    suspend fun updateVolumeGesture(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.GESTURE_VOLUME] = enabled }
    }

    suspend fun updateSeekDragGesture(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.GESTURE_SEEK_DRAG] = enabled }
    }

    suspend fun updateSeekGestureSensitivity(sensitivity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.SEEK_SENSITIVITY] = sensitivity.coerceIn(0.5f, 2.0f) }
    }

    suspend fun updateGestureEdgeGuard(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.GESTURE_EDGE_GUARD] = enabled }
    }

    suspend fun updatePlayerHaptics(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.PLAYER_HAPTICS] = enabled }
    }

    suspend fun updateHudAutoHideMs(ms: Long) {
        context.lumaPrefsDataStore.edit { it[Keys.HUD_AUTO_HIDE_MS] = ms.coerceIn(1500L, 8000L) }
    }

    suspend fun updateOrientationMode(mode: PlayerOrientationMode) {
        context.lumaPrefsDataStore.edit { it[Keys.ORIENTATION_MODE] = mode.name }
    }

    suspend fun updateResumePolicy(policy: ResumePolicy) {
        context.lumaPrefsDataStore.edit { it[Keys.RESUME_POLICY] = policy.name }
    }

    suspend fun updateDefaultAspectMode(mode: VideoAspectMode) {
        context.lumaPrefsDataStore.edit { it[Keys.DEFAULT_ASPECT_MODE] = mode.name }
    }

    suspend fun updateRememberLastBrightness(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.REMEMBER_LAST_BRIGHTNESS] = enabled }
    }

    suspend fun updateSavedPlayerBrightness(level: Float) {
        val sanitized = if (level < 0f) -1f else level.coerceIn(0.02f, 1.0f)
        context.lumaPrefsDataStore.edit { it[Keys.SAVED_PLAYER_BRIGHTNESS] = sanitized }
    }

    suspend fun updateRequireLongPressToUnlock(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.REQUIRE_LONG_PRESS_UNLOCK] = enabled }
    }

    suspend fun updateAutoHideLockPill(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUTO_HIDE_LOCK_PILL] = enabled }
    }

    suspend fun updateUseGlobalAccentInPlayer(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.USE_GLOBAL_ACCENT_PLAYER] = enabled }
    }

    suspend fun updateAutoPlayNextEpisode(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUTO_PLAY_NEXT_EPISODE] = enabled }
    }

    suspend fun updateRememberSpeedPerVideo(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.REMEMBER_SPEED_PER_VIDEO] = enabled }
    }

    suspend fun updateAutoEnterPipOnLeave(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUTO_ENTER_PIP_ON_LEAVE] = enabled }
    }

    suspend fun updateDefaultSpeed(speed: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 3.0f) }
    }

    suspend fun updateSubtitleScale(scale: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.SUB_SCALE] = scale.coerceIn(0.75f, 1.6f) }
    }

    suspend fun updateSubtitleBackdropOpacity(opacity: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.SUB_BACKDROP] = opacity.coerceIn(0f, 0.9f) }
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.DAILY_GOAL_MINUTES] = minutes.coerceIn(15, 480) }
    }

    suspend fun updateDefaultCatalogSort(sort: SortOption) {
        context.lumaPrefsDataStore.edit { it[Keys.DEFAULT_CATALOG_SORT] = sort.name }
    }

    suspend fun updateScanMediaStoreVideos(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SCAN_MEDIASTORE_VIDEOS] = enabled }
    }

    suspend fun updateMinVideoDurationSeconds(seconds: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.MIN_VIDEO_DURATION_SEC] = seconds.coerceIn(0, 300) }
    }

    suspend fun updateAutoScanOnLaunch(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUTO_SCAN_ON_LAUNCH] = enabled }
    }

    suspend fun updateGeminiApiKey(apiKey: String) {
        context.lumaPrefsDataStore.edit { it[Keys.GEMINI_API_KEY] = apiKey.trim() }
    }

    suspend fun updateGeminiModelId(modelId: String) {
        val cleaned = modelId.trim().ifBlank { GeminiFreeModel.FLASH_LITE_35.modelId }
        context.lumaPrefsDataStore.edit { it[Keys.GEMINI_MODEL_ID] = cleaned }
    }

    suspend fun updateAiMetadataMode(mode: AiMetadataMode) {
        context.lumaPrefsDataStore.edit { it[Keys.AI_METADATA_MODE] = mode.name }
    }

    suspend fun updateVisualFrameFallback(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.VISUAL_FRAME_FALLBACK] = enabled }
    }

    suspend fun updateAniListSource(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOURCE_ANILIST] = enabled }
    }

    suspend fun updateJikanSource(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOURCE_JIKAN] = enabled }
    }

    suspend fun updateTvMazeSource(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOURCE_TVMAZE] = enabled }
    }

    suspend fun updateOpenMovieSource(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOURCE_OPEN_MOVIE] = enabled }
    }

    suspend fun updateWikipediaEsSource(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SOURCE_WIKIPEDIA_ES] = enabled }
    }

    suspend fun updateMetadataLanguagePreference(pref: MetadataLanguagePreference) {
        context.lumaPrefsDataStore.edit { it[Keys.METADATA_LANGUAGE_PREF] = pref.name }
    }

    suspend fun updateMetadataMinConfidence(confidence: Float) {
        context.lumaPrefsDataStore.edit { it[Keys.METADATA_MIN_CONFIDENCE] = confidence.coerceIn(0.45f, 0.90f) }
    }

    suspend fun updateMetadataNetworkProfile(profile: MetadataNetworkProfile) {
        context.lumaPrefsDataStore.edit { it[Keys.METADATA_NETWORK_PROFILE] = profile.name }
    }

    suspend fun updateMaxAiCallsPerBatch(maxCalls: Int) {
        context.lumaPrefsDataStore.edit { it[Keys.MAX_AI_CALLS_PER_BATCH] = maxCalls.coerceIn(0, 100) }
    }

    suspend fun updateProtectEditedMetadata(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.PROTECT_EDITED_METADATA] = enabled }
    }

    suspend fun updateSyncNfoSidecarFiles(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.SYNC_NFO_SIDECAR] = enabled }
    }

    suspend fun updateAutoIdentifyOnScan(enabled: Boolean) {
        context.lumaPrefsDataStore.edit { it[Keys.AUTO_IDENTIFY_ON_SCAN] = enabled }
    }

    suspend fun resetAppearanceToDefaults() {
        context.lumaPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.BACKDROP_MODE)
            prefs.remove(Keys.ACCENT_PRESET)
            prefs.remove(Keys.GLASS_BLUR)
            prefs.remove(Keys.GLASS_CARD_OPACITY)
            prefs.remove(Keys.GLASS_BORDER_OPACITY)
            prefs.remove(Keys.FONT_PRESET)
            prefs.remove(Keys.UI_TEXT_SCALE)
            prefs.remove(Keys.MOTION_PROFILE)
            prefs.remove(Keys.TRANSITION_STYLE)
            prefs.remove(Keys.ANIMATION_CURVE)
            prefs.remove(Keys.ANIMATION_SPEED_SCALE)
            prefs.remove(Keys.HERO_BANNER_STYLE)
            prefs.remove(Keys.BOTTOM_BAR_STYLE)
            prefs.remove(Keys.CARD_DENSITY)
            prefs.remove(Keys.ACTIVE_VISUAL_PRESET)
            prefs.remove(Keys.SHOW_SPECULAR_HIGHLIGHT)
            prefs.remove(Keys.AMBIENT_GLOW_INTENSITY)
            prefs.remove(Keys.GRID_COLUMNS)
            prefs.remove(Keys.POSTER_RADIUS)
            prefs.remove(Keys.SHOW_PROGRESS_BARS)
            prefs.remove(Keys.SHOW_POSTER_BADGES)
        }
    }

    suspend fun resetToDefaults() {
        context.lumaPrefsDataStore.edit { it.clear() }
    }

    private fun inferVisualPreset(
        cardOpacity: Float,
        blurIntensity: Float,
        specular: Boolean,
    ): VisualThemePreset {
        return VisualThemePreset.entries.firstOrNull { preset ->
            kotlin.math.abs(cardOpacity - preset.cardOpacity) < 0.04f &&
                kotlin.math.abs(blurIntensity - preset.blurIntensity) < 0.08f &&
                specular == preset.specularHighlight
        } ?: VisualThemePreset.CRYSTAL_LIQUID
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
    }
}
