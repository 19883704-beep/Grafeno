package com.example.core.sandbox

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Isolated execution boundary for every LumaCine subsystem.
 * Guarantees that an unhandled failure in one module (e.g. thumbnail decoding,
 * subtitle parsing, folder scanning, or codec initialization) never crashes
 * sibling modules or the 120FPS UI shell.
 */
enum class SandboxId(val label: String) {
    STORAGE("Storage & SAF"),
    THUMBNAIL("Thumbnail & Palette"),
    SUBTITLE("Subtitles"),
    PLAYER("Media3 Engine"),
    DATABASE("Local Vault"),
    METADATA_AGENT("Agente Metadatos & IA"),
    PLUGINS("Plugins de Kino"),
}

enum class SandboxStatus {
    HEALTHY,
    DEGRADED,
}

data class SandboxDiagnostic(
    val sandboxId: SandboxId,
    val status: SandboxStatus,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

sealed class SandboxResult<out T> {
    data class Success<T>(val data: T) : SandboxResult<T>()

    data class IsolatedFailure(
        val sandboxId: SandboxId,
        val message: String,
        val cause: Throwable? = null,
    ) : SandboxResult<Nothing>()

    fun getOrNull(): T? = (this as? Success)?.data
}

class SandboxSupervisor {
    private val _diagnostics = MutableStateFlow<Map<SandboxId, SandboxDiagnostic>>(
        SandboxId.entries.associateWith { id ->
            SandboxDiagnostic(id, SandboxStatus.HEALTHY, "Operativo")
        },
    )
    val diagnostics: StateFlow<Map<SandboxId, SandboxDiagnostic>> = _diagnostics.asStateFlow()

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        runCatching { Log.e("SandboxSupervisor", "Uncaught isolated coroutine error", throwable) }
    }

    val isolatedScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + exceptionHandler,
    )

    suspend fun <T> runIsolated(
        sandboxId: SandboxId,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        fallbackMessage: String = "Error aislado en ${sandboxId.label}",
        block: suspend () -> T,
    ): SandboxResult<T> {
        return try {
            val result = withContext(dispatcher) { block() }
            markHealthy(sandboxId)
            SandboxResult.Success(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() } ?: fallbackMessage
            runCatching { Log.w("Sandbox[${sandboxId.name}]", msg, t) }
            markDegraded(sandboxId, msg)
            SandboxResult.IsolatedFailure(sandboxId, msg, t)
        }
    }

    fun markHealthy(sandboxId: SandboxId) {
        _diagnostics.update { current ->
            current + (sandboxId to SandboxDiagnostic(sandboxId, SandboxStatus.HEALTHY, "Operativo"))
        }
    }

    fun markDegraded(sandboxId: SandboxId, message: String) {
        _diagnostics.update { current ->
            current + (sandboxId to SandboxDiagnostic(sandboxId, SandboxStatus.DEGRADED, message))
        }
    }
}
