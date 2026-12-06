package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.example.core.model.RefreshRatePolicy
import com.example.core.model.ResolvedPlayerSettings
import com.example.sandbox.pip.PipActions
import com.example.sandbox.pip.PipCoordinator
import com.example.ui.navigation.LumaCineNavHost
import com.example.ui.theme.DynamicColorEngine
import com.example.ui.theme.LumaCineTheme

class MainActivity : ComponentActivity() {

    private var isInPipMode by mutableStateOf(false)
    private var isPlayerRouteActive by mutableStateOf(false)
    private var externalVideoUri by mutableStateOf<String?>(null)
    private var currentSeekStepSeconds by mutableIntStateOf(10)
    private var currentAutoEnterPip by mutableStateOf(true)

    private val pipControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PipActions.ACTION_PIP_CONTROL) return
            val playerSandbox = (application as LumaCineApp).container.playerSandbox
            val stepMs = currentSeekStepSeconds.coerceIn(5, 60) * 1000L
            when (intent.getIntExtra(PipActions.EXTRA_CONTROL_TYPE, -1)) {
                PipActions.CONTROL_TYPE_PLAY_PAUSE -> playerSandbox.togglePlayPause()
                PipActions.CONTROL_TYPE_SEEK_BACK -> playerSandbox.seekBy(-stepMs)
                PipActions.CONTROL_TYPE_SEEK_FORWARD -> playerSandbox.seekBy(stepMs)
            }
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        applyRefreshRatePolicy(RefreshRatePolicy.MAX_120HZ)
        handleIncomingIntent(intent)

        ContextCompat.registerReceiver(
            this,
            pipControlReceiver,
            IntentFilter(PipActions.ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val container = (application as LumaCineApp).container

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val navController = rememberNavController()
            val resolved by container.preferences.resolvedSettings.collectAsStateWithLifecycle(
                initialValue = ResolvedPlayerSettings(),
            )
            val effectiveSettings = resolved.effective
            val videos by container.libraryRepository.videos.collectAsStateWithLifecycle(
                initialValue = emptyList(),
            )

            val dynamicPosterAccent = remember(videos) {
                DynamicColorEngine.resolveActiveTitleSeedColor(videos = videos)
            }

            LaunchedEffect(effectiveSettings.seekStepSeconds, effectiveSettings.autoEnterPipOnLeave) {
                currentSeekStepSeconds = effectiveSettings.seekStepSeconds
                currentAutoEnterPip = effectiveSettings.autoEnterPipOnLeave
            }

            LaunchedEffect(effectiveSettings.refreshRatePolicy) {
                applyRefreshRatePolicy(effectiveSettings.refreshRatePolicy)
            }

            val useLightSystemBars = effectiveSettings.backdropMode.isLight && !isPlayerRouteActive
            LaunchedEffect(useLightSystemBars) {
                val style = if (useLightSystemBars) {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                } else {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            DisposableEffect(this) {
                val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
                    isInPipMode = info.isInPictureInPictureMode
                }
                addOnPictureInPictureModeChangedListener(pipListener)

                val userLeaveListener = Runnable {
                    if (
                        Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
                        isPlayerRouteActive &&
                        currentAutoEnterPip &&
                        container.playerSandbox.state.value.isPlaying
                    ) {
                        val engine = container.playerSandbox.state.value
                        val params = PipCoordinator.buildParams(
                            context = this@MainActivity,
                            isPlaying = engine.isPlaying,
                            videoWidth = engine.videoWidth,
                            videoHeight = engine.videoHeight,
                            sourceRect = null,
                            autoEnterEnabled = true,
                            seekStepSeconds = currentSeekStepSeconds,
                        )
                        runCatching { enterPictureInPictureMode(params) }
                    }
                }
                addOnUserLeaveHintListener(userLeaveListener)

                onDispose {
                    removeOnPictureInPictureModeChangedListener(pipListener)
                    removeOnUserLeaveHintListener(userLeaveListener)
                }
            }

            LumaCineTheme(
                settings = resolved.raw,
                dynamicPosterAccent = dynamicPosterAccent,
            ) {
                LumaCineNavHost(
                    navController = navController,
                    container = container,
                    windowSizeClass = windowSizeClass,
                    isInPipMode = isInPipMode,
                    externalVideoUri = externalVideoUri,
                    onExternalVideoConsumed = { externalVideoUri = null },
                    onPlayerActiveChanged = { active -> isPlayerRouteActive = active },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipControlReceiver) }
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.toString()?.let { uri ->
                externalVideoUri = uri
            }
        }
    }

    private fun applyRefreshRatePolicy(policy: RefreshRatePolicy) {
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val lp = window.attributes
            lp.preferredDisplayModeId = when (policy) {
                RefreshRatePolicy.MAX_120HZ -> {
                    val highest = display.supportedModes.maxByOrNull { it.refreshRate }
                    if (highest != null && highest.refreshRate > 60f) highest.modeId else 0
                }
                RefreshRatePolicy.BATTERY_60HZ -> {
                    val sixty = display.supportedModes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
                    sixty?.modeId ?: 0
                }
                RefreshRatePolicy.SYSTEM_AUTO -> 0
            }
            window.attributes = lp
        }
    }
}
