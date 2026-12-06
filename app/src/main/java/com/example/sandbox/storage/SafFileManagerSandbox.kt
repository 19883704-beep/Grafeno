package com.example.sandbox.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.core.model.VideoMetadataDraft
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor
import com.example.data.local.VideoEntryEntity
import java.io.File

data class SafOperationResult(
    val updatedUri: String,
    val updatedFileName: String,
    val updatedSidecarSubtitleUri: String?,
    val nfoWritten: Boolean,
    val renamedPhysically: Boolean,
    val message: String,
)

/**
 * Isolated SAF & local-file manager that writes .nfo sidecars and safely renames
 * video files + matching subtitles inside user-authorized DocumentTree folders
 * without requiring Google-Play-restricted storage permissions.
 */
class SafFileManagerSandbox(
    private val context: Context,
    private val supervisor: SandboxSupervisor,
) {

    fun sanitizeFileName(rawName: String, originalFileName: String): String {
        val originalExt = originalFileName.substringAfterLast('.', "mp4").lowercase()
        val stripped = rawName
            .trim()
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { originalFileName.substringBeforeLast('.') }

        val withoutSameExt = if (stripped.lowercase().endsWith(".$originalExt")) {
            stripped.dropLast(originalExt.length + 1)
        } else {
            stripped
        }
        return "${withoutSameExt.trim().ifBlank { "Video" }}.$originalExt"
    }

    fun hasWriteAccessForVideo(entry: VideoEntryEntity): Boolean {
        val uri = Uri.parse(entry.uri)
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).parentFile?.canWrite() } == true
        }
        if (entry.folderUri.startsWith("content://")) {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(entry.folderUri))
            return tree?.canWrite() == true
        }
        return false
    }

    suspend fun persistNfoAndOptionalRename(
        entry: VideoEntryEntity,
        draft: VideoMetadataDraft,
        writeNfo: Boolean,
    ): SandboxResult<SafOperationResult> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.STORAGE,
            fallbackMessage = "No se pudo actualizar el archivo físico por SAF",
        ) {
            val targetFileName = if (draft.customFileName.isNotBlank()) {
                sanitizeFileName(draft.customFileName, entry.fileName)
            } else {
                entry.fileName
            }
            val wantsRename = targetFileName != entry.fileName
            val videoUri = Uri.parse(entry.uri)

            if (videoUri.scheme == "file") {
                return@runIsolated handleLocalFileUri(entry, videoUri, targetFileName, wantsRename, draft, writeNfo)
            }

            if (entry.folderUri.startsWith("content://")) {
                return@runIsolated handleSafTreeVideo(entry, videoUri, targetFileName, wantsRename, draft, writeNfo)
            }

            SafOperationResult(
                updatedUri = entry.uri,
                updatedFileName = entry.fileName,
                updatedSidecarSubtitleUri = entry.sidecarSubtitleUri,
                nfoWritten = false,
                renamedPhysically = false,
                message = "Metadatos guardados en catálogo local",
            )
        }
    }

    private fun handleLocalFileUri(
        entry: VideoEntryEntity,
        videoUri: Uri,
        targetFileName: String,
        wantsRename: Boolean,
        draft: VideoMetadataDraft,
        writeNfo: Boolean,
    ): SafOperationResult {
        val currentFile = videoUri.path?.let { File(it) }
            ?: return SafOperationResult(entry.uri, entry.fileName, entry.sidecarSubtitleUri, false, false, "Guardado en catálogo")
        val parent = currentFile.parentFile

        var activeFile = currentFile
        var renamed = false
        var newSubUri = entry.sidecarSubtitleUri

        if (wantsRename && parent != null && parent.canWrite()) {
            val destFile = File(parent, targetFileName)
            if (!destFile.exists() && currentFile.renameTo(destFile)) {
                renamed = true
                activeFile = destFile
                newSubUri = renameLocalSiblingFile(
                    oldBase = currentFile.nameWithoutExtension,
                    newBase = destFile.nameWithoutExtension,
                    dir = parent,
                    currentSubUri = entry.sidecarSubtitleUri,
                )
                // Remove old .nfo if renamed
                val oldNfo = File(parent, "${currentFile.nameWithoutExtension}.nfo")
                if (oldNfo.exists()) oldNfo.delete()
            }
        }

        val nfoWritten = if (writeNfo && parent != null && parent.canWrite()) {
            val nfoFile = File(parent, "${activeFile.nameWithoutExtension}.nfo")
            runCatching {
                nfoFile.writeText(NfoMetadataCodec.serialize(draft), Charsets.UTF_8)
                true
            }.getOrDefault(false)
        } else false

        return SafOperationResult(
            updatedUri = Uri.fromFile(activeFile).toString(),
            updatedFileName = activeFile.name,
            updatedSidecarSubtitleUri = newSubUri,
            nfoWritten = nfoWritten,
            renamedPhysically = renamed,
            message = buildStatusMessage(renamed, nfoWritten, wantsRename),
        )
    }

    private fun handleSafTreeVideo(
        entry: VideoEntryEntity,
        videoUri: Uri,
        targetFileName: String,
        wantsRename: Boolean,
        draft: VideoMetadataDraft,
        writeNfo: Boolean,
    ): SafOperationResult {
        val rootTree = DocumentFile.fromTreeUri(context, Uri.parse(entry.folderUri))
        if (rootTree == null || !rootTree.canWrite()) {
            return SafOperationResult(
                updatedUri = entry.uri,
                updatedFileName = entry.fileName,
                updatedSidecarSubtitleUri = entry.sidecarSubtitleUri,
                nfoWritten = false,
                renamedPhysically = false,
                message = "Guardado en catálogo (carpeta sin permiso de escritura SAF)",
            )
        }

        val located = findDocumentAndParent(rootTree, videoUri, entry.fileName, depth = 0)
        val videoDoc = located?.first ?: DocumentFile.fromSingleUri(context, videoUri)
        val parentDir = located?.second ?: rootTree

        var activeVideoUri = videoUri
        var activeFileName = entry.fileName
        var renamed = false
        var updatedSubUri = entry.sidecarSubtitleUri

        if (wantsRename && videoDoc != null && videoDoc.canWrite()) {
            val oldBase = entry.fileName.substringBeforeLast('.')
            val newBase = targetFileName.substringBeforeLast('.')
            val collision = parentDir.findFile(targetFileName)
            if (collision == null) {
                val renamedUri = runCatching {
                    DocumentsContract.renameDocument(context.contentResolver, videoDoc.uri, targetFileName)
                }.getOrNull() ?: if (videoDoc.renameTo(targetFileName)) videoDoc.uri else null

                if (renamedUri != null) {
                    activeVideoUri = renamedUri
                    activeFileName = targetFileName
                    renamed = true
                    updatedSubUri = renameSafSiblingSubtitle(parentDir, oldBase, newBase, entry.sidecarSubtitleUri)
                    parentDir.findFile("$oldBase.nfo")?.delete()
                }
            }
        }

        val nfoWritten = if (writeNfo && parentDir.canWrite()) {
            val nfoName = "${activeFileName.substringBeforeLast('.')}.nfo"
            val existingNfo = parentDir.findFile(nfoName)
            val targetNfo = existingNfo ?: parentDir.createFile("application/xml", nfoName)
            if (targetNfo != null) {
                runCatching {
                    context.contentResolver.openOutputStream(targetNfo.uri, "wt")?.use { out ->
                        out.write(NfoMetadataCodec.serialize(draft).toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            } else false
        } else false

        return SafOperationResult(
            updatedUri = activeVideoUri.toString(),
            updatedFileName = activeFileName,
            updatedSidecarSubtitleUri = updatedSubUri,
            nfoWritten = nfoWritten,
            renamedPhysically = renamed,
            message = buildStatusMessage(renamed, nfoWritten, wantsRename),
        )
    }

    private fun findDocumentAndParent(
        dir: DocumentFile,
        targetUri: Uri,
        fallbackName: String,
        depth: Int,
    ): Pair<DocumentFile, DocumentFile>? {
        if (depth > 4) return null
        val children = runCatching { dir.listFiles() }.getOrElse { emptyArray() }
        for (child in children) {
            if (child.isFile && (child.uri == targetUri || child.name == fallbackName)) {
                return child to dir
            }
        }
        for (child in children) {
            if (child.isDirectory) {
                findDocumentAndParent(child, targetUri, fallbackName, depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun renameLocalSiblingFile(
        oldBase: String,
        newBase: String,
        dir: File,
        currentSubUri: String?,
    ): String? {
        if (currentSubUri == null) return null
        val subPath = Uri.parse(currentSubUri).path ?: return currentSubUri
        val subFile = File(subPath)
        if (!subFile.exists() || !subFile.nameWithoutExtension.equals(oldBase, ignoreCase = true)) {
            return currentSubUri
        }
        val dest = File(dir, "$newBase.${subFile.extension}")
        return if (!dest.exists() && subFile.renameTo(dest)) Uri.fromFile(dest).toString() else currentSubUri
    }

    private fun renameSafSiblingSubtitle(
        parentDir: DocumentFile,
        oldBase: String,
        newBase: String,
        currentSubUri: String?,
    ): String? {
        if (currentSubUri == null) return null
        val subUri = Uri.parse(currentSubUri)
        val subDoc = parentDir.listFiles().firstOrNull {
            it.isFile && (it.uri == subUri || it.name?.substringBeforeLast('.')?.equals(oldBase, ignoreCase = true) == true)
        } ?: return currentSubUri

        val ext = subDoc.name?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() } ?: return currentSubUri
        val targetSubName = "$newBase.$ext"
        if (parentDir.findFile(targetSubName) != null) return currentSubUri
        val renamedSub = runCatching {
            DocumentsContract.renameDocument(context.contentResolver, subDoc.uri, targetSubName)
        }.getOrNull() ?: if (subDoc.renameTo(targetSubName)) subDoc.uri else null
        return renamedSub?.toString() ?: currentSubUri
    }

    private fun buildStatusMessage(renamed: Boolean, nfoWritten: Boolean, wantsRename: Boolean): String = when {
        renamed && nfoWritten -> "Archivo renombrado y .nfo guardado por SAF"
        renamed -> "Archivo renombrado por SAF"
        nfoWritten && wantsRename -> ".nfo guardado; no se pudo renombrar archivo (sin escritura o colisión)"
        nfoWritten -> "Metadatos y archivo .nfo guardados"
        wantsRename -> "Guardado en catálogo (sin permiso SAF para renombrar)"
        else -> "Metadatos guardados en catálogo"
    }
}
