package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.core.database.BookmarkEntity
import com.example.core.database.OpenFileDatabase
import com.example.ui.OpenFileDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shows the four most recent favorite folders/files; tapping one opens it in the app. */
class FavoritesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val bookmarks = loadBookmarks(appContext)
                appWidgetIds.forEach { updateWidget(appContext, appWidgetManager, it, bookmarks) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val ROW_IDS = intArrayOf(
            R.id.widget_favorite_row_1,
            R.id.widget_favorite_row_2,
            R.id.widget_favorite_row_3,
            R.id.widget_favorite_row_4
        )
        private val TITLE_IDS = intArrayOf(
            R.id.widget_favorite_title_1,
            R.id.widget_favorite_title_2,
            R.id.widget_favorite_title_3,
            R.id.widget_favorite_title_4
        )
        private val PATH_IDS = intArrayOf(
            R.id.widget_favorite_path_1,
            R.id.widget_favorite_path_2,
            R.id.widget_favorite_path_3,
            R.id.widget_favorite_path_4
        )

        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, FavoritesWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                val bookmarks = loadBookmarks(appContext)
                ids.forEach { updateWidget(appContext, manager, it, bookmarks) }
            }
        }

        private suspend fun loadBookmarks(context: Context): List<BookmarkEntity> =
            runCatching {
                OpenFileDatabase.getInstance(context).dao().observeBookmarks().first().take(4)
            }.getOrDefault(emptyList())

        fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            bookmarks: List<BookmarkEntity>
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_favorites)
            views.setOnClickPendingIntent(
                R.id.widget_favorites_header,
                WidgetIntents.openDestination(context, OpenFileDestination.BOOKMARKS, widgetId + 30_000)
            )
            views.setViewVisibility(
                R.id.widget_favorites_empty,
                if (bookmarks.isEmpty()) View.VISIBLE else View.GONE
            )
            for (index in ROW_IDS.indices) {
                val bookmark = bookmarks.getOrNull(index)
                if (bookmark == null) {
                    views.setViewVisibility(ROW_IDS[index], View.GONE)
                } else {
                    views.setViewVisibility(ROW_IDS[index], View.VISIBLE)
                    views.setTextViewText(TITLE_IDS[index], bookmark.title)
                    views.setTextViewText(PATH_IDS[index], bookmark.uriOrPath)
                    views.setOnClickPendingIntent(
                        ROW_IDS[index],
                        WidgetIntents.openBookmark(context, bookmark.id, widgetId * 10 + index)
                    )
                }
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
