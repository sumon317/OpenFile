package com.example.core.apps

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.model.ApkArchiveInfo
import com.example.core.model.FileReference
import com.example.core.model.InstalledAppInfo
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Progress of a multi-app APK export, surfaced by the Applications screen. */
data class AppApkExportProgress(
    val completed: Int,
    val total: Int,
    val currentApp: String,
    val failedCount: Int = 0,
    val skippedCount: Int = 0,
    val etaSeconds: Long? = null
)

/**
 * Manages installed application discovery, APK metadata inspection, APK sharing,
 * and native Android PackageInstaller invocation.
 * Implements a resilient two-tier discovery strategy: combines `getInstalledPackages`
 * with `<queries>` launcher intent resolution so it works even under strict package visibility.
 */
class AppManagerEngine(
    private val context: Context,
    private val localProvider: LocalFileSystemProvider
) {

    suspend fun loadInstalledApps(includeSystemApps: Boolean): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val discoveredPackages = LinkedHashMap<String, PackageInfo>()

        // Tier 1: Direct package query
        runCatching {
            val allPackages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
            for (pkg in allPackages) {
                discoveredPackages[pkg.packageName] = pkg
            }
        }

        // Tier 2: Fallback via <queries> ACTION_MAIN + CATEGORY_LAUNCHER
        runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            for (ri in resolveInfos) {
                val pkgName = ri.activityInfo?.packageName ?: continue
                if (pkgName !in discoveredPackages) {
                    runCatching {
                        val pkgInfo = pm.getPackageInfo(pkgName, 0)
                        discoveredPackages[pkgName] = pkgInfo
                    }
                }
            }
        }

        discoveredPackages.values.mapNotNull { pkg ->
            val appInfo = pkg.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystemApps && isSystem) return@mapNotNull null

            val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                .getOrDefault(pkg.packageName)
            val sourceDir = appInfo.sourceDir ?: ""
            val apkFile = if (sourceDir.isNotEmpty()) File(sourceDir) else null
            val apkSize = apkFile?.length() ?: 0L
            val canShare = apkFile != null && apkFile.canRead()
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkg.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkg.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 24

            InstalledAppInfo(
                appName = label,
                packageName = pkg.packageName,
                versionName = pkg.versionName ?: "1.0",
                versionCode = vCode,
                apkPath = sourceDir,
                apkSizeBytes = apkSize,
                firstInstallTimeMs = pkg.firstInstallTime,
                lastUpdateTimeMs = pkg.lastUpdateTime,
                isSystemApp = isSystem,
                targetSdk = appInfo.targetSdkVersion,
                minSdk = minSdk,
                canShareApk = canShare,
                hasSplitApks = !appInfo.splitSourceDirs.isNullOrEmpty()
            )
        }.sortedBy { it.appName.lowercase() }
    }

    /**
     * Inspects an uninstalled `.apk` file on local storage using `getPackageArchiveInfo`.
     */
    suspend fun inspectApkFile(apkFile: File): Result<ApkArchiveInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val flags = PackageManager.GET_PERMISSIONS
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            } ?: throw IllegalArgumentException("Not a valid Android APK package: ${apkFile.name}")

            val appInfo = pkgInfo.applicationInfo
            appInfo?.sourceDir = apkFile.absolutePath
            appInfo?.publicSourceDir = apkFile.absolutePath

            val appLabel = appInfo?.let {
                runCatching { pm.getApplicationLabel(it).toString() }.getOrNull()
            } ?: pkgInfo.packageName

            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                appInfo?.minSdkVersion ?: 24
            } else 24

            ApkArchiveInfo(
                appName = appLabel,
                packageName = pkgInfo.packageName,
                versionName = pkgInfo.versionName ?: "1.0",
                versionCode = vCode,
                minSdk = minSdk,
                targetSdk = appInfo?.targetSdkVersion ?: 34,
                requestedPermissions = pkgInfo.requestedPermissions?.toList() ?: emptyList(),
                fileReference = localProvider.toFileReference(apkFile)
            )
        }
    }

    fun launchApp(packageName: String): Result<Unit> = runCatching {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: throw IllegalStateException("Application '$packageName' does not expose a launchable activity.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    }

    fun openSystemAppInfo(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareApkOrFile(file: File, mimeType: String = "application/vnd.android.package-archive"): Result<Unit> = runCatching {
        val uri = resolveShareableUri(context, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /**
     * Shares multiple files simultaneously using `Intent.ACTION_SEND_MULTIPLE`.
     */
    fun shareMultipleFiles(files: List<File>, mimeType: String = "*/*"): Result<Unit> = runCatching {
        if (files.isEmpty()) return@runCatching
        if (files.size == 1) {
            shareApkOrFile(files.first(), mimeType).getOrThrow()
            return@runCatching
        }
        val uris = ArrayList<Uri>(files.size)
        for (f in files) {
            uris.add(resolveShareableUri(context, f))
        }
        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${files.size} items").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /**
     * Backs up the installed APKs of [packageName] into [targetDir].
     * Single-APK apps are copied as `<label>_v<version>.apk`; apps installed from
     * splits are packed as `<label>_v<version>.apks` (zip) so every split survives.
     */
    suspend fun backupInstalledApp(
        packageName: String,
        targetDir: File,
        conflictResolution: com.example.core.model.ConflictResolution = com.example.core.model.ConflictResolution.KEEP_BOTH
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            val label = pm.getApplicationLabel(appInfo).toString()
            val versionName = runCatching {
                pm.getPackageInfo(packageName, 0).versionName
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "unknown"
            val baseName = "${sanitizeBackupName(label)}_v${sanitizeBackupName(versionName)}"

            if (!targetDir.exists() && !targetDir.mkdirs()) {
                throw IllegalStateException("Cannot create backup folder: ${targetDir.absolutePath}")
            }
            if (!targetDir.isDirectory || !targetDir.canWrite()) {
                throw IllegalStateException("Backup folder is not writable: ${targetDir.absolutePath}")
            }

            val sourceApks = buildList {
                appInfo.sourceDir?.let { add(File(it)) }
                appInfo.splitSourceDirs?.forEach { add(File(it)) }
            }.filter { it.exists() && it.isFile }
                .distinctBy { it.absolutePath }

            if (sourceApks.isEmpty()) {
                throw IllegalStateException("No installed APK files found for $packageName")
            }

            val isSplit = sourceApks.size > 1
            val ext = if (isSplit) "apks" else "apk"
            val primary = File(targetDir, "$baseName.$ext")
            val out = when {
                !primary.exists() -> primary
                conflictResolution == com.example.core.model.ConflictResolution.SKIP -> return@runCatching emptyList()
                conflictResolution == com.example.core.model.ConflictResolution.OVERWRITE -> primary
                else -> com.example.core.security.FilePasswordEngine.resolveNonCollidingFile(targetDir, "$baseName.$ext")
            }
            val tmp = File(targetDir, ".${out.name}_${java.util.UUID.randomUUID().toString().take(8)}.tmp")
            val backup = if (out.exists() && conflictResolution == com.example.core.model.ConflictResolution.OVERWRITE) {
                File(targetDir, ".${out.name}.bak_${java.util.UUID.randomUUID().toString().take(8)}")
            } else null

            try {
                if (!isSplit) {
                    sourceApks.first().copyTo(tmp, overwrite = true)
                } else {
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { zip ->
                        // Split APKs are already zip-compressed; avoid burning CPU re-deflating.
                        zip.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
                        sourceApks.forEach { apk ->
                            zip.putNextEntry(ZipEntry(apk.name))
                            apk.inputStream().use { input -> input.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
                val movedOld = if (backup != null && out.exists()) out.renameTo(backup) else false
                if (!tmp.renameTo(out)) {
                    try {
                        tmp.copyTo(out, overwrite = true)
                        tmp.delete()
                        if (movedOld) backup?.delete()
                    } catch (copyErr: Throwable) {
                        if (movedOld && backup?.exists() == true) backup.renameTo(out)
                        throw copyErr
                    }
                } else if (movedOld) {
                    backup?.delete()
                }
                listOf(out)
            } catch (e: Throwable) {
                runCatching { tmp.delete() }
                throw e
            }
        }
    }

    /**
     * Stages a local readable [File] for any APK [FileReference] (local path, local backing file,
     * SAF document URI, or MediaStore URI) so native package inspection and the system installer
     * always receive a clean, seekable local file.
     */
    suspend fun stageApkFromReference(item: FileReference): File = withContext(Dispatchers.IO) {
        val localBacking = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let(::File)
        if (localBacking != null && localBacking.exists() && localBacking.isFile && localBacking.length() > 0L) {
            if (isBlockedAppPrivateFile(context, localBacking)) {
                throw SecurityException("Refusing to stage APK from app-private directory.")
            }
            return@withContext localBacking
        }
        if (item.providerType == ProviderType.LOCAL) {
            val directFile = File(item.uriOrPath)
            if (directFile.exists() && directFile.isFile && directFile.length() > 0L) {
                if (isBlockedAppPrivateFile(context, directFile)) {
                    throw SecurityException("Refusing to stage APK from app-private directory.")
                }
                return@withContext directFile
            }
        }
        val uri = Uri.parse(item.uriOrPath)
        val uriPath = uri.path
        if (uri.scheme.equals("file", ignoreCase = true) && !uriPath.isNullOrBlank()) {
            val schemeFile = File(uriPath)
            if (isBlockedAppPrivateFile(context, schemeFile)) {
                throw SecurityException("Refusing to stage APK from app-private directory.")
            }
            if (schemeFile.exists() && schemeFile.isFile && schemeFile.length() > 0L) {
                return@withContext schemeFile
            }
        }
        val cacheDir = prepareApkStagingDir(context)
        val safeName = item.displayName
            .ifBlank { "staged_package.apk" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trimStart('.')
            .take(100)
            .let { if (it.lowercase().endsWith(".apk")) it else "$it.apk" }
        val stagedFile = File(cacheDir, "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}_$safeName")
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open APK stream for ${item.displayName}")
        val maxApkBytes = 500L * 1024L * 1024L
        try {
            inputStream.use { input ->
                stagedFile.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > maxApkBytes) {
                            throw SecurityException("APK staging aborted: exceeded maximum allowed size of 500 MB.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching { stagedFile.delete() }
            throw t
        }
        require(stagedFile.exists() && stagedFile.length() > 0L) {
            "Staged APK file is empty for ${item.displayName}"
        }
        stagedFile
    }

    /**
     * Resolves and launches Android's normal System Package Installer for [item],
     * staging SAF/MediaStore content URIs locally when required.
     */
    suspend fun installApkReference(item: FileReference): Result<ApkInstallLaunchOutcome> = runCatching {
        val stagedFile = stageApkFromReference(item)
        launchSystemInstallerForFile(context, stagedFile).getOrThrow()
    }

    /**
     * Triggers Android's native PackageInstaller for [apkFile]. Never attempts silent installation.
     */
    fun installApkFile(apkFile: File): Result<ApkInstallLaunchOutcome> =
        launchSystemInstallerForFile(context, apkFile)

    /**
     * Triggers Android's native PackageInstaller for [apkFile]. Never attempts silent installation.
     */
    fun installApkWithSystemInstaller(apkFile: File): Result<Unit> =
        installApkFile(apkFile).map { Unit }

    sealed class ApkInstallLaunchOutcome {
        data class Launched(val method: String) : ApkInstallLaunchOutcome()
        data object PermissionRequired : ApkInstallLaunchOutcome()
    }

    data class ResolvedApkInstallerCandidate(
        val action: String,
        val component: ComponentName,
        val isSystemApp: Boolean,
        val score: Int
    )

    companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** Keeps APK backup file names filesystem-safe. */
        fun sanitizeBackupName(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { "app" }

        private val KNOWN_SYSTEM_INSTALLER_PACKAGES = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.miui.global.packageinstaller",
            "com.oplus.appdetail",
            "com.coloros.appdetail",
            "com.vivo.appdetail",
            "com.huawei.appmarket"
        )

        fun canRequestPackageInstalls(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
            } else {
                true
            }
        }

        fun openInstallUnknownAppsSettings(context: Context) {
            val packageUri = Uri.parse("package:${context.packageName}")
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }

        private fun prepareApkStagingDir(context: Context): File {
            val dir = File(context.cacheDir, "apk_install").apply { mkdirs() }
            val cutoffMs = System.currentTimeMillis() - 15L * 60L * 1000L
            dir.listFiles()?.forEach { child ->
                if (child.isFile && child.lastModified() < cutoffMs) {
                    runCatching { child.delete() }
                }
            }
            return dir
        }

        private fun prepareShareStagingDir(context: Context): File {
            val dir = File(context.cacheDir, "shared_files").apply { mkdirs() }
            val cutoffMs = System.currentTimeMillis() - 30L * 60L * 1000L
            dir.listFiles()?.forEach { child ->
                if (child.isFile && child.lastModified() < cutoffMs) {
                    runCatching { child.delete() }
                }
            }
            return dir
        }

        /**
         * Resolves a safe `content://` FileProvider URI for sharing or opening [file] with external apps.
         * Never falls back to `Uri.fromFile`, which throws `FileUriExposedException` on Android 7.0+.
         */
        internal fun isBlockedAppPrivateFile(context: Context, file: File): Boolean {
            val canonicalFile = runCatching { file.canonicalPath }.getOrNull() ?: return true
            val dataDir = runCatching { File(context.applicationInfo.dataDir).canonicalPath }.getOrNull() ?: return true
            val dataPrefix = dataDir.trimEnd(File.separatorChar) + File.separator
            if (canonicalFile != dataDir && !canonicalFile.startsWith(dataPrefix)) {
                return false
            }
            val allowedCacheSubdirs = listOf("shared_files", "shared_open", "apk_install", "updates", "archive_preview", "opened_externally", "root_staged", "shizuku_staged")
            val cacheCanonical = runCatching { context.cacheDir.canonicalPath }.getOrNull() ?: return true
            return allowedCacheSubdirs.none { sub ->
                val subCanonical = runCatching { File(cacheCanonical, sub).canonicalPath }.getOrNull() ?: return@none false
                val subPrefix = subCanonical.trimEnd(File.separatorChar) + File.separator
                canonicalFile == subCanonical || canonicalFile.startsWith(subPrefix)
            }
        }

        fun resolveShareableUri(context: Context, file: File): Uri {
            if (isBlockedAppPrivateFile(context, file)) {
                throw SecurityException("Refusing to share app-private internal file.")
            }
            val authority = "${context.packageName}.fileprovider"
            return runCatching {
                FileProvider.getUriForFile(context, authority, file)
            }.getOrElse {
                stageFileForShareProvider(context, file)
            }.let { candidateUri ->
                // Avoid exposing <root-path> URIs (/root/...) to external apps/installers because
                // Android 11+ OEM FUSE layers frequently reject reads on root-path URIs.
                if (candidateUri.path?.startsWith("/root/") == true) {
                    runCatching { stageFileForShareProvider(context, file) }.getOrDefault(candidateUri)
                } else {
                    candidateUri
                }
            }
        }

        private fun stageFileForShareProvider(context: Context, file: File): Uri {
            if (isBlockedAppPrivateFile(context, file)) {
                throw SecurityException("Refusing to stage app-private internal file for sharing.")
            }
            val authority = "${context.packageName}.fileprovider"
            val stagingDir = prepareShareStagingDir(context)
            val safeName = file.name
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .take(100)
                .ifBlank { "shared_file" }
            val staged = File(stagingDir, "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}_$safeName")
            if (staged.canonicalFile != file.canonicalFile) {
                file.copyTo(staged, overwrite = true)
            }
            return FileProvider.getUriForFile(context, authority, staged)
        }

        fun resolveApkUriForSystemInstaller(context: Context, apkFile: File): Uri {
            if (isBlockedAppPrivateFile(context, apkFile)) {
                throw SecurityException("Refusing to expose app-private file to package installer.")
            }
            val authority = "${context.packageName}.fileprovider"
            // Always stage into app cache (<cache-path>) with a clean ASCII .apk filename when
            // possible so OEM PackageInstallers (ColorOS, MIUI, OneUI, Pixel Android 14-16)
            // never fail with "Problem parsing the package" due to external-path/root-path FUSE
            // restrictions or special characters in filenames.
            val stagedFile = runCatching {
                val stagingDir = prepareApkStagingDir(context)
                val canonicalStagingDir = stagingDir.canonicalFile
                val canonicalApk = apkFile.canonicalFile
                if (canonicalApk.parentFile == canonicalStagingDir && apkFile.name.endsWith(".apk", ignoreCase = true)) {
                    apkFile
                } else {
                    val baseSafe = apkFile.nameWithoutExtension
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        .trimStart('.')
                        .take(80)
                        .ifBlank { "staged_install" }
                    val staged = File(stagingDir, "${baseSafe}_${apkFile.length()}_${apkFile.lastModified()}.apk")
                    if (!staged.exists() || staged.length() != apkFile.length()) {
                        apkFile.copyTo(staged, overwrite = true)
                    }
                    staged
                }
            }.getOrDefault(apkFile)

            return runCatching {
                FileProvider.getUriForFile(context, authority, stagedFile)
            }.getOrElse {
                FileProvider.getUriForFile(context, authority, apkFile)
            }
        }

        fun resolveSystemInstallerCandidates(
            context: Context,
            apkUri: Uri
        ): List<ResolvedApkInstallerCandidate> {
            val pm = context.packageManager
            val seen = HashSet<String>()
            val results = mutableListOf<ResolvedApkInstallerCandidate>()

            @Suppress("DEPRECATION")
            val actions = listOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)
            for (action in actions) {
                val probe = Intent(action).apply {
                    setDataAndType(apkUri, APK_MIME_TYPE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                @Suppress("DEPRECATION")
                val matches = runCatching {
                    pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrDefault(emptyList()).ifEmpty {
                    runCatching { pm.queryIntentActivities(probe, 0) }.getOrDefault(emptyList())
                }

                for (resolveInfo in matches) {
                    val activityInfo = resolveInfo.activityInfo ?: continue
                    val pkg = activityInfo.packageName ?: continue
                    val cls = activityInfo.name ?: continue
                    if (pkg == context.packageName) continue
                    if (!activityInfo.enabled) continue

                    val key = "$action|$pkg|$cls"
                    if (!seen.add(key)) continue

                    val appFlags = activityInfo.applicationInfo?.flags ?: 0
                    val isSystem = (appFlags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                    // Never hand the user's APK (or a read grant) to an arbitrary third-party
                    // handler: only system components or packages holding INSTALL_PACKAGES.
                    val holdsInstallPermission = runCatching {
                        pm.checkPermission(android.Manifest.permission.INSTALL_PACKAGES, pkg) == PackageManager.PERMISSION_GRANTED
                    }.getOrDefault(false)
                    if (!isSystem && !holdsInstallPermission) continue
                    var score = 0
                    if (pkg in KNOWN_SYSTEM_INSTALLER_PACKAGES) score += 1000
                    if (isSystem) score += 500
                    if (action == Intent.ACTION_VIEW) score += 100

                    results += ResolvedApkInstallerCandidate(
                        action = action,
                        component = ComponentName(pkg, cls),
                        isSystemApp = isSystem,
                        score = score
                    )
                }
            }

            return results.sortedByDescending { it.score }
        }

        fun buildTargetedInstallIntent(
            action: String,
            apkUri: Uri,
            component: ComponentName?
        ): Intent {
            return Intent(action).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                clipData = android.content.ClipData.newRawUri("apk", apkUri)
                if (component != null) {
                    this.component = component
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                @Suppress("DEPRECATION")
                if (action == Intent.ACTION_INSTALL_PACKAGE) {
                    putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                }
            }
        }

        /**
         * Builds a resilient external ACTION_VIEW (or Chooser) intent with ClipData, explicit
         * read URI grants to every resolved non-self handler, MIME widening fallback, and
         * exclusion of OpenFile's own MainActivity so the user never gets stuck in a self-loop.
         */
        fun buildExternalOpenIntent(
            context: Context,
            uri: Uri,
            mimeType: String,
            displayName: String,
            forceChooser: Boolean = true,
            excludeSelf: Boolean = true,
            candidateMimeTypesOverride: List<String>? = null,
            allowWildcardAnyFallback: Boolean = true
        ): Intent {
            val pm = context.packageManager
            val normalizedMime = mimeType.ifBlank { "*/*" }
            val candidateMimes = candidateMimeTypesOverride?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
                ?: buildList {
                    add(normalizedMime)
                    if (com.example.core.media.isPlaylistFile(displayName.substringAfterLast('.', ""), normalizedMime)) {
                        listOf(
                            "audio/x-mpegurl",
                            "audio/mpegurl",
                            "application/vnd.apple.mpegurl",
                            "application/x-mpegurl"
                        ).forEach { playlistMime ->
                            if (none { it.equals(playlistMime, ignoreCase = true) }) {
                                add(playlistMime)
                            }
                        }
                    }
                    val wildcard = when {
                        normalizedMime.startsWith("video/", ignoreCase = true) -> "video/*"
                        normalizedMime.startsWith("audio/", ignoreCase = true) -> "audio/*"
                        normalizedMime.startsWith("image/", ignoreCase = true) -> "image/*"
                        normalizedMime.startsWith("text/", ignoreCase = true) -> "text/*"
                        else -> null
                    }
                    if (wildcard != null && !wildcard.equals(normalizedMime, ignoreCase = true)) {
                        add(wildcard)
                    }
                    if (allowWildcardAnyFallback &&
                        normalizedMime != "*/*" &&
                        !normalizedMime.equals(APK_MIME_TYPE, ignoreCase = true) &&
                        !normalizedMime.equals("application/epub+zip", ignoreCase = true)
                    ) {
                        add("*/*")
                    }
                }

            var chosenMime = normalizedMime
            var externalMatches: List<android.content.pm.ResolveInfo> = emptyList()
            for (candidateMime in candidateMimes) {
                val probe = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, candidateMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val resolved = runCatching {
                    pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrDefault(emptyList()).filter { info ->
                    val pkg = info.activityInfo?.packageName
                    !pkg.isNullOrBlank() && (!excludeSelf || pkg != context.packageName)
                }
                if (resolved.isNotEmpty()) {
                    chosenMime = candidateMime
                    externalMatches = resolved
                    break
                }
            }

            if (externalMatches.isEmpty() &&
                (normalizedMime.equals("application/epub+zip", ignoreCase = true) || !allowWildcardAnyFallback)
            ) {
                throw android.content.ActivityNotFoundException("No app installed for MIME category '$normalizedMime' ($displayName)")
            }

            // Rely on ClipData + FLAG_GRANT_READ_URI_PERMISSION on the launched Intent/chooser so
            // Android grants read access exclusively to the single target app the user selects,
            // rather than pre-granting persistent URI access to every installed handler.
            if (uri.scheme.equals("content", ignoreCase = true) && !forceChooser && externalMatches.size == 1) {
                externalMatches.firstOrNull()?.activityInfo?.packageName?.let { singlePkg ->
                    runCatching {
                        context.grantUriPermission(singlePkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            }

            val baseIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, chosenMime)
                clipData = android.content.ClipData.newRawUri(displayName.ifBlank { "file" }, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

            if (!forceChooser) {
                if (excludeSelf && externalMatches.size == 1) {
                    val ai = externalMatches.first().activityInfo
                    if (ai != null && !ai.packageName.isNullOrBlank() && !ai.name.isNullOrBlank()) {
                        baseIntent.component = ComponentName(ai.packageName, ai.name)
                        return baseIntent
                    }
                }
                if (excludeSelf && externalMatches.size > 1) {
                    val defaultResolved = runCatching {
                        pm.resolveActivity(baseIntent, PackageManager.MATCH_DEFAULT_ONLY)
                    }.getOrNull()?.activityInfo?.packageName
                    val isExternalDefault = !defaultResolved.isNullOrBlank() &&
                        defaultResolved != context.packageName &&
                        defaultResolved != "android"
                    if (isExternalDefault) {
                        return baseIntent
                    }
                    // Wrap in chooser so EXTRA_EXCLUDE_COMPONENTS keeps OpenFile out of its own
                    // disambiguation sheet (otherwise selecting OpenFile triggers self-FileProvider block).
                    return Intent.createChooser(baseIntent, "Open $displayName").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        if (context !is android.app.Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            putExtra(
                                Intent.EXTRA_EXCLUDE_COMPONENTS,
                                arrayOf(ComponentName(context.packageName, "com.example.MainActivity"))
                            )
                        }
                    }
                }
                return baseIntent
            }

            return Intent.createChooser(baseIntent, "Open $displayName").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (excludeSelf && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    putExtra(
                        Intent.EXTRA_EXCLUDE_COMPONENTS,
                        arrayOf(ComponentName(context.packageName, "com.example.MainActivity"))
                    )
                }
            }
        }

        fun launchExternalOpenIntent(
            context: Context,
            uri: Uri,
            mimeType: String,
            displayName: String,
            forceChooser: Boolean = true,
            excludeSelf: Boolean = true,
            candidateMimeTypesOverride: List<String>? = null,
            allowWildcardAnyFallback: Boolean = true
        ): Result<Unit> = runCatching {
            val intent = buildExternalOpenIntent(
                context = context,
                uri = uri,
                mimeType = mimeType,
                displayName = displayName,
                forceChooser = forceChooser,
                excludeSelf = excludeSelf,
                candidateMimeTypesOverride = candidateMimeTypesOverride,
                allowWildcardAnyFallback = allowWildcardAnyFallback
            )
            context.startActivity(intent)
        }

        fun commitPackageInstallerSession(context: Context, apkFile: File): Int {
            val packageInstaller = context.packageManager.packageInstaller
            val sizeBytes = apkFile.length().takeIf { it > 0L } ?: -1L
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                if (sizeBytes > 0L) setSize(sizeBytes)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            try {
                session.openWrite("base.apk", 0L, sizeBytes).use { out ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                    session.fsync(out)
                }
                val callbackIntent = Intent(context, ApkInstallSessionReceiver::class.java).apply {
                    `package` = context.packageName
                }
                val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val statusIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    piFlags
                )
                session.commit(statusIntent.intentSender)
                return sessionId
            } catch (t: Throwable) {
                runCatching { session.abandon() }
                throw t
            } finally {
                runCatching { session.close() }
            }
        }

        fun launchSystemInstallerForFile(
            context: Context,
            apkFile: File,
            apkUriProvider: (Context, File) -> Uri = ::resolveApkUriForSystemInstaller
        ): Result<ApkInstallLaunchOutcome> = runCatching {
            require(apkFile.exists() && apkFile.isFile && apkFile.length() > 0L) {
                "APK file not found or empty: ${apkFile.absolutePath}"
            }
            if (!canRequestPackageInstalls(context)) {
                openInstallUnknownAppsSettings(context)
                return@runCatching ApkInstallLaunchOutcome.PermissionRequired
            }

            var lastLaunchError: Throwable? = null
            val apkUriAttempt = runCatching { apkUriProvider(context, apkFile) }
            apkUriAttempt.onFailure { lastLaunchError = it }

            apkUriAttempt.getOrNull()?.let { apkUri ->
                val candidates = resolveSystemInstallerCandidates(context, apkUri)
                for (candidate in candidates) {
                    val targetPkg = candidate.component.packageName
                    val attempt = runCatching {
                        runCatching {
                            context.grantUriPermission(targetPkg, apkUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val installIntent = buildTargetedInstallIntent(
                            action = candidate.action,
                            apkUri = apkUri,
                            component = candidate.component
                        )
                        context.startActivity(installIntent)
                    }
                    if (attempt.isSuccess) {
                        return@runCatching ApkInstallLaunchOutcome.Launched(
                            "activity:$targetPkg"
                        )
                    }
                    runCatching {
                        context.revokeUriPermission(targetPkg, apkUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    lastLaunchError = attempt.exceptionOrNull()
                }
            }

            val sessionAttempt = runCatching {
                val sessionId = commitPackageInstallerSession(context, apkFile)
                ApkInstallLaunchOutcome.Launched("session:$sessionId")
            }
            sessionAttempt.getOrElse { sessionErr ->
                throw (lastLaunchError ?: sessionErr)
            }
        }
    }
}
