package com.example

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.example.widget.FavoritesWidgetProvider
import com.example.widget.FtpWidgetProvider
import com.example.widget.MusicWidgetProvider
import com.example.widget.PinnedFileWidgetProvider
import com.example.widget.StorageWidgetProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetSmokeTest {

    private fun inflate(context: Context, layoutId: Int) {
        RemoteViews(context.packageName, layoutId).apply(context, FrameLayout(context))
    }

    @Test
    fun allWidgetLayoutsInflate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        inflate(context, R.layout.widget_storage)
        inflate(context, R.layout.widget_ftp)
        inflate(context, R.layout.widget_favorites)
        inflate(context, R.layout.widget_pinned_file)
        inflate(context, R.layout.widget_music)
        inflate(context, R.layout.widget_quick_actions)
    }

    @Test
    fun providersUpdateWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AppWidgetManager.getInstance(context)
        val shadow = org.robolectric.Shadows.shadowOf(manager)
        StorageWidgetProvider.updateWidget(
            context, manager, shadow.createWidget(StorageWidgetProvider::class.java, R.layout.widget_storage)
        )
        FtpWidgetProvider.updateWidget(
            context, manager, shadow.createWidget(FtpWidgetProvider::class.java, R.layout.widget_ftp)
        )
        MusicWidgetProvider.updateWidget(
            context, manager, shadow.createWidget(MusicWidgetProvider::class.java, R.layout.widget_music)
        )
        PinnedFileWidgetProvider.updateWidget(
            context, manager, shadow.createWidget(PinnedFileWidgetProvider::class.java, R.layout.widget_pinned_file)
        )
        FavoritesWidgetProvider.updateWidget(
            context, manager, shadow.createWidget(FavoritesWidgetProvider::class.java, R.layout.widget_favorites), emptyList()
        )
    }
}
