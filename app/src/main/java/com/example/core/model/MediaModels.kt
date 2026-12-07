package com.example.core.model

import com.example.core.util.MediaClassifier

enum class LibraryTab {
    HOME,
    PLUGINS,
    SERIES,
    STATS,
    SETTINGS,
}

enum class MediaCategory(val label: String) {
    ALL("Todo"),
    MOVIES("Películas"),
    SERIES("Series"),
    ANIME("Anime"),
}

enum class SortOption(val label: String) {
    RECENT("Recientes"),
    TITLE("Nombre"),
    DURATION("Duración"),
    SIZE("Tamaño"),
}

enum class VideoAspectMode(val label: String) {
    FIT("Ajustar"),
    FILL("Rellenar"),
    ZOOM("Zoom"),
    RATIO_16_9("16:9"),
    RATIO_21_9("21:9"),
}

enum class DecoderPreference(val label: String) {
    AUTO_HARDWARE_FIRST("Automático (Hardware + FFmpeg)"),
    FFMPEG_PREFER("Software FFmpeg"),
    HARDWARE_ONLY("Solo Hardware"),
}

data class LinkedFolder(
    val treeUri: String,
    val displayName: String,
    val lastScannedAt: Long,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val isAccessible: Boolean,
)

enum class MetadataSource(val label: String) {
    LOCAL("Local"),
    NFO("Archivo NFO"),
    ANILIST("AniList"),
    JIKAN("Jikan MAL"),
    TVMAZE("TVMaze"),
    OPEN_MOVIE("iTunes ES"),
    WIKIPEDIA_ES("Wikipedia ES"),
    GEMINI_TEXT("Gemini Texto"),
    GEMINI_VISION("Gemini Visión"),
    MANUAL("Manual"),
}

enum class MetadataLanguagePreference(val label: String, val subtitle: String) {
    SPANISH_FIRST("Español prioritario", "Prioriza sinopsis, títulos y géneros en español"),
    SMART_BILINGUAL("Mixto inteligente", "Ficha en español usando respaldo original en catálogos técnicos"),
    ORIGINAL_FIRST("Original / Inglés", "Conserva títulos romaji o en inglés y descripciones originales"),
}

enum class MetadataNetworkProfile(
    val label: String,
    val subtitle: String,
    val connectTimeoutSec: Int,
    val readTimeoutSec: Int,
    val maxRetries: Int,
    val rateLimitCooldownSec: Int,
) {
    FAST("Rápido", "Timeout 8s • 1 reintento • Enfriamiento 25s", 8, 8, 1, 25),
    BALANCED("Estándar", "Timeout 14s • 2 reintentos + backoff • Enfriamiento 45s", 10, 14, 2, 45),
    RESILIENT("Resiliente", "Timeout 22s • 3 reintentos + protección 429 • Enfriamiento 90s", 14, 22, 3, 90),
}

enum class AiMetadataMode(val label: String, val subtitle: String) {
    AUTO_SMART("Automático inteligente", "Solo usa Gemini si fallan heurística y bases gratis"),
    ON_DEMAND_ONLY("Solo bajo demanda", "Ahorra al máximo tu cuota gratuita diaria"),
    OFFLINE_ONLY("Solo offline", "Sin consultas a internet ni IA"),
}

enum class GeminiFreeModel(val modelId: String, val label: String) {
    FLASH_LITE_35("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Máx. cuota gratis)"),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash"),
    HYDROGEN_4("gemini-4-hydrogen", "Gemini 4 Hydrogen"),
}

data class VideoItem(
    val uri: String,
    val folderUri: String,
    val folderName: String,
    val title: String,
    val fileName: String,
    val containerFormat: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val accentColorArgb: Long,
    val sidecarSubtitleUri: String?,
    val sidecarSubtitleMime: String?,
    val lastPositionMs: Long,
    val lastPlayedAt: Long,
    val dateAddedMs: Long,
    val isPinnedDirectPick: Boolean,
    val detectedCategory: MediaCategory? = null,
    val synopsis: String? = null,
    val studioOrAuthor: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val releaseYear: Int? = null,
    val genres: String? = null,
    val posterRemoteUrl: String? = null,
    val metadataSource: MetadataSource = MetadataSource.LOCAL,
    val identificationConfidence: Float = 0f,
    val isMetadataLocked: Boolean = false,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val inferredCategory: MediaCategory
        get() = detectedCategory ?: MediaClassifier.classify(
            title = title,
            fileName = fileName,
            folderName = folderName,
            durationMs = durationMs,
            sidecarSubtitleMime = sidecarSubtitleMime,
            sidecarSubtitleUri = sidecarSubtitleUri,
        )

    val resolutionLabel: String
        get() = when {
            width >= 3800 || height >= 2100 -> "4K"
            width >= 2500 || height >= 1400 -> "2K"
            width >= 1900 || height >= 1060 -> "1080p"
            width >= 1260 || height >= 700 -> "720p"
            width > 0 && height > 0 -> "${height}p"
            else -> containerFormat.uppercase()
        }
}

data class SeriesGroup(
    val groupKey: String,
    val displayTitle: String,
    val episodes: List<VideoItem>,
    val coverThumbnailPath: String?,
    val coverPosterRemoteUrl: String? = null,
    val accentColorArgb: Long,
    val totalDurationMs: Long,
    val overallProgress: Float,
)

data class CatalogTitle(
    val groupKey: String,
    val displayTitle: String,
    val category: MediaCategory,
    val episodes: List<VideoItem>,
    val synopsis: String? = null,
    val studioOrAuthor: String? = null,
    val genres: String? = null,
    val releaseYear: Int? = null,
    val coverThumbnailPath: String? = null,
    val coverPosterRemoteUrl: String? = null,
    val accentColorArgb: Long,
    val totalDurationMs: Long,
    val overallProgress: Float,
    val lastActivityMs: Long,
) {
    val isEpisodic: Boolean
        get() = episodes.size > 1 || category == MediaCategory.SERIES || category == MediaCategory.ANIME

    val primaryPlayableVideo: VideoItem
        get() = episodes
            .filter { it.lastPlayedAt > 0L && it.progressFraction < 0.96f }
            .maxByOrNull { it.lastPlayedAt }
            ?: episodes.firstOrNull { it.progressFraction < 0.96f }
            ?: episodes.first()
}

data class ContinueWatchingEntry(
    val catalogTitle: CatalogTitle,
    val activeVideo: VideoItem,
)

data class VideoMetadataDraft(
    val videoUri: String,
    val title: String,
    val category: MediaCategory,
    val synopsis: String = "",
    val studioOrAuthor: String = "",
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val releaseYear: Int? = null,
    val genres: String = "",
    val posterRemoteUrl: String? = null,
    val customFileName: String = "",
    val source: MetadataSource = MetadataSource.LOCAL,
    val confidence: Float = 0f,
    val lockManualEdits: Boolean = true,
)

sealed interface MetadataLookupState {
    data object Idle : MetadataLookupState
    data class Resolving(val stage: String) : MetadataLookupState
    data class PreviewReady(val candidate: VideoMetadataDraft, val note: String) : MetadataLookupState
    data class Error(val message: String) : MetadataLookupState
}

enum class StatsPeriod(val label: String, val daysCount: Int?) {
    TODAY("Hoy", 1),
    WEEK("7D", 7),
    MONTH("30D", 30),
    ALL_TIME("Todo", null),
}

enum class TimeOfDaySlot(val label: String, val rangeLabel: String) {
    MORNING("Mañana", "06–12h"),
    AFTERNOON("Tarde", "12–18h"),
    NIGHT("Noche", "18–00h"),
    LATE_NIGHT("Madrugada", "00–06h"),
}

data class LiveWatchSession(
    val videoUri: String,
    val title: String,
    val category: MediaCategory,
    val speed: Float,
    val sessionWatchedMs: Long,
    val isActivelyPlaying: Boolean,
    val updatedAtMs: Long,
)

data class DailyWatchStat(
    val key: String,
    val dayLabel: String,
    val moviesMs: Long = 0L,
    val seriesMs: Long = 0L,
    val animeMs: Long = 0L,
) {
    val totalMs: Long get() = moviesMs + seriesMs + animeMs
}

data class TimeSlotStat(
    val slot: TimeOfDaySlot,
    val watchedMs: Long,
)

data class TitleWatchStat(
    val videoUri: String,
    val title: String,
    val category: MediaCategory,
    val watchedMs: Long,
    val progressFraction: Float,
    val isCompleted: Boolean,
)

data class WatchStatistics(
    val period: StatsPeriod = StatsPeriod.WEEK,
    val totalWatchTimeMs: Long = 0L,
    val todayWatchTimeMs: Long = 0L,
    val dailyGoalMinutes: Int = 60,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val moviesWatchTimeMs: Long = 0L,
    val seriesWatchTimeMs: Long = 0L,
    val animeWatchTimeMs: Long = 0L,
    val moviesCompletedCount: Int = 0,
    val seriesCompletedCount: Int = 0,
    val animeCompletedCount: Int = 0,
    val completedTitlesCount: Int = 0,
    val watchedTitlesCount: Int = 0,
    val totalLibraryTitlesCount: Int = 0,
    val totalLibraryDurationMs: Long = 0L,
    val weightedAverageSpeed: Float = 1.0f,
    val dailyBreakdown: List<DailyWatchStat> = emptyList(),
    val timeOfDayBreakdown: List<TimeSlotStat> = emptyList(),
    val peakTimeSlot: TimeOfDaySlot? = null,
    val topTitles: List<TitleWatchStat> = emptyList(),
    val liveSession: LiveWatchSession? = null,
)

data class AudioTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val codec: String,
    val channels: Int,
    val isSelected: Boolean,
)

data class SubtitleTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val format: String,
    val isSelected: Boolean,
    val isExternal: Boolean = false,
)

enum class AppBackdropMode(val label: String, val isLight: Boolean = false) {
    DYNAMIC_OBSIDIAN("Obsidiana Dinámica", false),
    AMOLED_PURE("AMOLED Puro", false),
    DEEP_SLATE("Pizarra Profunda", false),
    PEARL_LIGHT("Claro Cristal", true),
}

enum class GlobalAccentPreset(
    val label: String,
    val moodSubtitle: String,
) {
    GLACIAL_CYAN("Cian Glacial", "Frío ártico y vidrio limpio"),
    NETFLIX_CRIMSON("Rojo Cine", "Proyector clásico de alto impacto"),
    ELECTRIC_VIOLET("Violeta", "Atmósfera synthwave profunda"),
    EMERALD_PULSE("Esmeralda", "Bio-luminiscencia equilibrada"),
    AMBER_GOLD("Ámbar", "Calidez analógica de 35 mm"),
    SAKURA_NEON("Sakura Neón", "Estética anime nocturna vibrante"),
    COBALT_BLUE("Azul Cobalto", "Precisión nocturna de estudio"),
    ABYSSAL_TEAL("Turquesa", "Brillo oceánico de alto contraste"),
    TITANIUM_SILVER("Plata Titanio", "Monocromo de aluminio pulido"),
    DYNAMIC_POSTER("Dinámico", "Extraído de tu título activo"),
}

enum class AppFontPreset(val label: String) {
    SPACE_JAKARTA("Space + Jakarta"),
    OUTFIT("Outfit"),
    INTER("Inter"),
    JETBRAINS_MONO("JetBrains Mono"),
}

enum class MotionProfile(val label: String) {
    FLUID_120HZ("120 Hz Fluido"),
    REDUCED("Reducido"),
    INSTANT("Instantáneo"),
}

enum class TransitionStyle(val label: String, val subtitle: String) {
    CINEMA_SPRING("Resorte Cinema", "Profundidad orgánica y rebote suave"),
    SILK_SLIDE("Deslizamiento Sedoso", "Desplazamiento lateral limpio sin rebote"),
    CROSSFADE_PURE("Fundido Puro", "Disolvencia cinematográfica minimalista"),
    IRIS_SCALE("Escala Iris", "Apertura con zoom sutil y enfoque"),
}

enum class AnimationCurvePreset(val label: String, val subtitle: String) {
    SPRING_ORGANIC("Resorte Orgánico", "Física elástica fluida a 120 Hz"),
    EASE_CINEMATIC("Curva Cinematográfica", "Aceleración y frenado progresivo"),
    SNAPPY_LINEAR("Directo Ágil", "Respuesta rápida de baja inercia"),
}

enum class VisualThemePreset(
    val label: String,
    val subtitle: String,
    val cardOpacity: Float,
    val blurIntensity: Float,
    val borderOpacity: Float,
    val specularHighlight: Boolean,
    val ambientGlow: Float,
    val transitionStyle: TransitionStyle,
    val animationCurve: AnimationCurvePreset,
    val fontPreset: AppFontPreset,
    val posterCornerRadiusDp: Int,
    val cardDensity: CardDensityMode,
    val heroBannerStyle: HeroBannerStyle,
    val bottomBarStyle: BottomBarStyle,
) {
    CRYSTAL_LIQUID(
        label = "Cristal Líquido",
        subtitle = "Reflejos vivos y fluidez 120 Hz",
        cardOpacity = 0.60f,
        blurIntensity = 1.0f,
        borderOpacity = 0.22f,
        specularHighlight = true,
        ambientGlow = 1.0f,
        transitionStyle = TransitionStyle.CINEMA_SPRING,
        animationCurve = AnimationCurvePreset.SPRING_ORGANIC,
        fontPreset = AppFontPreset.SPACE_JAKARTA,
        posterCornerRadiusDp = 20,
        cardDensity = CardDensityMode.BALANCED,
        heroBannerStyle = HeroBannerStyle.IMMERSIVE,
        bottomBarStyle = BottomBarStyle.FLOATING_PILL,
    ),
    CINEMA_NOIR(
        label = "Cine Noir",
        subtitle = "Contraste editorial y corte afilado",
        cardOpacity = 0.80f,
        blurIntensity = 0.75f,
        borderOpacity = 0.12f,
        specularHighlight = false,
        ambientGlow = 0.62f,
        transitionStyle = TransitionStyle.CROSSFADE_PURE,
        animationCurve = AnimationCurvePreset.EASE_CINEMATIC,
        fontPreset = AppFontPreset.OUTFIT,
        posterCornerRadiusDp = 12,
        cardDensity = CardDensityMode.COMFORT,
        heroBannerStyle = HeroBannerStyle.IMMERSIVE,
        bottomBarStyle = BottomBarStyle.DOCKED_BAR,
    ),
    FROST_MINIMAL(
        label = "Minimal Mate",
        subtitle = "Superficies satinadas y foco limpio",
        cardOpacity = 0.84f,
        blurIntensity = 0.42f,
        borderOpacity = 0.08f,
        specularHighlight = false,
        ambientGlow = 0.28f,
        transitionStyle = TransitionStyle.SILK_SLIDE,
        animationCurve = AnimationCurvePreset.SNAPPY_LINEAR,
        fontPreset = AppFontPreset.INTER,
        posterCornerRadiusDp = 14,
        cardDensity = CardDensityMode.BALANCED,
        heroBannerStyle = HeroBannerStyle.COMPACT,
        bottomBarStyle = BottomBarStyle.FLOATING_PILL,
    ),
    NEON_GLOW(
        label = "Neón Atmosférico",
        subtitle = "Halo cromático máximo y vidrio puro",
        cardOpacity = 0.46f,
        blurIntensity = 1.35f,
        borderOpacity = 0.38f,
        specularHighlight = true,
        ambientGlow = 1.35f,
        transitionStyle = TransitionStyle.IRIS_SCALE,
        animationCurve = AnimationCurvePreset.SPRING_ORGANIC,
        fontPreset = AppFontPreset.SPACE_JAKARTA,
        posterCornerRadiusDp = 24,
        cardDensity = CardDensityMode.BALANCED,
        heroBannerStyle = HeroBannerStyle.IMMERSIVE,
        bottomBarStyle = BottomBarStyle.FLOATING_PILL,
    ),
    STUDIO_TERMINAL(
        label = "Estudio Técnico",
        subtitle = "Precisión monoespaciada y rejilla densa",
        cardOpacity = 0.74f,
        blurIntensity = 0.55f,
        borderOpacity = 0.20f,
        specularHighlight = false,
        ambientGlow = 0.45f,
        transitionStyle = TransitionStyle.SILK_SLIDE,
        animationCurve = AnimationCurvePreset.SNAPPY_LINEAR,
        fontPreset = AppFontPreset.JETBRAINS_MONO,
        posterCornerRadiusDp = 10,
        cardDensity = CardDensityMode.COMPACT,
        heroBannerStyle = HeroBannerStyle.COMPACT,
        bottomBarStyle = BottomBarStyle.DOCKED_BAR,
    ),
    ZEN_GALLERY(
        label = "Edición Zen",
        subtitle = "Sin portada superior y lectura ligera",
        cardOpacity = 0.54f,
        blurIntensity = 0.85f,
        borderOpacity = 0.16f,
        specularHighlight = true,
        ambientGlow = 0.50f,
        transitionStyle = TransitionStyle.CROSSFADE_PURE,
        animationCurve = AnimationCurvePreset.EASE_CINEMATIC,
        fontPreset = AppFontPreset.OUTFIT,
        posterCornerRadiusDp = 26,
        cardDensity = CardDensityMode.COMFORT,
        heroBannerStyle = HeroBannerStyle.HIDDEN,
        bottomBarStyle = BottomBarStyle.FLOATING_PILL,
    ),
}

enum class HeroBannerStyle(val label: String) {
    IMMERSIVE("Inmersivo"),
    COMPACT("Compacto"),
    HIDDEN("Oculto"),
}

enum class BottomBarStyle(val label: String) {
    FLOATING_PILL("Cápsula Flotante"),
    DOCKED_BAR("Barra Acoplada"),
}

enum class CardDensityMode(
    val label: String,
    val gridSpacingDp: Int,
) {
    COMPACT("Compacta", 8),
    BALANCED("Equilibrada", 12),
    COMFORT("Amplia", 16),
}

enum class ResourcePowerMode(
    val label: String,
    val subtitle: String,
    val maxThumbnailPermits: Int,
) {
    HIGH_PERFORMANCE("Alto Rendimiento", "Máxima fluidez 120 Hz, shaders GPU plenos, 4 hilos y búfer prioritario", 4),
    BALANCED("Equilibrado", "Balance óptimo entre fluidez 120 Hz, RAM y consumo energético", 2),
    BATTERY_SAVER("Ahorro de Batería", "Fuerza 60 Hz, atenúa GPU, limita búfer 4K, pausa extracción y usa 1 hilo", 1),
}

enum class ThumbnailQualityMode(
    val label: String,
    val maxWidthPx: Int,
    val jpegQuality: Int,
) {
    ECO_480P("Eco 480p", 480, 76),
    STANDARD_720P("Estándar 720p", 720, 84),
    HIGH_960P("Alta 960p", 960, 90),
    ULTRA_1440P("Ultra 1440p", 1440, 92),
}

enum class BufferProfile(
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val startPlayMs: Int,
    val rebufferMs: Int,
    val prioritizeTimeOverSize: Boolean,
    val estimatedRamLabel: String,
) {
    LOW_RAM("Bajo consumo RAM", 6_000, 16_000, 1_000, 2_000, false, "~60 MB"),
    BALANCED("Equilibrado", 15_000, 45_000, 1_800, 3_500, false, "~130 MB"),
    CINEMA_4K("Cine 4K Máximo", 30_000, 90_000, 2_500, 5_000, true, "~280 MB"),
}

enum class RefreshRatePolicy(val label: String) {
    MAX_120HZ("Máximo 120 Hz"),
    BATTERY_60HZ("Ahorro 60 Hz"),
    SYSTEM_AUTO("Nativo"),
}

enum class SeekPrecisionMode(val label: String, val subtitle: String) {
    FAST_KEYFRAME("Cuadro clave rápido", "Búsqueda instantánea al keyframe más cercano (mínimo pico CPU en 4K/AV1)"),
    EXACT_FRAME("Precisión exacta", "Posición exacta cuadro a cuadro (mayor uso de CPU al arrastrar)"),
}

enum class FrameRateMatchMode(val label: String, val subtitle: String) {
    OFF("Fijo según perfil", "Conserva la frecuencia de pantalla seleccionada sin cambios al reproducir"),
    SEAMLESS_ONLY("Adaptativo fluido", "Ajusta los Hz al flujo del video (24/60 fps) sin parpadeo en paneles LTPO"),
}

enum class PlayerOrientationMode(val label: String) {
    AUTO_BY_VIDEO("Según video"),
    AUTO_SENSOR("Sensor"),
    LANDSCAPE_LOCK("Horizontal"),
    PORTRAIT_LOCK("Vertical"),
}

enum class ResumePolicy(val label: String) {
    CONTINUE_WHERE_LEFT("Continuar"),
    ALWAYS_START("Desde el inicio"),
}

data class SystemDiagnosticsReport(
    val checkedAtMs: Long = 0L,
    val totalFolders: Int = 0,
    val accessibleFolders: Int = 0,
    val writableFolders: Int = 0,
    val revokedFolders: Int = 0,
    val hardwareVideoDecoderCount: Int = 0,
    val ffmpegExtensionReady: Boolean = true,
    val cacheFilesCount: Int = 0,
    val cacheBytes: Long = 0L,
    val orphanedCacheFilesRemoved: Int = 0,
    val summaryMessage: String = "Pulsa comprobar para auditar almacenamiento, códecs y caché.",
)

data class UserPlayerSettings(
    // Apariencia y Núcleo Visual
    val backdropMode: AppBackdropMode = AppBackdropMode.DYNAMIC_OBSIDIAN,
    val accentPreset: GlobalAccentPreset = GlobalAccentPreset.GLACIAL_CYAN,
    val glassBlurIntensity: Float = 1.0f,
    val glassCardOpacity: Float = 0.60f,
    val glassBorderOpacity: Float = 0.22f,
    val fontPreset: AppFontPreset = AppFontPreset.SPACE_JAKARTA,
    val uiTextScale: Float = 1.0f,
    val motionProfile: MotionProfile = MotionProfile.FLUID_120HZ,
    val transitionStyle: TransitionStyle = TransitionStyle.CINEMA_SPRING,
    val animationCurve: AnimationCurvePreset = AnimationCurvePreset.SPRING_ORGANIC,
    val animationSpeedScale: Float = 1.0f,
    val heroBannerStyle: HeroBannerStyle = HeroBannerStyle.IMMERSIVE,
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.FLOATING_PILL,
    val cardDensity: CardDensityMode = CardDensityMode.BALANCED,
    val activeVisualPreset: VisualThemePreset = VisualThemePreset.CRYSTAL_LIQUID,
    val showGlassSpecularHighlight: Boolean = true,
    val ambientGlowIntensity: Float = 1.0f,
    val gridColumnOverride: Int = 0, // 0 = Auto
    val posterCornerRadiusDp: Int = 20,
    val showPosterProgressBars: Boolean = true,
    val showPosterBadges: Boolean = true,

    // Motor de Video y Recursos
    val resourcePowerMode: ResourcePowerMode = ResourcePowerMode.BALANCED,
    val decoderPreference: DecoderPreference = DecoderPreference.AUTO_HARDWARE_FIRST,
    val enableSoftwareDecoderFallback: Boolean = true,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val refreshRatePolicy: RefreshRatePolicy = RefreshRatePolicy.MAX_120HZ,
    val frameRateMatchMode: FrameRateMatchMode = FrameRateMatchMode.SEAMLESS_ONLY,
    val seekPrecisionMode: SeekPrecisionMode = SeekPrecisionMode.FAST_KEYFRAME,
    val enableVideoTunneling: Boolean = false,
    val enableAudioOffload: Boolean = false,
    val thumbnailQualityMode: ThumbnailQualityMode = ThumbnailQualityMode.STANDARD_720P,
    val maxThumbnailCacheMb: Int = 250, // 0 = Ilimitado
    val pauseThumbnailsDuringPlayback: Boolean = true,

    // Comportamiento del Reproductor y Gestos
    val seekStepSeconds: Int = 10,
    val enableDoubleTapSeek: Boolean = true,
    val enableCenterDoubleTapPlayPause: Boolean = true,
    val enableHoldSpeedGesture: Boolean = true,
    val holdSpeedMultiplier: Float = 2.0f,
    val enablePinchToZoom: Boolean = true,
    val enableBrightnessGesture: Boolean = true,
    val enableVolumeGesture: Boolean = true,
    val enableSeekDragGesture: Boolean = true,
    val seekGestureSensitivity: Float = 1.0f,
    val enableGestureEdgeGuard: Boolean = true,
    val enablePlayerHaptics: Boolean = true,
    val hudAutoHideMs: Long = 3500L,
    val orientationMode: PlayerOrientationMode = PlayerOrientationMode.LANDSCAPE_LOCK,
    val resumePolicy: ResumePolicy = ResumePolicy.CONTINUE_WHERE_LEFT,
    val defaultAspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val rememberLastBrightness: Boolean = true,
    val savedPlayerBrightness: Float = -1f,
    val requireLongPressToUnlock: Boolean = true,
    val autoHideLockPill: Boolean = true,
    val useGlobalAccentInPlayer: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val rememberSpeedPerVideo: Boolean = true,
    val autoEnterPipOnLeave: Boolean = true,
    val defaultSpeed: Float = 1.0f,
    val subtitleTextScale: Float = 1.0f,
    val subtitleBackdropOpacity: Float = 0.58f,
    val dailyGoalMinutes: Int = 60,

    // Biblioteca y Carpetas
    val defaultCatalogSort: SortOption = SortOption.RECENT,
    val scanMediaStoreVideos: Boolean = true,
    val minVideoDurationSeconds: Int = 0,
    val autoScanOnLaunch: Boolean = true,

    // Motor de IA y Metadatos (API Key del usuario + Bases abiertas ES + SAF/NFO)
    val geminiApiKey: String = "",
    val geminiModelId: String = GeminiFreeModel.FLASH_LITE_35.modelId,
    val aiMetadataMode: AiMetadataMode = AiMetadataMode.AUTO_SMART,
    val enableVisualFrameFallback: Boolean = true,
    val enableAniListSource: Boolean = true,
    val enableJikanSource: Boolean = true,
    val enableTvMazeSource: Boolean = true,
    val enableOpenMovieSource: Boolean = true,
    val enableWikipediaEsSource: Boolean = true,
    val metadataLanguagePreference: MetadataLanguagePreference = MetadataLanguagePreference.SPANISH_FIRST,
    val metadataMinConfidence: Float = 0.70f,
    val metadataNetworkProfile: MetadataNetworkProfile = MetadataNetworkProfile.BALANCED,
    val maxAiCallsPerBatch: Int = 15, // 0 = Sin límite
    val protectEditedMetadata: Boolean = true,
    val syncNfoSidecarFiles: Boolean = true,
    val autoIdentifyOnScan: Boolean = false,
)
