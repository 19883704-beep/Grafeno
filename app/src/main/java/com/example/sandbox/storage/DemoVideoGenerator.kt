package com.example.sandbox.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

data class GeneratedDemoAssets(
    val videoFile: File,
    val subtitleFile: File,
    val width: Int,
    val height: Int,
    val durationMs: Long,
)

/**
 * Generates a real 30.0-second H.264 + stereo AAC MP4 test video and matching SRT subtitle file
 * on-device for development testing of video rendering, audio sync, seeking, aspect modes, and PiP.
 */
object DemoVideoGenerator {

    private const val DEMO_DURATION_SEC = 30
    private const val DEMO_DURATION_MS = 30_000L
    private const val VIDEO_FPS = 24
    private const val AUDIO_SAMPLE_RATE = 44_100
    private const val AUDIO_CHANNELS = 2
    private const val AUDIO_BIT_RATE = 128_000
    private const val AAC_SAMPLES_PER_FRAME = 1024
    private const val EGL_RECORDABLE_ANDROID = 0x3142

    // Non-zero start offset (1ms) avoids Surface treating ptsNs == 0 as NATIVE_WINDOW_TIMESTAMP_AUTO.
    private const val PTS_OFFSET_US = 1_000L

    private val generationMutex = Mutex()

    suspend fun ensureDemoAssets(
        context: Context,
        forceRegenerate: Boolean = false,
    ): GeneratedDemoAssets = withContext(Dispatchers.IO) {
        generationMutex.withLock {
            val demoDir = File(context.filesDir, "demo").apply { mkdirs() }
            val videoFile = File(demoDir, "LumaCine_Demo_30s.mp4")
            val subtitleFile = File(demoDir, "LumaCine_Demo_30s.srt")

            if (!subtitleFile.exists() || subtitleFile.length() == 0L || forceRegenerate) {
                writeDemoSubtitles(subtitleFile)
            }

            if (!forceRegenerate) {
                val existingValid = inspectExistingValidDemo(videoFile)
                if (existingValid != null) {
                    return@withLock GeneratedDemoAssets(
                        videoFile = videoFile,
                        subtitleFile = subtitleFile,
                        width = existingValid.first,
                        height = existingValid.second,
                        durationMs = existingValid.third,
                    )
                }
            }

            val tempFile = File(demoDir, "LumaCine_Demo_30s.mp4.tmp")
            if (tempFile.exists()) tempFile.delete()

            val spec = pickVideoEncoderSpec(preferHardware = true)
            try {
                val (audioFormat, audioSamples) = encodeStereoAac30s()
                try {
                    encodeAndMuxVideoWithAudio(
                        outputFile = tempFile,
                        spec = spec,
                        audioFormat = audioFormat,
                        audioSamples = audioSamples,
                    )
                } catch (primaryErr: Throwable) {
                    val swSpec = pickVideoEncoderSpec(preferHardware = false)
                    if (swSpec.codecName == spec.codecName &&
                        swSpec.width == spec.width &&
                        swSpec.height == spec.height
                    ) {
                        throw primaryErr
                    }
                    if (tempFile.exists()) tempFile.delete()
                    encodeAndMuxVideoWithAudio(
                        outputFile = tempFile,
                        spec = swSpec,
                        audioFormat = audioFormat,
                        audioSamples = audioSamples,
                    )
                    if (videoFile.exists()) videoFile.delete()
                    if (!tempFile.renameTo(videoFile)) {
                        tempFile.copyTo(videoFile, overwrite = true)
                        tempFile.delete()
                    }
                    return@withLock GeneratedDemoAssets(
                        videoFile = videoFile,
                        subtitleFile = subtitleFile,
                        width = swSpec.width,
                        height = swSpec.height,
                        durationMs = DEMO_DURATION_MS,
                    )
                }
                if (videoFile.exists()) videoFile.delete()
                if (!tempFile.renameTo(videoFile)) {
                    tempFile.copyTo(videoFile, overwrite = true)
                    tempFile.delete()
                }
            } finally {
                if (tempFile.exists()) tempFile.delete()
            }

            GeneratedDemoAssets(
                videoFile = videoFile,
                subtitleFile = subtitleFile,
                width = spec.width,
                height = spec.height,
                durationMs = DEMO_DURATION_MS,
            )
        }
    }

    private fun inspectExistingValidDemo(videoFile: File): Triple<Int, Int, Long>? {
        if (!videoFile.exists() || videoFile.length() < 32_768L) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            if (hasVideo == "yes" && hasAudio == "yes" && durMs >= 28_000L && w > 0 && h > 0) {
                Triple(w, h, durMs)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private data class VideoEncoderSpec(
        val codecName: String?,
        val width: Int,
        val height: Int,
        val bitRate: Int,
    )

    private data class EncodedSample(
        val data: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int,
    )

    private fun pickVideoEncoderSpec(preferHardware: Boolean = true): VideoEncoderSpec {
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        }.getOrElse { emptyArray() }

        val avcEncoders = codecs.filter { info ->
            if (!info.isEncoder) return@filter false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isAlias) return@filter false
            val supportsAvc = info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
            if (!supportsAvc) return@filter false
            val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) }.getOrNull()
                ?: return@filter false
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in caps.colorFormats
        }

        fun isHardwareCodec(info: MediaCodecInfo): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated
            } else {
                !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                    !info.name.startsWith("c2.android.", ignoreCase = true)
            }
        }

        val hwEncoder = if (preferHardware) avcEncoders.firstOrNull { isHardwareCodec(it) } else null
        val swEncoder = avcEncoders.firstOrNull { !isHardwareCodec(it) } ?: avcEncoders.firstOrNull()
        val chosen = if (preferHardware) (hwEncoder ?: swEncoder) else swEncoder
        val usingHardware = chosen != null && isHardwareCodec(chosen)
        val videoCaps = chosen?.let {
            runCatching { it.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities }.getOrNull()
        }

        val (w, h) = when {
            preferHardware && usingHardware && videoCaps?.isSizeSupported(2560, 1440) == true -> 2560 to 1440
            preferHardware && usingHardware && videoCaps?.isSizeSupported(1920, 1080) == true -> 1920 to 1080
            videoCaps?.isSizeSupported(1280, 720) == true -> 1280 to 720
            videoCaps != null -> {
                val wAlign = videoCaps.widthAlignment.coerceAtLeast(2)
                val hAlign = videoCaps.heightAlignment.coerceAtLeast(2)
                val clampedW = (1280.coerceIn(videoCaps.supportedWidths.lower, videoCaps.supportedWidths.upper) / wAlign) * wAlign
                val clampedH = (720.coerceIn(videoCaps.supportedHeights.lower, videoCaps.supportedHeights.upper) / hAlign) * hAlign
                clampedW.coerceAtLeast(320) to clampedH.coerceAtLeast(240)
            }
            else -> 1280 to 720
        }

        val bitRate = when {
            w >= 2560 -> 6_500_000
            w >= 1920 -> 4_200_000
            else -> 2_200_000
        }
        return VideoEncoderSpec(
            codecName = chosen?.name,
            width = w,
            height = h,
            bitRate = bitRate,
        )
    }

    private fun encodeStereoAac30s(): Pair<MediaFormat, List<EncodedSample>> {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            AUDIO_SAMPLE_RATE,
            AUDIO_CHANNELS,
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, AAC_SAMPLES_PER_FRAME * AUDIO_CHANNELS * 2 * 2)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val samples = mutableListOf<EncodedSample>()
        var outputFormat: MediaFormat? = null

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val totalSamplesTarget = AUDIO_SAMPLE_RATE * DEMO_DURATION_SEC
            var samplesFed = 0L
            var inputDone = false
            var outputDone = false
            val bufferInfo = MediaCodec.BufferInfo()
            val pcmFrame = ByteArray(AAC_SAMPLES_PER_FRAME * AUDIO_CHANNELS * 2)

            val chords = arrayOf(
                doubleArrayOf(220.0, 277.18, 329.63, 415.30), // A maj7
                doubleArrayOf(196.0, 246.94, 293.66, 369.99), // G maj7
                doubleArrayOf(174.61, 220.0, 261.63, 329.63), // F maj7
                doubleArrayOf(164.81, 196.0, 246.94, 293.66), // E min7
                doubleArrayOf(146.83, 174.61, 220.0, 261.63), // D min7
                doubleArrayOf(196.0, 246.94, 293.66, 392.00), // G6
            )

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        inBuf?.clear()
                        if (samplesFed >= totalSamplesTarget) {
                            val ptsUs = (samplesFed * 1_000_000L) / AUDIO_SAMPLE_RATE
                            encoder.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                ptsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            fillStereoPcmFrame(
                                outBytes = pcmFrame,
                                startSampleIndex = samplesFed,
                                totalSamplesTarget = totalSamplesTarget.toLong(),
                                chords = chords,
                            )
                            inBuf?.put(pcmFrame)
                            val ptsUs = (samplesFed * 1_000_000L) / AUDIO_SAMPLE_RATE
                            encoder.queueInputBuffer(inIdx, 0, pcmFrame.size, ptsUs, 0)
                            samplesFed += AAC_SAMPLES_PER_FRAME
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outputFormat = encoder.outputFormat
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (outBuf != null && bufferInfo.size > 0 && !isConfig) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val bytes = ByteArray(bufferInfo.size)
                            outBuf.get(bytes)
                            samples.add(
                                EncodedSample(
                                    data = bytes,
                                    presentationTimeUs = bufferInfo.presentationTimeUs.coerceAtLeast(0L) + PTS_OFFSET_US,
                                    flags = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv(),
                                ),
                            )
                        }
                        val eos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        encoder.releaseOutputBuffer(outIdx, false)
                        if (eos) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }

        val resolvedFormat = outputFormat ?: error("Audio encoder did not emit output format")
        check(samples.isNotEmpty()) { "Audio encoder produced zero samples" }
        return resolvedFormat to samples
    }

    private fun fillStereoPcmFrame(
        outBytes: ByteArray,
        startSampleIndex: Long,
        totalSamplesTarget: Long,
        chords: Array<DoubleArray>,
    ) {
        var bytePos = 0
        for (i in 0 until AAC_SAMPLES_PER_FRAME) {
            val sampleIdx = startSampleIndex + i
            val t = sampleIdx.toDouble() / AUDIO_SAMPLE_RATE.toDouble()
            val chordIdx = ((t / 5.0).toInt()).coerceIn(0, chords.lastIndex)
            val chord = chords[chordIdx]

            val fadeIn = (t / 0.6).coerceIn(0.0, 1.0)
            val remaining = (totalSamplesTarget - sampleIdx).toDouble() / AUDIO_SAMPLE_RATE.toDouble()
            val fadeOut = (remaining / 0.8).coerceIn(0.0, 1.0)

            val secFrac = t - floor(t)
            val pulseEnv = if (secFrac < 0.14) {
                sin((secFrac / 0.14) * PI) * 0.22
            } else {
                0.0
            }

            var left = 0.0
            var right = 0.0
            for (n in chord.indices) {
                val freq = chord[n]
                val phaseL = 2.0 * PI * freq * t
                val phaseR = 2.0 * PI * (freq * 1.0025) * t
                val weight = 0.14 / (n + 1).toDouble()
                left += sin(phaseL) * weight
                right += sin(phaseR) * weight
            }
            val pulseTone = sin(2.0 * PI * 659.25 * t) * pulseEnv
            left = (left + pulseTone) * fadeIn * fadeOut
            right = (right + pulseTone) * fadeIn * fadeOut

            val pcmL = (left * 28000.0).toInt().coerceIn(-32767, 32767)
            val pcmR = (right * 28000.0).toInt().coerceIn(-32767, 32767)

            outBytes[bytePos++] = (pcmL and 0xFF).toByte()
            outBytes[bytePos++] = ((pcmL shr 8) and 0xFF).toByte()
            outBytes[bytePos++] = (pcmR and 0xFF).toByte()
            outBytes[bytePos++] = ((pcmR shr 8) and 0xFF).toByte()
        }
    }

    private fun encodeAndMuxVideoWithAudio(
        outputFile: File,
        spec: VideoEncoderSpec,
        audioFormat: MediaFormat,
        audioSamples: List<EncodedSample>,
    ) {
        val videoFormat = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            spec.width,
            spec.height,
        ).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, spec.bitRate)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = if (spec.codecName != null) {
            runCatching { MediaCodec.createByCodecName(spec.codecName) }
                .getOrElse { MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC) }
        } else {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        }

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var inputSurface: Surface? = null
        var eglRenderer: EglBitmapSurfaceRenderer? = null
        val frameBitmap = Bitmap.createBitmap(spec.width, spec.height, Bitmap.Config.ARGB_8888)
        var muxerStarted = false
        var muxerStopAttempted = false
        var videoSamplesWritten = 0
        var audioSamplesWritten = 0

        try {
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = videoEncoder.createInputSurface()
            inputSurface = surface
            eglRenderer = EglBitmapSurfaceRenderer(surface, spec.width, spec.height)
            videoEncoder.start()

            val canvas = Canvas(frameBitmap)
            val painter = DemoFramePainter(spec.width, spec.height)
            val bufferInfo = MediaCodec.BufferInfo()
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var nextAudioIdx = 0
            var lastVideoPtsUs = -1L
            var lastAudioPtsUs = -1L
            val audioBufferInfo = MediaCodec.BufferInfo()

            var audioDirectBuf = ByteBuffer.allocateDirect(8192)

            fun flushAudioUpTo(limitPtsUs: Long) {
                if (!muxerStarted || audioTrackIndex < 0) return
                while (nextAudioIdx < audioSamples.size) {
                    val sample = audioSamples[nextAudioIdx]
                    if (sample.presentationTimeUs > limitPtsUs) break
                    val safePts = if (sample.presentationTimeUs <= lastAudioPtsUs) {
                        lastAudioPtsUs + 1_000L
                    } else {
                        sample.presentationTimeUs
                    }
                    lastAudioPtsUs = safePts
                    if (sample.data.size > audioDirectBuf.capacity()) {
                        audioDirectBuf = ByteBuffer.allocateDirect(sample.data.size)
                    }
                    audioDirectBuf.clear()
                    audioDirectBuf.put(sample.data)
                    audioDirectBuf.flip()
                    audioBufferInfo.set(0, sample.data.size, safePts, sample.flags)
                    muxer.writeSampleData(audioTrackIndex, audioDirectBuf, audioBufferInfo)
                    audioSamplesWritten++
                    nextAudioIdx++
                }
            }

            fun drainVideo(endOfStream: Boolean) {
                val timeoutUs = if (endOfStream) 10_000L else 0L
                var emptyAttempts = 0
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            emptyAttempts++
                            if (emptyAttempts > 800) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            emptyAttempts = 0
                            if (!muxerStarted) {
                                videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                                audioTrackIndex = muxer.addTrack(audioFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            emptyAttempts = 0
                            if (!muxerStarted) {
                                videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                                audioTrackIndex = muxer.addTrack(audioFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            val eos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                            val outBuf = videoEncoder.getOutputBuffer(outIdx)
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (outBuf != null && bufferInfo.size > 0 && !isConfig && muxerStarted) {
                                val normalizedPts = if (bufferInfo.presentationTimeUs <= lastVideoPtsUs) {
                                    lastVideoPtsUs + 1_000L
                                } else {
                                    bufferInfo.presentationTimeUs
                                }
                                lastVideoPtsUs = normalizedPts
                                bufferInfo.presentationTimeUs = normalizedPts
                                bufferInfo.flags = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()

                                flushAudioUpTo(normalizedPts)
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, outBuf, bufferInfo)
                                videoSamplesWritten++
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if (eos) break
                        }
                    }
                }
            }

            val totalFrames = DEMO_DURATION_SEC * VIDEO_FPS
            for (frameIdx in 0 until totalFrames) {
                drainVideo(endOfStream = false)
                val visualPtsUs = (frameIdx.toLong() * 1_000_000L) / VIDEO_FPS.toLong()
                val surfacePtsNs = (visualPtsUs + PTS_OFFSET_US) * 1_000L
                painter.drawFrame(canvas, frameIdx, totalFrames, visualPtsUs)
                eglRenderer.renderBitmap(frameBitmap, surfacePtsNs)
            }

            videoEncoder.signalEndOfInputStream()
            drainVideo(endOfStream = true)
            flushAudioUpTo(Long.MAX_VALUE)

            check(muxerStarted && videoSamplesWritten > 0 && audioSamplesWritten > 0) {
                "Muxer did not receive valid video/audio tracks (v=$videoSamplesWritten, a=$audioSamplesWritten)"
            }
            muxerStopAttempted = true
            muxer.stop()
        } finally {
            frameBitmap.recycle()
            runCatching { eglRenderer?.release() }
            runCatching { inputSurface?.release() }
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            if (muxerStarted && !muxerStopAttempted && videoSamplesWritten > 0 && audioSamplesWritten > 0) {
                muxerStopAttempted = true
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun writeDemoSubtitles(subtitleFile: File) {
        val cues = listOf(
            "00:00:00,200" to "00:00:03,000" to "LumaCine Demo 30s • Verificación de imagen y audio",
            "00:00:03,100" to "00:00:06,000" to "Motor Media3 ExoPlayer + TextureView / SurfaceView",
            "00:00:06,100" to "00:00:09,000" to "Desliza verticalmente a los lados para brillo o volumen",
            "00:00:09,100" to "00:00:12,000" to "Doble toque o arrastre horizontal para buscar en la línea",
            "00:00:12,100" to "00:00:15,000" to "Prueba los modos de aspecto: Ajustar, Rellenar, Zoom, 16:9",
            "00:00:15,100" to "00:00:18,000" to "Audio estéreo AAC sincronizado con pulso cada segundo",
            "00:00:18,100" to "00:00:21,000" to "Puedes cambiar la velocidad de 0.5x hasta 2.0x",
            "00:00:21,100" to "00:00:24,000" to "Soporte para ventana flotante Picture-in-Picture",
            "00:00:24,100" to "00:00:27,000" to "Personaliza tamaño y fondo de subtítulos desde el menú",
            "00:00:27,100" to "00:00:29,900" to "Fin del clip de prueba de desarrollo (30 segundos)",
        )
        val srtContent = buildString {
            cues.forEachIndexed { idx, (times, text) ->
                append(idx + 1).append('\n')
                append(times.first).append(" --> ").append(times.second).append('\n')
                append(text).append("\n\n")
            }
        }
        subtitleFile.writeText(srtContent, Charsets.UTF_8)
    }

    private class DemoFramePainter(
        private val w: Int,
        private val h: Int,
    ) {
        private val minDim = min(w, h).toFloat()
        private val cx = w / 2f
        private val cy = h / 2f

        private val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                0f,
                w.toFloat(),
                h.toFloat(),
                intArrayOf(0xFF05080F.toInt(), 0xFF0A1626.toInt(), 0xFF0E1F33.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                minDim * 0.65f,
                intArrayOf(0x3822D3EE, 0x16E50914, 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }

        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1A7DD3FC
            strokeWidth = (minDim * 0.002f).coerceAtLeast(1.5f)
        }

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.006f).coerceAtLeast(3f)
        }

        private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (minDim * 0.011f).coerceAtLeast(6f)
        }

        private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (minDim * 0.0045f).coerceAtLeast(2.5f)
        }

        private val wavePath = Path()

        private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAA0A111E.toInt()
        }
        private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x5522D3EE
            strokeWidth = (minDim * 0.003f).coerceAtLeast(2f)
        }
        private val cardRect = RectF(
            w * 0.14f,
            h * 0.24f,
            w * 0.86f,
            h * 0.72f,
        )

        private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF22D3EE.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = minDim * 0.048f
            letterSpacing = 0.14f
        }

        private val timerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = minDim * 0.13f
        }

        private val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCCBD5E1.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = minDim * 0.036f
        }

        private val barColors = intArrayOf(
            0xFFE2E8F0.toInt(),
            0xFF22D3EE.toInt(),
            0xFF38BDF8.toInt(),
            0xFF22C55E.toInt(),
            0xFFFACC15.toInt(),
            0xFFE50914.toInt(),
            0xFFA855F7.toInt(),
        )
        private val barPaint = Paint()
        private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF
        }
        private val progressFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE50914.toInt()
        }

        fun drawFrame(canvas: Canvas, frameIdx: Int, totalFrames: Int, ptsUs: Long) {
            val progress = frameIdx.toFloat() / totalFrames.toFloat().coerceAtLeast(1f)
            val seconds = ptsUs / 1_000_000.0

            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
            canvas.drawCircle(cx, cy, minDim * 0.65f, glowPaint)

            val step = minDim * 0.11f
            val scrollX = ((seconds * 28.0) % step).toFloat()
            var x = -step + scrollX
            while (x < w + step) {
                canvas.drawLine(x, 0f, x, h.toFloat(), gridPaint)
                x += step
            }
            var y = 0f
            while (y < h) {
                canvas.drawLine(0f, y, w.toFloat(), y, gridPaint)
                y += step
            }

            wavePaint.color = 0x6622D3EE
            wavePath.reset()
            val samples = 64
            for (i in 0..samples) {
                val fx = (i.toFloat() / samples) * w
                val phase = (i.toFloat() / samples) * 4.0 * PI + seconds * 3.2
                val fy = h * 0.80f + (sin(phase) * (minDim * 0.045f)).toFloat()
                if (i == 0) wavePath.moveTo(fx, fy) else wavePath.lineTo(fx, fy)
            }
            canvas.drawPath(wavePath, wavePaint)

            val secPulse = (1.0 - (seconds - floor(seconds)) * 1.4).coerceIn(0.0, 1.0).toFloat()
            ringPaint.color = Color.argb((80 + (secPulse * 140).toInt()), 34, 211, 238)
            val cornerRadius = minDim * (0.06f + secPulse * 0.025f)
            canvas.drawCircle(w * 0.08f, h * 0.14f, cornerRadius, ringPaint)
            canvas.drawCircle(w * 0.92f, h * 0.14f, cornerRadius, ringPaint)

            val arcR = minDim * 0.04f
            sweepPaint.color = 0xFFE50914.toInt()
            val startAngle = ((seconds * 180.0) % 360.0).toFloat()
            canvas.drawArc(
                w * 0.08f - arcR,
                h * 0.14f - arcR,
                w * 0.08f + arcR,
                h * 0.14f + arcR,
                startAngle,
                110f,
                false,
                sweepPaint,
            )

            val cardCorner = minDim * 0.04f
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardPaint)
            canvas.drawRoundRect(cardRect, cardCorner, cardCorner, cardBorderPaint)

            canvas.drawText("LUMACINE • TEST DEMO 30S", cx, h * 0.34f, brandPaint)

            val wholeSec = (ptsUs / 1_000_000L).toInt()
            val centis = ((ptsUs % 1_000_000L) / 10_000L).toInt()
            val timeStr = String.format(Locale.US, "00:%02d.%02d / 00:30.00", wholeSec, centis)
            canvas.drawText(timeStr, cx, h * 0.50f, timerPaint)

            val infoStr = String.format(
                Locale.US,
                "%dx%d • %d FPS • H.264 + AAC Estéreo • Frame %03d/%d",
                w,
                h,
                VIDEO_FPS,
                frameIdx + 1,
                totalFrames,
            )
            canvas.drawText(infoStr, cx, h * 0.62f, metaPaint)

            val stripTop = h * 0.87f
            val stripBottom = h * 0.91f
            val stripLeft = w * 0.14f
            val stripWidth = w * 0.72f
            val segW = stripWidth / barColors.size
            for (i in barColors.indices) {
                barPaint.color = barColors[i]
                canvas.drawRect(
                    stripLeft + i * segW,
                    stripTop,
                    stripLeft + (i + 1) * segW,
                    stripBottom,
                    barPaint,
                )
            }

            val progTop = h * 0.94f
            val progBottom = h * 0.955f
            val progRadius = (progBottom - progTop) / 2f
            canvas.drawRoundRect(stripLeft, progTop, stripLeft + stripWidth, progBottom, progRadius, progRadius, progressTrackPaint)
            canvas.drawRoundRect(
                stripLeft,
                progTop,
                stripLeft + stripWidth * progress.coerceIn(0f, 1f),
                progBottom,
                progRadius,
                progRadius,
                progressFillPaint,
            )
        }
    }

    private class EglBitmapSurfaceRenderer(
        surface: Surface,
        private val width: Int,
        private val height: Int,
    ) {
        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        private var programId = 0
        private var textureId = 0
        private var textureInitialized = false
        private var posHandle = 0
        private var texHandle = 0
        private var samplerHandle = 0

        private val quadBuffer: FloatBuffer

        init {
            val vertices = floatArrayOf(
                -1f, -1f, 0f, 1f,
                1f, -1f, 1f, 1f,
                -1f, 1f, 0f, 0f,
                1f, 1f, 1f, 0f,
            )
            quadBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(vertices)
                    position(0)
                }

            setupEgl(surface)
            setupGl()
        }

        private fun setupEgl(surface: Surface) {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "No EGL display available" }

            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "EGL initialize failed" }

            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            val recordableAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE,
            )
            var matched = EGL14.eglChooseConfig(eglDisplay, recordableAttribs, 0, configs, 0, 1, numConfigs, 0) &&
                numConfigs[0] > 0
            if (!matched) {
                val fallbackAttribs = intArrayOf(
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_NONE,
                )
                matched = EGL14.eglChooseConfig(eglDisplay, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) &&
                    numConfigs[0] > 0
            }
            check(matched && configs[0] != null) { "No matching EGLConfig found" }

            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "Failed to create EGLContext" }

            val surfAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfAttribs, 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "Failed to create EGLSurface" }

            check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                "eglMakeCurrent failed"
            }
        }

        private fun setupGl() {
            val vsSource = """
                attribute vec4 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = aPosition;
                    vTexCoord = aTexCoord;
                }
            """.trimIndent()
            val fsSource = """
                precision mediump float;
                varying vec2 vTexCoord;
                uniform sampler2D uTexture;
                void main() {
                    gl_FragColor = texture2D(uTexture, vTexCoord);
                }
            """.trimIndent()

            val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
            programId = GLES20.glCreateProgram()
            GLES20.glAttachShader(programId, vs)
            GLES20.glAttachShader(programId, fs)
            GLES20.glLinkProgram(programId)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)

            posHandle = GLES20.glGetAttribLocation(programId, "aPosition")
            texHandle = GLES20.glGetAttribLocation(programId, "aTexCoord")
            samplerHandle = GLES20.glGetUniformLocation(programId, "uTexture")

            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            textureId = texIds[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glViewport(0, 0, width, height)
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            return shader
        }

        fun renderBitmap(bitmap: Bitmap, ptsNs: Long) {
            GLES20.glUseProgram(programId)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            if (!textureInitialized) {
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
                textureInitialized = true
            } else {
                GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
            }
            GLES20.glUniform1i(samplerHandle, 0)

            quadBuffer.position(0)
            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

            quadBuffer.position(2)
            GLES20.glEnableVertexAttribArray(texHandle)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 16, quadBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, ptsNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            if (textureId != 0) {
                GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                textureId = 0
            }
            if (programId != 0) {
                GLES20.glDeleteProgram(programId)
                programId = 0
            }
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
        }
    }
}
