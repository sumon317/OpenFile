package com.example.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns

/**
 * Configuration screen for [PinnedFileWidgetProvider]: launches the system
 * document picker, persists read access to the chosen URI and stores it for
 * the widget instance.
 */
class PinnedFileWidgetConfigActivity : Activity() {

    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val validIds = runCatching {
            AppWidgetManager.getInstance(this).getAppWidgetIds(
                android.content.ComponentName(this, PinnedFileWidgetProvider::class.java)
            )
        }.getOrNull()
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || validIds == null || widgetId !in validIds) {
            finish()
            return
        }
        // The launcher removes the widget unless the configuration reports success.
        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        )
        if (savedInstanceState == null) {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            runCatching { startActivityForResult(picker, REQUEST_PICK) }
                .onFailure { finish() }
        }
    }

    @Deprecated("Activity result API on a plain Activity; the picker contract is stable.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_PICK && resultCode == RESULT_OK) {
            val uri = data?.data
            val isSelfProvider = uri != null &&
                com.example.MainActivity.isSelfFileProviderUri(uri, packageName)
            if (uri != null && !isSelfProvider) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val name = queryDisplayName(uri)
                val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
                PinnedFileWidgetProvider.savePinnedFile(this, widgetId, uri.toString(), name, mime)
                val appContext = applicationContext
                Thread(
                    {
                        PinnedFileWidgetProvider.updateWidget(
                            appContext,
                            AppWidgetManager.getInstance(appContext),
                            widgetId
                        )
                    },
                    "openfile-widget-update"
                ).start()
                setResult(
                    RESULT_OK,
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                )
            }
        }
        finish()
    }

    private fun queryDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrBlank()) return name
                    }
                }
        }
        return uri.lastPathSegment.orEmpty().ifBlank { "Pinned file" }
    }

    companion object {
        private const val REQUEST_PICK = 1001
    }
}
