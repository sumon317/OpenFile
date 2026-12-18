package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.ui.OpenFileDestination

/** Intent extras used to deep-link widget taps into [MainActivity]. */
object WidgetIntents {
    const val EXTRA_OPEN_DESTINATION = "com.example.widget.extra.OPEN_DESTINATION"
    const val EXTRA_OPEN_BOOKMARK_ID = "com.example.widget.extra.OPEN_BOOKMARK_ID"

    fun activityPendingIntent(
        context: Context,
        requestCode: Int,
        configure: Intent.() -> Unit = {}
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            configure()
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun openDestination(
        context: Context,
        destination: OpenFileDestination,
        requestCode: Int
    ): PendingIntent = activityPendingIntent(context, requestCode) {
        putExtra(EXTRA_OPEN_DESTINATION, destination.name)
    }

    fun openBookmark(context: Context, bookmarkId: Long, requestCode: Int): PendingIntent =
        activityPendingIntent(context, requestCode) {
            putExtra(EXTRA_OPEN_BOOKMARK_ID, bookmarkId)
        }
}

/** Refreshes every home-screen widget from the current app state. */
object OpenFileWidgets {
    fun refreshAll(context: Context) {
        StorageWidgetProvider.updateAll(context)
        FtpWidgetProvider.updateAll(context)
        FavoritesWidgetProvider.updateAll(context)
        PinnedFileWidgetProvider.updateAll(context)
        MusicWidgetProvider.updateAll(context)
        QuickActionsWidgetProvider.updateAll(context)
    }
}
