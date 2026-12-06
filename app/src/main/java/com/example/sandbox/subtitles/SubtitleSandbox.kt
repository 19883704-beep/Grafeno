package com.example.sandbox.subtitles

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import com.example.core.sandbox.SandboxId
import com.example.core.sandbox.SandboxResult
import com.example.core.sandbox.SandboxSupervisor

data class ExternalSubtitleSpec(
    val uri: String,
    val mimeType: String,
    val label: String,
)

class SubtitleSandbox(
    private val context: Context,
    private val supervisor: SandboxSupervisor,
) {
    suspend fun validateAndBuildExternalSubtitle(uri: Uri): SandboxResult<ExternalSubtitleSpec> {
        return supervisor.runIsolated(
            sandboxId = SandboxId.SUBTITLE,
            fallbackMessage = "Formato de subtítulo no compatible o ilegible",
        ) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "Subtitulo.srt"
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val mimeType = when (ext) {
                "srt" -> MimeTypes.APPLICATION_SUBRIP
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> {
                    val resolverMime = context.contentResolver.getType(uri)
                    when {
                        resolverMime?.contains("vtt") == true -> MimeTypes.TEXT_VTT
                        resolverMime?.contains("ssa") == true || resolverMime?.contains("ass") == true -> MimeTypes.TEXT_SSA
                        else -> MimeTypes.APPLICATION_SUBRIP
                    }
                }
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val probe = ByteArray(64)
                val read = stream.read(probe)
                if (read <= 0) error("El archivo de subtítulos está vacío")
            } ?: error("No se pudo abrir el archivo de subtítulos")

            ExternalSubtitleSpec(
                uri = uri.toString(),
                mimeType = mimeType,
                label = fileName,
            )
        }
    }

    fun toMedia3SubtitleConfig(spec: ExternalSubtitleSpec): MediaItem.SubtitleConfiguration {
        return MediaItem.SubtitleConfiguration.Builder(Uri.parse(spec.uri))
            .setMimeType(spec.mimeType)
            .setLabel(spec.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
