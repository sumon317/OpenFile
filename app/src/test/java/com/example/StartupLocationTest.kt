package com.example

import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.StartupLocationMode
import com.example.core.datastore.StartupLocationResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartupLocationTest {

    @Test
    fun defaultsKeepHomePageAsStartupLocation() {
        val defaults = AppSettingsState()
        assertEquals(StartupLocationMode.HOME, defaults.startupLocationMode)
        assertEquals("", defaults.lastOpenedFolderPath)
        assertEquals("", defaults.customStartupFolderPath)
    }

    @Test
    fun homeModeAlwaysReturnsNull() {
        val resolved = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.HOME,
            lastOpenedPath = "/storage/emulated/0/Download",
            customPath = "/storage/emulated/0/Documents",
            isReadableDir = { true }
        )
        assertNull(resolved)
    }

    @Test
    fun lastOpenedFolderResolvesWhenReadableAndFallsBackToHomeWhenMissing() {
        val valid = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.LAST_OPENED_FOLDER,
            lastOpenedPath = " /storage/emulated/0/Books ",
            customPath = "",
            isReadableDir = { it == "/storage/emulated/0/Books" }
        )
        assertEquals("/storage/emulated/0/Books", valid)

        // Deleted or unmounted folder safely falls back to null (Home Page)
        val missing = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.LAST_OPENED_FOLDER,
            lastOpenedPath = "/storage/SDCARD-REMOVED/Movies",
            customPath = "",
            isReadableDir = { false }
        )
        assertNull(missing)
    }

    @Test
    fun customFolderResolvesWhenReadableAndFallsBackWhenEmptyOrUnreadable() {
        val valid = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.CUSTOM_FOLDER,
            lastOpenedPath = "/storage/emulated/0/Download",
            customPath = "/storage/emulated/0/Projects",
            isReadableDir = { it == "/storage/emulated/0/Projects" }
        )
        assertEquals("/storage/emulated/0/Projects", valid)

        val empty = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.CUSTOM_FOLDER,
            lastOpenedPath = "/storage/emulated/0/Download",
            customPath = "   ",
            isReadableDir = { true }
        )
        assertNull(empty)

        val unreadable = StartupLocationResolver.resolveStartupDirectory(
            mode = StartupLocationMode.CUSTOM_FOLDER,
            lastOpenedPath = "/storage/emulated/0/Download",
            customPath = "/storage/emulated/0/RemovedDir",
            isReadableDir = { false }
        )
        assertNull(unreadable)
    }
}
