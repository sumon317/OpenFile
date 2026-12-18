package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.core.model.formatByteSize
import com.example.ui.OpenFileDestination
import java.io.File

/** Home-screen widget with free/used space for internal and external storage. */
class StorageWidgetProvider : AppWidgetProvider() {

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
            manager.getAppWidgetIds(ComponentName(context, StorageWidgetProvider::class.java))
                .forEach { updateWidget(context, manager, it) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_storage)
            bindVolume(
                views,
                path = Environment.getExternalStorageDirectory(),
                labelId = R.id.widget_storage_primary_label,
                barId = R.id.widget_storage_primary_bar,
                detailId = R.id.widget_storage_primary_detail,
                label = "Internal storage"
            )

            val secondaryDir = context.getExternalFilesDirs(null).getOrNull(1)
            if (secondaryDir != null) {
                views.setViewVisibility(R.id.widget_storage_secondary_group, View.VISIBLE)
                bindVolume(
                    views,
                    path = secondaryDir,
                    labelId = R.id.widget_storage_secondary_label,
                    barId = R.id.widget_storage_secondary_bar,
                    detailId = R.id.widget_storage_secondary_detail,
                    label = "External storage"
                )
            } else {
                views.setViewVisibility(R.id.widget_storage_secondary_group, View.GONE)
            }

            views.setOnClickPendingIntent(
                R.id.widget_storage_root,
                WidgetIntents.openDestination(context, OpenFileDestination.STORAGE_ANALYSIS, widgetId)
            )
            manager.updateAppWidget(widgetId, views)
        }

        private fun bindVolume(
            views: RemoteViews,
            path: File,
            labelId: Int,
            barId: Int,
            detailId: Int,
            label: String
        ) {
            val stats = runCatching { StatFs(path.absolutePath) }.getOrNull()
            val total = stats?.totalBytes ?: 0L
            val free = stats?.availableBytes ?: 0L
            val used = (total - free).coerceAtLeast(0L)
            val percent = if (total > 0L) ((used * 100L) / total).toInt().coerceIn(0, 100) else 0
            views.setTextViewText(labelId, label)
            views.setTextViewText(
                detailId,
                if (total > 0L) "${formatByteSize(used)} used • ${formatByteSize(free)} free"
                else "Unavailable"
            )
            views.setProgressBar(barId, 100, percent, false)
        }
    }
}
