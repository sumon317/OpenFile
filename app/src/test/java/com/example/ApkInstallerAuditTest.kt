package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.example.core.apps.AppManagerEngine
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.update.AppUpdateEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ApkInstallerAuditTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun createDummyApkFile(name: String = "sample.apk"): File {
        // Stage under the same cache subdir the app uses for APK installs so the
        // app-private file guard sees a legitimate path.
        val dir = File(context.cacheDir, "apk_install").apply { mkdirs() }
        return File(dir, name).apply {
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 4))
        }
    }

    private fun registerApkHandlerActivity(
        apkUri: Uri,
        packageName: String,
        className: String,
        isSystemApp: Boolean,
        action: String = Intent.ACTION_VIEW
    ) {
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val appInfo = ApplicationInfo().apply {
            this.packageName = packageName
            this.flags = if (isSystemApp) ApplicationInfo.FLAG_SYSTEM else 0
        }
        val activityInfo = ActivityInfo().apply {
            this.packageName = packageName
            this.name = className
            this.applicationInfo = appInfo
            this.enabled = true
            this.exported = true
        }
        val resolveInfo = ResolveInfo().apply {
            this.activityInfo = activityInfo
        }
        @Suppress("DEPRECATION")
        shadowPm.addResolveInfoForIntent(
            Intent(action).setDataAndType(apkUri, AppManagerEngine.APK_MIME_TYPE),
            resolveInfo
        )
    }

    private fun testContentUri(ctx: android.content.Context, apkFile: File): Uri =
        Uri.parse("content://${ctx.packageName}.fileprovider/cache_files/${apkFile.name}")

    @Test
    fun resolveSystemInstallerCandidates_excludesSelfAndPrefersSystemInstaller() {
        val apkFile = createDummyApkFile("rank_test.apk")
        val apkUri = testContentUri(context, apkFile)

        // Register self, a 3rd-party app, and Google's system PackageInstaller
        registerApkHandlerActivity(
            apkUri = apkUri,
            packageName = context.packageName,
            className = "${context.packageName}.SelfApkHandler",
            isSystemApp = false,
            action = Intent.ACTION_VIEW
        )
        registerApkHandlerActivity(
            apkUri = apkUri,
            packageName = "com.thirdparty.fileapp",
            className = "com.thirdparty.fileapp.ViewerActivity",
            isSystemApp = false,
            action = Intent.ACTION_VIEW
        )
        registerApkHandlerActivity(
            apkUri = apkUri,
            packageName = "com.google.android.packageinstaller",
            className = "com.android.packageinstaller.InstallStart",
            isSystemApp = true,
            action = Intent.ACTION_VIEW
        )
        @Suppress("DEPRECATION")
        registerApkHandlerActivity(
            apkUri = apkUri,
            packageName = "com.google.android.packageinstaller",
            className = "com.android.packageinstaller.InstallInstalling",
            isSystemApp = true,
            action = Intent.ACTION_INSTALL_PACKAGE
        )

        val candidates = AppManagerEngine.resolveSystemInstallerCandidates(context, apkUri)
        assertTrue(candidates.isNotEmpty())
        assertTrue(candidates.none { it.component.packageName == context.packageName })

        val winner = candidates.first()
        assertEquals("com.google.android.packageinstaller", winner.component.packageName)
        assertEquals(Intent.ACTION_VIEW, winner.action)
        assertTrue(winner.isSystemApp)
    }

    @Test
    fun launchSystemInstallerForFile_requestsUnknownSourcesPermissionFirst() {
        val apkFile = createDummyApkFile("perm_gate.apk")
        Shadows.shadowOf(context.packageManager).setCanRequestPackageInstalls(false)

        val result = AppManagerEngine.launchSystemInstallerForFile(context, apkFile)
        assertTrue(result.isSuccess)
        assertEquals(AppManagerEngine.ApkInstallLaunchOutcome.PermissionRequired, result.getOrNull())

        val startedIntent = Shadows.shadowOf(context).nextStartedActivity
        assertNotNull(startedIntent)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, startedIntent.action)
        assertEquals(Uri.parse("package:${context.packageName}"), startedIntent.data)
    }

    @Test
    fun launchSystemInstallerForFile_targetsExplicitSystemInstallerActivity() {
        val apkFile = createDummyApkFile("direct_install.apk")
        Shadows.shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        registerApkHandlerActivity(
            apkUri = testContentUri(context, apkFile),
            packageName = "com.google.android.packageinstaller",
            className = "com.android.packageinstaller.InstallStart",
            isSystemApp = true,
            action = Intent.ACTION_VIEW
        )

        val result = AppManagerEngine.launchSystemInstallerForFile(
            context = context,
            apkFile = apkFile,
            apkUriProvider = ::testContentUri
        )
        assertTrue(result.isSuccess)
        assertEquals(
            AppManagerEngine.ApkInstallLaunchOutcome.Launched("activity:com.google.android.packageinstaller"),
            result.getOrNull()
        )

        val launched = Shadows.shadowOf(context).nextStartedActivity
        assertNotNull(launched)
        assertEquals(Intent.ACTION_VIEW, launched.action)
        assertEquals("com.google.android.packageinstaller", launched.component?.packageName)
        assertEquals(AppManagerEngine.APK_MIME_TYPE, launched.type)
        assertTrue((launched.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue((launched.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun launchSystemInstallerForFile_fallsBackToPackageInstallerSessionWhenNoActivityMatches() {
        val apkFile = createDummyApkFile("session_fallback.apk")
        Shadows.shadowOf(context.packageManager).setCanRequestPackageInstalls(true)

        val result = AppManagerEngine.launchSystemInstallerForFile(
            context = context,
            apkFile = apkFile,
            apkUriProvider = ::testContentUri
        )
        assertTrue("Expected session fallback success, got $result", result.isSuccess)
        val outcome = result.getOrNull() as? AppManagerEngine.ApkInstallLaunchOutcome.Launched
        assertNotNull(outcome)
        assertTrue(outcome!!.method.startsWith("session:"))
        assertFalse(context.packageManager.packageInstaller.mySessions.isEmpty())
    }

    @Test
    fun installApkReference_supportsSafBackedApkAndUpdateEngineUsesSystemInstaller() = runBlocking {
        val stagedApk = createDummyApkFile("saf_backed.apk")
        Shadows.shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        registerApkHandlerActivity(
            apkUri = testContentUri(context, stagedApk),
            packageName = "com.android.packageinstaller",
            className = "com.android.packageinstaller.InstallStart",
            isSystemApp = true,
            action = Intent.ACTION_VIEW
        )

        val engine = AppManagerEngine(context, LocalFileSystemProvider(context))
        val safRef = FileReference(
            providerType = ProviderType.SAF,
            uriOrPath = "content://com.android.externalstorage.documents/document/primary%3Asaf_backed.apk",
            displayName = "saf_backed.apk",
            parentUriOrPath = null,
            isDirectory = false,
            sizeBytes = stagedApk.length(),
            mimeType = AppManagerEngine.APK_MIME_TYPE,
            metadata = mapOf("localBackingPath" to stagedApk.absolutePath)
        )

        val resolvedStaged = engine.stageApkFromReference(safRef)
        assertEquals(stagedApk.absolutePath, resolvedStaged.absolutePath)

        val directLaunch = AppManagerEngine.launchSystemInstallerForFile(
            context = context,
            apkFile = resolvedStaged,
            apkUriProvider = ::testContentUri
        )
        assertTrue(directLaunch.isSuccess)
        assertEquals(
            AppManagerEngine.ApkInstallLaunchOutcome.Launched("activity:com.android.packageinstaller"),
            directLaunch.getOrNull()
        )

        val launchedIntent = Shadows.shadowOf(context).nextStartedActivity
        assertNotNull(launchedIntent)
        assertEquals("com.android.packageinstaller", launchedIntent.component?.packageName)

        val updateEngine = AppUpdateEngine(context)
        val updateResult = updateEngine.launchPackageInstaller(stagedApk)
        assertTrue("Expected AppUpdateEngine install to succeed via system installer or session fallback", updateResult.isSuccess)
    }
}
