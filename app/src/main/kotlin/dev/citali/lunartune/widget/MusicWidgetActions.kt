/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.state.PreferencesGlanceStateDefinition
import dev.citali.lunartune.MainActivity
import dev.citali.lunartune.playback.MusicService

class PlayPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        // Nothing is playing and the widget only shows the last track: open the app instead,
        // because there is no active queue for the service to resume.
        val idle = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)[MusicWidgetKeys.IS_IDLE] == true
        if (idle) {
            runCatching {
                context.startActivity(
                    Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                )
            }.onFailure { Log.e(TAG, "Failed to open app from idle widget", it) }
        } else {
            sendWidgetAction(context, ACTION_PLAY_PAUSE)
        }
    }
}

class SkipNextAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendWidgetAction(context, ACTION_SKIP_NEXT)
    }
}

class SkipPrevAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendWidgetAction(context, ACTION_SKIP_PREV)
    }
}

class ToggleLikeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        sendWidgetAction(context, ACTION_TOGGLE_LIKE)
    }
}

private const val ACTION_TOGGLE_LIKE = "dev.citali.lunartune.WIDGET_TOGGLE_LIKE"
private const val ACTION_PLAY_PAUSE = "dev.citali.lunartune.WIDGET_PLAY_PAUSE"
private const val ACTION_SKIP_NEXT = "dev.citali.lunartune.WIDGET_SKIP_NEXT"
private const val ACTION_SKIP_PREV = "dev.citali.lunartune.WIDGET_SKIP_PREV"
private const val TAG = "MusicWidgetActions"

private fun sendWidgetAction(
    context: Context,
    action: String,
) {
    val intent = Intent(action).setClass(context, MusicService::class.java)
    runCatching {
        context.startService(intent)
    }.onFailure { error ->
        Log.e(TAG, "Failed to send widget action: $action", error)
    }
}
