package com.example.sandbox.storage

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MimeTypes
import com.example.core.model.MediaCategory
import com.example.core.model.MetadataSource
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.core.util.FormatUtils
import com.example.data.local.LinkedFolderEntity
import com.example.data.local.VideoEntryEntity
import java.io.File

data class ScannedFolderPayload(
    val folder: LinkedFolderEntity,
    val videos: List<VideoEntryEntity>,
)

data class StorageCodecDiagnostics(
    val accessibleFolders: Int,
    val writableFolders: Int,
    val revokedFolders: Int,
    val hardwareVideoDecoderCount: Int,
    val ffmpegReady: Boolean,
)

class FolderScannerSandbox(
    private val context: Context,
    private val supervisor: SandboxSupervisor,
) {
    private val supportedVideoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "flv", "3gp", "wmv",
    )

    private val subtitleMimeByExt = mapOf(
        "srt" to MimeTypes.APPLICATION_SUBRIP,
        "vtt" to MimeTypes.TEXT_VTT,
        "ass" to MimeTypes.TEXT_SSA,
        "ssa" to MimeTypes.TEXT_SSA,
    )

    fun cleanupBundledDemoFiles() {
        runCatching {
            val demoDir = File(context.filesDir, "demo")
            if (demoDir.exists()) {
                demoDir.deleteRecursively()
            }
        }
    }

    suspend fun ensureDevelopmentDemoVideo(
        forceRegenerate: Boolean = false,
    ): SandboxResult<VideoEntryEntity> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "No se pudo generar el video demo de 30s",
        ) {
            val assets = DemoVideoGenerator.ensureDemoAssets(
                context = context,
                forceRegenerate = forceRegenerate,
            )
            VideoEntryEntity(
                uri = Uri.fromFile(assets.videoFile).toString(),
                folderUri = "demo://bundled",
                folderName = "Demo Desarrollo",
                title = "LumaCine Demo 30s",
                fileName = assets.videoFile.name,
                containerFormat = "MP4",
                durationMs = assets.durationMs,
                sizeBytes = assets.videoFile.length().coerceAtLeast(0L),
                width = assets.width,
                height = assets.height,
                thumbnailPath = null,
                accentColorArgb = 0xFF0E293BL,
                sidecarSubtitleUri = Uri.fromFile(assets.subtitleFile).toString(),
                sidecarSubtitleMime = MimeTypes.APPLICATION_SUBRIP,
                dateAddedMs = assets.videoFile.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
                isPinnedDirectPick = true,
                detectedCategory = MediaCategory.MOVIES.name,
                synopsis = "Video de prueba de 30 segundos para desarrollo (H.264 + AAC estéreo + subtítulos SRT) para validar imagen, audio, gestos y modos de aspecto.",
                studioOrAuthor = "LumaCine Dev Lab",
                genres = "Demo • Test 30s",
                metadataSource = MetadataSource.LOCAL.name,
                identificationConfidence = 1.0f,
                isMetadataLocked = false,
            )
        }
    }

    suspend fun linkAndScanFolder(treeUri: Uri): SandboxResult<ScannedFolderPayload> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "No se pudo acceder a la carpeta seleccionada",
        ) {
            val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val tookRw = runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, rwFlags)
                true
            }.getOrDefault(false)
            if (!tookRw) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            scanTreeUriInternal(treeUri)
        }
    }

    suspend fun rescanFolder(treeUriString: String): SandboxResult<ScannedFolderPayload> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "Carpeta temporalmente inaccesible",
        ) {
            scanTreeUriInternal(Uri.parse(treeUriString))
        }
    }

    suspend fun importPickedVideos(uris: List<Uri>): SandboxResult<List<VideoEntryEntity>> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "Error al importar los videos seleccionados",
        ) {
            uris.mapNotNull { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                buildDirectVideoEntity(uri)
            }
        }
    }

    suspend fun scanAccessibleMediaStoreVideos(): SandboxResult<List<VideoEntryEntity>> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "Escaneo MediaStore omitido",
        ) {
            val discovered = mutableListOf<VideoEntryEntity>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                MediaStore.Video.Media.DATE_ADDED,
            )
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val fileName = cursor.getString(nameCol) ?: "Video_$id.mp4"
                    val ext = fileName.substringAfterLast('.', "mp4").lowercase()
                    if (ext !in supportedVideoExtensions) continue

                    val bucketName = cursor.getString(bucketCol) ?: "Dispositivo"
                    discovered.add(
                        VideoEntryEntity(
                            uri = contentUri.toString(),
                            folderUri = "mediastore://$bucketName",
                            folderName = bucketName,
                            title = FormatUtils.cleanTitle(fileName),
                            fileName = fileName,
                            containerFormat = ext.uppercase(),
                            durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                            sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                            width = cursor.getInt(wCol).coerceAtLeast(0),
                            height = cursor.getInt(hCol).coerceAtLeast(0),
                            thumbnailPath = null,
                            accentColorArgb = 0xFF0E293BL,
                            sidecarSubtitleUri = null,
                            sidecarSubtitleMime = null,
                            dateAddedMs = cursor.getLong(addedCol) * 1000L,
                            isPinnedDirectPick = false,
                        ),
                    )
                }
            }
            discovered
        }
    }

    private fun scanTreeUriInternal(treeUri: Uri): ScannedFolderPayload {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("Carpeta SAF inválida o revocada")
        if (!root.exists() || !root.canRead()) {
            error("Permiso de lectura no disponible para esta carpeta")
        }
        val folderName = root.name?.takeIf { it.isNotBlank() }
            ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast(':')
        val now = System.currentTimeMillis()
        val foundVideos = mutableListOf<VideoEntryEntity>()

        collectDirectory(
            dir = root,
            rootTreeUri = treeUri.toString(),
            folderDisplayName = folderName,
            depth = 0,
            outVideos = foundVideos,
        )

        return ScannedFolderPayload(
            folder = LinkedFolderEntity(
                treeUri = treeUri.toString(),
                displayName = folderName,
                lastScannedAt = now,
                isAccessible = true,
            ),
            videos = foundVideos,
        )
    }

    private fun collectDirectory(
        dir: DocumentFile,
        rootTreeUri: String,
        folderDisplayName: String,
        depth: Int,
        outVideos: MutableList<VideoEntryEntity>,
    ) {
        if (depth > 4) return
        val children = runCatching { dir.listFiles() }.getOrElse { emptyArray() }
        val subtitleFiles = mutableMapOf<String, Pair<String, String>>()
        val nfoFiles = mutableMapOf<String, DocumentFile>()
        val videoFiles = mutableListOf<DocumentFile>()

        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                collectDirectory(
                    dir = child,
                    rootTreeUri = rootTreeUri,
                    folderDisplayName = name,
                    depth = depth + 1,
                    outVideos = outVideos,
                )
            } else if (child.isFile) {
                val ext = name.substringAfterLast('.', "").lowercase()
                when {
                    ext in supportedVideoExtensions -> videoFiles.add(child)
                    ext == "nfo" -> nfoFiles[name.substringBeforeLast('.').lowercase()] = child
                    ext in subtitleMimeByExt -> {
                        val base = name.substringBeforeLast('.').lowercase()
                        subtitleFiles[base] = child.uri.toString() to subtitleMimeByExt.getValue(ext)
                    }
                }
            }
        }

        for (videoDoc in videoFiles) {
            val fileName = videoDoc.name ?: continue
            val ext = fileName.substringAfterLast('.', "mp4").lowercase()
            val videoBase = fileName.substringBeforeLast('.').lowercase()
            val matchedSub = subtitleFiles[videoBase]
                ?: subtitleFiles.entries.firstOrNull { (subBase, _) ->
                    subBase.startsWith("$videoBase.")
                }?.value
            val parsedNfo = nfoFiles[videoBase]?.let { nfoDoc ->
                runCatching {
                    context.contentResolver.openInputStream(nfoDoc.uri)?.bufferedReader()?.use { reader ->
                        NfoMetadataCodec.parse(reader.readText())
                    }
                }.getOrNull()
            }

            outVideos.add(
                VideoEntryEntity(
                    uri = videoDoc.uri.toString(),
                    folderUri = rootTreeUri,
                    folderName = folderDisplayName,
                    title = parsedNfo?.title ?: FormatUtils.cleanTitle(fileName),
                    fileName = fileName,
                    containerFormat = ext.uppercase(),
                    durationMs = 0L,
                    sizeBytes = videoDoc.length().coerceAtLeast(0L),
                    width = 0,
                    height = 0,
                    thumbnailPath = null,
                    accentColorArgb = 0xFF0F2C3EL,
                    sidecarSubtitleUri = matchedSub?.first,
                    sidecarSubtitleMime = matchedSub?.second,
                    dateAddedMs = videoDoc.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
                    isPinnedDirectPick = false,
                    detectedCategory = parsedNfo?.category?.name,
                    synopsis = parsedNfo?.synopsis,
                    studioOrAuthor = parsedNfo?.studioOrAuthor,
                    seasonNumber = parsedNfo?.seasonNumber,
                    episodeNumber = parsedNfo?.episodeNumber,
                    releaseYear = parsedNfo?.releaseYear,
                    genres = parsedNfo?.genres,
                    posterRemoteUrl = parsedNfo?.posterRemoteUrl,
                    metadataSource = parsedNfo?.source?.name,
                    identificationConfidence = if (parsedNfo != null) 0.95f else 0f,
                ),
            )
        }
    }

    private fun buildDirectVideoEntity(uri: Uri): VideoEntryEntity? {
        var displayName: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) displayName = c.getString(nIdx)
                    if (sIdx >= 0) size = c.getLong(sIdx)
                }
            }
        }
        val fileName = displayName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Video.mp4"
        val ext = fileName.substringAfterLast('.', "mp4").lowercase()
        return VideoEntryEntity(
            uri = uri.toString(),
            folderUri = "direct://picked",
            folderName = "Archivos abiertos",
            title = FormatUtils.cleanTitle(fileName),
            fileName = fileName,
            containerFormat = ext.uppercase(),
            durationMs = 0L,
            sizeBytes = size.coerceAtLeast(0L),
            width = 0,
            height = 0,
            thumbnailPath = null,
            accentColorArgb = 0xFF102B3FL,
            sidecarSubtitleUri = null,
            sidecarSubtitleMime = null,
            dateAddedMs = System.currentTimeMillis(),
            isPinnedDirectPick = true,
        )
    }

    fun inspectStorageAndCodecs(folders: List<LinkedFolderEntity>): StorageCodecDiagnostics {
        var accessible = 0
        var writable = 0
        var revoked = 0
        folders.forEach { folder ->
            val doc = runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(folder.treeUri))
            }.getOrNull()
            val canRead = doc != null && doc.exists() && doc.canRead()
            if (canRead) {
                accessible++
                if (doc?.canWrite() == true) writable++
            } else {
                revoked++
            }
        }

        val hwDecoders = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.count { info ->
                if (info.isEncoder) return@count false
                val hasVideo = info.supportedTypes.any { it.startsWith("video/", ignoreCase = true) }
                if (!hasVideo) return@count false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
            }
        }.getOrDefault(0)

        val ffmpegReady = runCatching {
            Class.forName("io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory")
            true
        }.getOrDefault(false)

        return StorageCodecDiagnostics(
            accessibleFolders = accessible,
            writableFolders = writable,
            revokedFolders = revoked,
            hardwareVideoDecoderCount = hwDecoders,
            ffmpegReady = ffmpegReady,
        )
    }
}
