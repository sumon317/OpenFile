package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.core.media.MediaPlaybackForegroundService
import com.example.core.media.MediaPlaybackStateHolder
import com.example.ui.OpenFileDestination

/** Now-playing card with previous / play-pause / next controls. */
class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
                .forEach { updateWidget(context, manager, it) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val file = MediaPlaybackStateHolder.currentFile.value
            val playing = MediaPlaybackStateHolder.isPlaying.value
            val views = RemoteViews(context.packageName, R.layout.widget_music)

            views.setTextViewText(
                R.id.widget_music_title,
                file?.displayName?.substringBeforeLast('.') ?: "Nothing playing"
            )
            views.setTextViewText(
                R.id.widget_music_subtitle,
                if (file != null) {
                    val folder = file.parentUriOrPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    (if (playing) "Playing" else "Paused") + (folder?.let { " • $it" } ?: "")
                } else {
                    "Open OpenFile to start music"
                }
            )
            views.setImageViewResource(
                R.id.widget_music_toggle,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play
            )

            val openApp = WidgetIntents.openDestination(context, OpenFileDestination.AUDIO, widgetId + 20_000)
            if (file != null) {
                views.setOnClickPendingIntent(
                    R.id.widget_music_toggle,
                    servicePendingIntent(
                        context,
                        if (playing) MediaPlaybackForegroundService.ACTION_PAUSE
                        else MediaPlaybackForegroundService.ACTION_PLAY,
                        101
                    )
                )
                views.setOnClickPendingIntent(
                    R.id.widget_music_previous,
                    servicePendingIntent(context, MediaPlaybackForegroundService.ACTION_PREVIOUS, 102)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_music_next,
                    servicePendingIntent(context, MediaPlaybackForegroundService.ACTION_NEXT, 103)
                )
            } else {
                views.setOnClickPendingIntent(R.id.widget_music_toggle, openApp)
                views.setOnClickPendingIntent(R.id.widget_music_previous, openApp)
                views.setOnClickPendingIntent(R.id.widget_music_next, openApp)
            }
            views.setOnClickPendingIntent(R.id.widget_music_root, openApp)
            manager.updateAppWidget(widgetId, views)
        }

        private fun servicePendingIntent(context: Context, action: String, requestCode: Int): PendingIntent =
            PendingIntent.getService(
                context,
                requestCode,
                Intent(context, MediaPlaybackForegroundService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }
}
