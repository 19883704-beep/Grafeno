package com.example.di

import android.content.Context
import com.example.core.sandbox.SandboxSupervisor
import com.example.data.local.LumaCineDatabase
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.MediaLibraryRepository
import com.example.data.repository.KinoPluginRepository
import com.example.sandbox.metadata.GeminiRestClient
import com.example.sandbox.metadata.MetadataAgentOrchestrator
import com.example.sandbox.metadata.OpenCatalogClient
import com.example.sandbox.player.PlayerSandbox
import com.example.sandbox.plugins.KinoPluginRuntime
import com.example.sandbox.storage.FolderScannerSandbox
import com.example.sandbox.storage.SafFileManagerSandbox
import com.example.sandbox.subtitles.SubtitleSandbox
import com.example.sandbox.thumbnail.ThumbnailSandbox

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val supervisor: SandboxSupervisor = SandboxSupervisor()
    val database: LumaCineDatabase = LumaCineDatabase.getInstance(appContext)
    val preferences: PreferencesDataStore = PreferencesDataStore(appContext)
    val kinoPluginRepository: KinoPluginRepository = KinoPluginRepository(database.lumaCineDao())
    val kinoPluginRuntime: KinoPluginRuntime = KinoPluginRuntime(appContext)

    val folderScanner: FolderScannerSandbox = FolderScannerSandbox(appContext, supervisor)
    val playerSandbox: PlayerSandbox = PlayerSandbox(appContext, supervisor)
    val thumbnailSandbox: ThumbnailSandbox = ThumbnailSandbox(
        context = appContext,
        supervisor = supervisor,
        isPlaybackActive = { playerSandbox.state.value.isPlaying },
    )
    val subtitleSandbox: SubtitleSandbox = SubtitleSandbox(appContext, supervisor)
    val openCatalogClient: OpenCatalogClient = OpenCatalogClient()
    val geminiRestClient: GeminiRestClient = GeminiRestClient(supervisor)
    val safFileManager: SafFileManagerSandbox = SafFileManagerSandbox(appContext, supervisor)
    val metadataOrchestrator: MetadataAgentOrchestrator = MetadataAgentOrchestrator(
        context = appContext,
        openCatalog = openCatalogClient,
        geminiClient = geminiRestClient,
        supervisor = supervisor,
    )

    val libraryRepository: MediaLibraryRepository = MediaLibraryRepository(
        dao = database.lumaCineDao(),
        folderScanner = folderScanner,
        thumbnailSandbox = thumbnailSandbox,
        subtitleSandbox = subtitleSandbox,
        safFileManager = safFileManager,
        metadataOrchestrator = metadataOrchestrator,
        geminiClient = geminiRestClient,
        supervisor = supervisor,
    )
}
