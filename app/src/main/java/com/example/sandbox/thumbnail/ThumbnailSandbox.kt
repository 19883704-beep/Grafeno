package com.example.sandbox.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import com.example.core.model.ResourcePowerMode
import com.example.core.model.ThumbnailQualityMode
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.ui.theme.DynamicColorEngine
import com.example.ui.theme.GlacialCyan
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ExtractedMediaPreview(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val accentColorArgb: Long,
)

class ThumbnailSandbox(
    private val context: Context,
    private val supervisor: SandboxSupervisor,
    private val isPlaybackActive: () -> Boolean = { false },
) {
    private val ecoSemaphore = Semaphore(permits = ResourcePowerMode.BATTERY_SAVER.maxThumbnailPermits)
    private val balancedSemaphore = Semaphore(permits = ResourcePowerMode.BALANCED.maxThumbnailPermits)
    private val turboSemaphore = Semaphore(permits = ResourcePowerMode.HIGH_PERFORMANCE.maxThumbnailPermits)
    private val lruMutex = Mutex()

    private val cacheDir: File by lazy {
        File(context.cacheDir, "lumacine_thumbs").apply { mkdirs() }
    }

    private fun semaphoreFor(powerMode: ResourcePowerMode): Semaphore = when (powerMode) {
        ResourcePowerMode.BATTERY_SAVER -> ecoSemaphore
        ResourcePowerMode.BALANCED -> balancedSemaphore
        ResourcePowerMode.HIGH_PERFORMANCE -> turboSemaphore
    }

    suspend fun extractMetadataAndThumbnail(
        uriString: String,
        qualityMode: ThumbnailQualityMode = ThumbnailQualityMode.STANDARD_720P,
        powerMode: ResourcePowerMode = ResourcePowerMode.BALANCED,
        maxCacheMb: Int = 250,
        pauseDuringPlayback: Boolean = false,
    ): SandboxResult<ExtractedMediaPreview> {
        if (pauseDuringPlayback) {
            while (isPlaybackActive()) {
                kotlinx.coroutines.delay(1_200L)
            }
        }
        return semaphoreFor(powerMode).withPermit {
            supervisor.runIsolated(
                sandboxId = SandboxId.THUMBNAIL,
                fallbackMessage = "Miniatura omitida para archivo complejo",
            ) {
                val thumbFile = File(cacheDir, "${sha256(uriString)}.jpg")
                val retriever = MediaMetadataRetriever()
                try {
                    val parsedUri = Uri.parse(uriString)
                    if (parsedUri.scheme == "file" && !parsedUri.path.isNullOrBlank()) {
                        retriever.setDataSource(parsedUri.path)
                    } else {
                        retriever.setDataSource(context, parsedUri)
                    }
                    val durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L

                    val width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
                    )?.toIntOrNull()?.coerceAtLeast(0) ?: 0

                    val height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
                    )?.toIntOrNull()?.coerceAtLeast(0) ?: 0

                    var accentColor = 0xFF0E293BL
                    val savedPath = if (thumbFile.exists() && thumbFile.length() > 0L) {
                        runCatching { thumbFile.setLastModified(System.currentTimeMillis()) }
                        thumbFile.absolutePath
                    } else {
                        val targetUs = when {
                            durationMs > 8000L -> (durationMs * 1000L) / 7L
                            durationMs > 1000L -> 1_000_000L
                            else -> 0L
                        }
                        val rawFrame = retriever.getFrameAtTime(
                            targetUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        )
                        if (rawFrame != null) {
                            val scaled = downscaleBitmap(rawFrame, maxWidth = qualityMode.maxWidthPx)
                            if (scaled !== rawFrame) rawFrame.recycle()
                            accentColor = extractDominantGlowColor(scaled)
                            FileOutputStream(thumbFile).use { fos ->
                                scaled.compress(Bitmap.CompressFormat.JPEG, qualityMode.jpegQuality, fos)
                            }
                            scaled.recycle()
                            if (maxCacheMb > 0) {
                                pruneCacheToLimit(maxCacheMb)
                            }
                            thumbFile.absolutePath
                        } else {
                            null
                        }
                    }

                    ExtractedMediaPreview(
                        durationMs = durationMs,
                        width = width,
                        height = height,
                        thumbnailPath = savedPath,
                        accentColorArgb = accentColor,
                    )
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }
    }

    suspend fun pruneCacheToLimit(maxCacheMb: Int): Int {
        if (maxCacheMb <= 0) return 0
        val maxBytes = maxCacheMb.toLong() * 1024L * 1024L
        return lruMutex.withLock {
            val files = cacheDir.listFiles()
                .orEmpty()
                .filter { it.isFile }
                .sortedBy { it.lastModified() }
            var total = files.sumOf { it.length().coerceAtLeast(0L) }
            var removed = 0
            for (file in files) {
                if (total <= maxBytes) break
                val len = file.length().coerceAtLeast(0L)
                if (file.delete()) {
                    total -= len
                    removed++
                }
            }
            removed
        }
    }

    suspend fun cleanOrphanedThumbnails(referencedPaths: Set<String>): Pair<Int, Long> {
        return lruMutex.withLock {
            var count = 0
            var freed = 0L
            cacheDir.listFiles().orEmpty().forEach { file ->
                if (file.isFile && file.absolutePath !in referencedPaths) {
                    val len = file.length().coerceAtLeast(0L)
                    if (file.delete()) {
                        count++
                        freed += len
                    }
                }
            }
            count to freed
        }
    }

    fun getCacheStats(): Pair<Int, Long> {
        val files = cacheDir.listFiles().orEmpty().filter { it.isFile }
        return files.size to files.sumOf { it.length().coerceAtLeast(0L) }
    }

    suspend fun clearCache(): SandboxResult<Long> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.THUMBNAIL,
            fallbackMessage = "No se pudo limpiar la caché de miniaturas",
        ) {
            lruMutex.withLock {
                var freed = 0L
                cacheDir.listFiles().orEmpty().forEach { file ->
                    if (file.isFile) {
                        val len = file.length().coerceAtLeast(0L)
                        if (file.delete()) freed += len
                    }
                }
                freed
            }
        }
    }

    private fun downscaleBitmap(source: Bitmap, maxWidth: Int): Bitmap {
        if (source.width <= maxWidth) return source
        val ratio = maxWidth.toFloat() / source.width.toFloat()
        val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, maxWidth, targetHeight, true)
    }

    private fun extractDominantGlowColor(bitmap: Bitmap): Long {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val pickedRgb = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.mutedSwatch?.takeIf { it.hsl[1] >= 0.18f }?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: GlacialCyan.toArgb()
        val normalized = DynamicColorEngine.normalizeDynamicAccent(
            seed = Color(pickedRgb),
            isLight = false,
        )
        return (normalized.toArgb().toLong() and 0xFFFFFFFFL)
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }
}
