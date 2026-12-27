package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.OpenFileDatabase
import com.example.core.database.isReadingListEligible
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.SettingsDataStore
import com.example.ui.OpenFileDestination
import com.example.ui.components.resolveEpubSwipeDelta
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Issues57And61Test {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- #57 ----

    @Test
    fun readingListEligible_acceptsOnlyPdfEpubDocxFiles() {
        assertTrue(isReadingListEligible("pdf", false))
        assertTrue(isReadingListEligible("EPUB", false))
        assertTrue(isReadingListEligible("docx", false))

        assertFalse(isReadingListEligible("pdf", true))
        assertFalse(isReadingListEligible("txt", false))
        assertFalse(isReadingListEligible("doc", false))
        assertFalse(isReadingListEligible("mp3", false))
        assertFalse(isReadingListEligible("zip", false))
    }

    @Test
    fun readingDestination_isPlacedDirectlyBelowBookmarksInOverview() {
        val entries = OpenFileDestination.entries
        val favIdx = entries.indexOf(OpenFileDestination.BOOKMARKS)
        val readingIdx = entries.indexOf(OpenFileDestination.READING)
        assertTrue(favIdx >= 0)
        assertEquals(favIdx + 1, readingIdx)
        assertEquals(entries[favIdx].section, entries[readingIdx].section)
    }

    @Test
    fun migration2To3_preservesBookmarksAndCreatesReadingItemsTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "migration_test_${System.nanoTime()}.db")
        try {
            val callback = object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `bookmarks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `providerType` TEXT NOT NULL,
                            `uriOrPath` TEXT NOT NULL,
                            `isDirectory` INTEGER NOT NULL,
                            `mimeType` TEXT,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO `bookmarks` (title, providerType, uriOrPath, isDirectory, mimeType, createdAt) " +
                            "VALUES ('Docs', 'LOCAL', '/sdcard/Documents', 1, 'inode/directory', 1000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbFile.absolutePath)
                    .callback(callback)
                    .build()
            )
            val writable = helper.writableDatabase
            OpenFileDatabase.MIGRATION_2_3.migrate(writable)

            writable.query("SELECT title, uriOrPath FROM bookmarks").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Docs", c.getString(0))
                assertEquals("/sdcard/Documents", c.getString(1))
            }

            writable.execSQL(
                """
                INSERT INTO `reading_items`
                    (title, providerType, uriOrPath, extension, mimeType, sizeBytes, lastPage, totalPages, progressPercent, isCompleted, addedAt, lastOpenedAt)
                VALUES ('Book.pdf', 'LOCAL', '/sdcard/Book.pdf', 'pdf', 'application/pdf', 2048, 5, 10, 50, 0, 100, 200)
                """.trimIndent()
            )
            writable.query("SELECT title, progressPercent FROM reading_items").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Book.pdf", c.getString(0))
                assertEquals(50, c.getInt(1))
            }
            helper.close()
        } finally {
            SQLiteDatabase.deleteDatabase(dbFile)
        }
    }

    // ---- #61 ----

    @Test
    fun resolveEpubSwipeDelta_matchesLtrAndRtlReadingDirections() {
        // LTR: swipe left (negative dx) advances (+1), swipe right (positive dx) goes back (-1)
        assertEquals(1, resolveEpubSwipeDelta(deltaX = -150f, isRtl = false))
        assertEquals(-1, resolveEpubSwipeDelta(deltaX = 150f, isRtl = false))
        assertEquals(0, resolveEpubSwipeDelta(deltaX = 0f, isRtl = false))

        // RTL: swipe right (positive dx) advances (+1), swipe left (negative dx) goes back (-1)
        assertEquals(1, resolveEpubSwipeDelta(deltaX = 150f, isRtl = true))
        assertEquals(-1, resolveEpubSwipeDelta(deltaX = -150f, isRtl = true))
        assertEquals(0, resolveEpubSwipeDelta(deltaX = 0f, isRtl = true))
    }

    @Test
    fun settingsDataStore_persistsGesturesEnabled() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val tempDir = createTempDirectory("gestures_prefs_test").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val ds = PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, "settings.preferences_pb")
            }
            val store = SettingsDataStore(ctx, ds)
            assertTrue(store.settingsFlow.first().gesturesEnabled)

            store.setGesturesEnabled(false)
            assertFalse(store.settingsFlow.first().gesturesEnabled)

            store.setGesturesEnabled(true)
            assertTrue(store.settingsFlow.first().gesturesEnabled)
        } finally {
            scope.cancel()
            tempDir.deleteRecursively()
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun settingsScreen_enableGesturesToggleInvokesCallback() {
        var latestValue: Boolean? = null
        composeRule.setContent {
            SettingsScreen(
                settings = AppSettingsState(gesturesEnabled = true),
                storedVaultSecretsCount = 0,
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onViewModeChange = {},
                onShowThumbnailsChange = {},
                onShowHiddenChange = {},
                onConfirmDeleteChange = {},
                onMoveToTrashChange = {},
                onVerifyChecksumChange = {},
                onClearPrivacyData = {},
                onMountSafFolder = {},
                onGesturesEnabledChange = { latestValue = it }
            )
        }

        // Search "gesture" to reveal the Gestures section & toggle Enable Gestures
        composeRule.onNodeWithTag("settings_search_input").performTextInput("gesture")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("toggle_enable_gestures"))
        composeRule.onNodeWithTag("toggle_enable_gestures").assertIsOn().performClick()
        assertEquals(false, latestValue)
    }
}
