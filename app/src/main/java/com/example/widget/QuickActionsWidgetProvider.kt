package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.example.R
import com.example.ui.OpenFileDestination

/** One-tap shortcuts to the most used parts of the app. */
class QuickActionsWidgetProvider : AppWidgetProvider() {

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
            manager.getAppWidgetIds(ComponentName(context, QuickActionsWidgetProvider::class.java))
                .forEach { updateWidget(context, manager, it) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_actions)
            val base = widgetId * 10
            views.setOnClickPendingIntent(
                R.id.widget_quick_action_files,
                WidgetIntents.openDestination(context, OpenFileDestination.INTERNAL_STORAGE, base + 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_quick_action_favorites,
                WidgetIntents.openDestination(context, OpenFileDestination.BOOKMARKS, base + 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_quick_action_ftp,
                WidgetIntents.openDestination(context, OpenFileDestination.NETWORK, base + 3)
            )
            views.setOnClickPendingIntent(
                R.id.widget_quick_action_music,
                WidgetIntents.openDestination(context, OpenFileDestination.AUDIO, base + 4)
            )
            manager.updateAppWidget(widgetId, views)
        }
    }
}
