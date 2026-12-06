package com.example.sandbox.pip

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import com.example.R

object PipActions {
    const val ACTION_PIP_CONTROL = "com.aistudio.lumacine.PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "control_type"
    const val CONTROL_TYPE_PLAY_PAUSE = 1
    const val CONTROL_TYPE_SEEK_BACK = 2
    const val CONTROL_TYPE_SEEK_FORWARD = 3
}

object PipCoordinator {
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildParams(
        context: Context,
        isPlaying: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        sourceRect: Rect?,
        autoEnterEnabled: Boolean,
        seekStepSeconds: Int = 10,
    ): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()

        if (videoWidth > 0 && videoHeight > 0) {
            val rawRatio = videoWidth.toFloat() / videoHeight.toFloat()
            val clamped = rawRatio.coerceIn(0.45f, 2.35f)
            val rational = Rational((clamped * 1000).toInt(), 1000)
            builder.setAspectRatio(rational)
        } else {
            builder.setAspectRatio(Rational(16, 9))
        }

        if (sourceRect != null && !sourceRect.isEmpty) {
            builder.setSourceRectHint(sourceRect)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }

        val clampedStep = seekStepSeconds.coerceIn(5, 60)
        val actions = listOf(
            createRemoteAction(
                context = context,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Retroceder ${clampedStep}s",
                requestCode = 101,
                controlType = PipActions.CONTROL_TYPE_SEEK_BACK,
            ),
            createRemoteAction(
                context = context,
                iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = if (isPlaying) context.getString(R.string.pip_action_pause) else context.getString(R.string.pip_action_play),
                requestCode = 102,
                controlType = PipActions.CONTROL_TYPE_PLAY_PAUSE,
            ),
            createRemoteAction(
                context = context,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Avanzar ${clampedStep}s",
                requestCode = 103,
                controlType = PipActions.CONTROL_TYPE_SEEK_FORWARD,
            ),
        )
        builder.setActions(actions)
        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createRemoteAction(
        context: Context,
        iconRes: Int,
        title: String,
        requestCode: Int,
        controlType: Int,
    ): RemoteAction {
        val intent = Intent(PipActions.ACTION_PIP_CONTROL)
            .setPackage(context.packageName)
            .putExtra(PipActions.EXTRA_CONTROL_TYPE, controlType)

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return RemoteAction(
            Icon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent,
        )
    }
}
