package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * A home-screen widget pinned to one document or image, chosen through
 * [PinnedFileWidgetConfigActivity]. Images show a thumbnail, other files show
 * an extension badge; tapping always opens the file in OpenFile.
 */
class PinnedFileWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { updateWidget(appContext, appWidgetManager, it) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { clearPinnedFile(context, it) }
        super.onDeleted(context, appWidgetIds)
    }

    companion object {
        private const val PREFS = "pinned_file_widgets"
        private const val KEY_URI = "uri_"
        private const val KEY_NAME = "name_"
        private const val KEY_MIME = "mime_"
        private const val MAX_THUMB_PX = 384

        fun savePinnedFile(context: Context, widgetId: Int, uri: String, name: String, mime: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("$KEY_URI$widgetId", uri)
                .putString("$KEY_NAME$widgetId", name)
                .putString("$KEY_MIME$widgetId", mime)
                .apply()
        }

        fun clearPinnedFile(context: Context, widgetId: Int) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("$KEY_URI$widgetId")
                .remove("$KEY_NAME$widgetId")
                .remove("$KEY_MIME$widgetId")
                .apply()
        }

        fun updateAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, PinnedFileWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                ids.forEach { updateWidget(appContext, manager, it) }
            }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val uriString = prefs.getString("$KEY_URI$widgetId", null)
            val name = prefs.getString("$KEY_NAME$widgetId", null)
            val mime = prefs.getString("$KEY_MIME$widgetId", null).orEmpty()

            val views = RemoteViews(context.packageName, R.layout.widget_pinned_file)
            if (uriString.isNullOrBlank()) {
                views.setTextViewText(R.id.widget_pinned_name, "Tap to choose a file")
                views.setViewVisibility(R.id.widget_pinned_image, View.GONE)
                views.setViewVisibility(R.id.widget_pinned_badge, View.VISIBLE)
                views.setTextViewText(R.id.widget_pinned_badge, "+")
                manager.updateAppWidget(widgetId, views)
                return
            }

            val uri = Uri.parse(uriString)
            val displayName = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
            views.setTextViewText(R.id.widget_pinned_name, displayName)

            val thumbnail = if (mime.startsWith("image/")) loadThumbnail(context, uri) else null
            if (thumbnail != null) {
                views.setImageViewBitmap(R.id.widget_pinned_image, thumbnail)
                views.setViewVisibility(R.id.widget_pinned_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_pinned_badge, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_pinned_image, View.GONE)
                views.setViewVisibility(R.id.widget_pinned_badge, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_pinned_badge,
                    displayName.substringAfterLast('.', "").uppercase().take(4).ifBlank { "FILE" }
                )
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = uri
                type = mime.ifBlank { context.contentResolver.getType(uri) }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            views.setOnClickPendingIntent(
                R.id.widget_pinned_root,
                PendingIntent.getActivity(
                    context,
                    widgetId,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            manager.updateAppWidget(widgetId, views)
        }

        private fun loadThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_THUMB_PX && bounds.outHeight / (sample * 2) >= MAX_THUMB_PX) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()
    }
}
