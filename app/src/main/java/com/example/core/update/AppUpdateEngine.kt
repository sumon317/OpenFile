package com.example.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import com.example.core.apps.AppManagerEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val isPrerelease: Boolean = false
)

data class AppUpdateUiState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val isChecking: Boolean = false,
    val updateAvailable: Boolean = false,
    val latestRelease: GitHubReleaseInfo? = null,
    val isDownloading: Boolean = false,
    val downloadProgressFraction: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkFile: File? = null,
    val waitingForInstallPermission: Boolean = false,
    val lastCheckedEpochMs: Long = 0L,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

/**
 * Self-contained GitHub Releases Auto-Updater for OpenFile.
 * Queries https://api.github.com/repos/sumon317/OpenFile/releases, compares semantic versions,
 * downloads the release APK asset with live byte progress, and delegates installation to Android's
 * native PackageInstaller via FileProvider without requiring third-party apps like Obtainium.
 */
class AppUpdateEngine(private val context: Context) {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getCurrentVersionInfo(): Pair<String, Int> {
        return runCatching {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val vName = pkgInfo.versionName ?: BuildConfig.VERSION_NAME
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }
            vName to vCode
        }.getOrDefault(BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE)
    }

    /**
     * Checks `https://api.github.com/repos/sumon317/OpenFile/releases/latest` (with fallback to `/releases`)
     * for the newest release that includes an `.apk` asset.
     */
    suspend fun fetchLatestRelease(): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val latestReq = Request.Builder()
                .url(LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OpenFile-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(latestReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val bodyStr = resp.body?.string().orEmpty()
                    parseReleaseJson(bodyStr)?.let { return@runCatching it }
                }
            }

            // Fallback to /releases list in case the latest release is marked pre-release or has no APK in /latest
            val listReq = Request.Builder()
                .url(ALL_RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OpenFile-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(listReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GitHub Releases API returned HTTP ${resp.code}")
                }
                val bodyStr = resp.body?.string().orEmpty()
                parseReleasesArrayJson(bodyStr)
                    ?: throw IllegalStateException("No published APK releases found at $RELEASES_PAGE_URL")
            }
        }
    }

    /**
     * Downloads the `.apk` asset from GitHub Releases into the app's FileProvider-exposed updates folder.
     */
    suspend fun downloadReleaseApk(
        release: GitHubReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isTrustedReleaseDownloadUrl(release.apkDownloadUrl)) {
                throw SecurityException("Blocked untrusted update download URL: ${release.apkDownloadUrl}")
            }
            val updatesRoot = (context.getExternalFilesDir("updates") ?: File(context.cacheDir, "updates")).apply {
                mkdirs()
            }
            val safeTagDirName = sanitizeUpdatePathSegment(release.tagName, fallback = "release")
            val updatesDir = File(updatesRoot, safeTagDirName).apply { mkdirs() }
            val safeApkName = sanitizeUpdatePathSegment(release.apkAssetName, fallback = "update.apk")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }

            val targetApkFile = File(updatesDir, safeApkName)
            val rootPrefix = updatesRoot.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
            if (!targetApkFile.canonicalFile.path.startsWith(rootPrefix)) {
                throw SecurityException("Blocked update file path escape")
            }

            if (targetApkFile.exists() && release.apkSizeBytes > 0L && targetApkFile.length() == release.apkSizeBytes) {
                onProgress(release.apkSizeBytes, release.apkSizeBytes)
                return@runCatching targetApkFile
            }

            val partFile = File(updatesDir, "$safeApkName.part")
            if (partFile.exists()) partFile.delete()

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "OpenFile-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            var serverContentLength = -1L
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Failed to download APK (HTTP ${response.code})")
                    }
                    val finalUrl = response.request.url.toString()
                    if (!isTrustedReleaseDownloadUrl(finalUrl)) {
                        throw SecurityException("Blocked redirect to untrusted update host: $finalUrl")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty APK response body")
                    serverContentLength = body.contentLength()
                    val expectedTotal = serverContentLength.takeIf { it > 0L } ?: release.apkSizeBytes

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastReportedMs = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReportedMs >= 80L || downloaded == expectedTotal) {
                                    lastReportedMs = now
                                    onProgress(downloaded, expectedTotal)
                                }
                            }
                            output.fd.sync()
                        }
                    }
                }
            } catch (t: Throwable) {
                runCatching { if (partFile.exists()) partFile.delete() }
                throw t
            }

            val actualLen = partFile.length()
            if (actualLen <= 0L) {
                partFile.delete()
                throw IllegalStateException("Downloaded APK file is empty.")
            }
            val expectedBytes = when {
                release.apkSizeBytes > 0L -> release.apkSizeBytes
                serverContentLength > 0L -> serverContentLength
                else -> -1L
            }
            if (expectedBytes > 0L && actualLen != expectedBytes) {
                partFile.delete()
                throw IllegalStateException("Downloaded APK is incomplete (expected $expectedBytes bytes, got $actualLen bytes).")
            }
            if (targetApkFile.exists()) targetApkFile.delete()
            if (!partFile.renameTo(targetApkFile)) {
                partFile.copyTo(targetApkFile, overwrite = true)
                partFile.delete()
            }
            targetApkFile
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return AppManagerEngine.canRequestPackageInstalls(context)
    }

    fun openInstallUnknownAppsSettings(): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AppManagerEngine.openInstallUnknownAppsSettings(context)
        }
    }

    fun launchPackageInstaller(apkFile: File): Result<Unit> {
        return AppManagerEngine.launchSystemInstallerForFile(context, apkFile).map { Unit }
    }

    fun openReleasesPageInBrowser(): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Cleans up all downloaded APK update files and temporary partial downloads
     * across external and cache update folders so the app's cache and storage
     * stay minimal after an update is installed.
     */
    fun cleanDownloadedUpdateApks(): Result<Int> = runCatching {
        var deletedFiles = 0
        val candidateRoots = listOfNotNull(
            context.getExternalFilesDir("updates"),
            File(context.cacheDir, "updates")
        )
        for (root in candidateRoots) {
            if (root.exists()) {
                val files = root.walkBottomUp().toList()
                for (file in files) {
                    if (file != root) {
                        if (file.isFile) deletedFiles++
                        file.delete()
                    }
                }
            }
        }
        deletedFiles
    }

    companion object {
        const val GITHUB_OWNER = "sumon317"
        const val GITHUB_REPO = "OpenFile"
        const val RELEASES_PAGE_URL = "https://github.com/sumon317/OpenFile/releases"
        const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        const val ALL_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"

        private val TRUSTED_RELEASE_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "github-releases.githubusercontent.com"
        )

        fun isTrustedReleaseDownloadUrl(rawUrl: String): Boolean {
            if (rawUrl.isBlank()) return false
            val parsed = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
            if (!parsed.scheme.equals("https", ignoreCase = true)) return false
            if (!parsed.userInfo.isNullOrBlank()) return false
            val host = parsed.host?.lowercase() ?: return false
            return host in TRUSTED_RELEASE_DOWNLOAD_HOSTS
        }

        /**
         * This device's ABIs in preference order (most preferred first). Returns an empty
         * list in plain JVM tests where [android.os.Build] is unavailable.
         */
        internal fun currentDeviceAbis(): List<String> =
            runCatching { Build.SUPPORTED_ABIS.toList() }
                .getOrDefault(emptyList())
                .map { it.lowercase(Locale.ROOT) }

        private val KNOWN_ABI_TOKENS =
            listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86", "mips64", "mips")

        /**
         * Ranks a release APK asset for a device with the given ABI preference list.
         * A higher score wins: an ABI-specific APK matching the device's most preferred
         * ABI beats a universal APK, and an APK built for an unsupported ABI scores 0
         * so it is never selected.
         */
        internal fun scoreApkAsset(name: String, deviceAbis: List<String>): Int {
            val lower = name.lowercase(Locale.ROOT)
            val releaseBoost = if (lower.contains("release")) 10 else 0
            val abiIndex = deviceAbis.indexOfFirst { lower.contains(it) }
            val hasAbiToken = KNOWN_ABI_TOKENS.any { lower.contains(it) }
            return when {
                abiIndex >= 0 -> 200 - abiIndex + releaseBoost
                !hasAbiToken -> 100 + releaseBoost
                else -> 0
            }
        }

        fun sanitizeUpdatePathSegment(raw: String, fallback: String): String {
            val cleaned = raw
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("\\.{2,}"), "_")
                .trimStart('.', '_')
                .take(100)
            return if (cleaned.isBlank() || cleaned.none { it.isLetterOrDigit() }) fallback else cleaned
        }

        fun normalizeVersionString(rawTag: String): String {
            return rawTag.trim()
                .removePrefix("v")
                .removePrefix("V")
                .removePrefix("release-")
                .trim()
        }

        /**
         * Compares semantic version tags (e.g. `v1.5.0` vs `1.4.0`).
         * Returns true if [remoteTag] is strictly newer than [currentVersion].
         */
        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val remoteClean = normalizeVersionString(remoteTag)
            val currentClean = normalizeVersionString(currentVersion)
            if (remoteClean.isEmpty() || remoteClean.equals(currentClean, ignoreCase = true)) {
                return false
            }

            val remoteCore = remoteClean.substringBefore('-')
            val currentCore = currentClean.substringBefore('-')

            val remoteParts = remoteCore.split('.').map { it.toIntOrNull() ?: 0 }
            val currentParts = currentCore.split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(remoteParts.size, currentParts.size)

            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }

            // If numeric parts are equal, a stable release (no '-') is newer than a pre-release ('-alpha', '-rc1')
            val remoteHasSuffix = remoteClean.contains('-')
            val currentHasSuffix = currentClean.contains('-')
            if (!remoteHasSuffix && currentHasSuffix) return true
            if (remoteHasSuffix && !currentHasSuffix) return false

            return remoteClean > currentClean
        }

        private val moshi: Moshi = Moshi.Builder().build()
        private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        private val listType = Types.newParameterizedType(List::class.java, mapType)

        fun parseReleaseJson(
            jsonStr: String,
            deviceAbis: List<String> = currentDeviceAbis()
        ): GitHubReleaseInfo? {
            if (jsonStr.isBlank()) return null
            return runCatching {
                val adapter = moshi.adapter<Map<String, Any?>>(mapType)
                val obj = adapter.fromJson(jsonStr) ?: return null
                parseReleaseMap(obj, deviceAbis)
            }.getOrNull()
        }

        fun parseReleasesArrayJson(
            jsonArrayStr: String,
            deviceAbis: List<String> = currentDeviceAbis()
        ): GitHubReleaseInfo? {
            if (jsonArrayStr.isBlank()) return null
            return runCatching {
                val adapter = moshi.adapter<List<Map<String, Any?>>>(listType)
                val list = adapter.fromJson(jsonArrayStr) ?: return null
                for (obj in list) {
                    val parsed = parseReleaseMap(obj, deviceAbis)
                    if (parsed != null) return@runCatching parsed
                }
                null
            }.getOrNull()
        }

        @Suppress("UNCHECKED_CAST")
        private fun parseReleaseMap(obj: Map<String, Any?>, deviceAbis: List<String>): GitHubReleaseInfo? {
            if (obj["draft"] as? Boolean == true) return null
            val tagName = (obj["tag_name"] as? String)?.trim().orEmpty()
            if (tagName.isEmpty()) return null

            val assets = obj["assets"] as? List<Map<String, Any?>> ?: return null
            var chosenName = ""
            var chosenUrl = ""
            var chosenSize = 0L
            var bestScore = 0

            for (asset in assets) {
                val name = (asset["name"] as? String).orEmpty()
                val downloadUrl = (asset["browser_download_url"] as? String).orEmpty()

                // =========================================================================
                // CRITICAL RELEASE SECURITY POLICY:
                // NEVER SEND, PUBLISH, OR ACCEPT DEBUG APKS FOR RELEASES!
                // Debug APKs are unoptimized, unminified, contain debug symbols, and are
                // signed with insecure development keys. Releases must strictly use signed
                // production release APKs.
                // =========================================================================
                if (name.contains("debug", ignoreCase = true)) {
                    continue
                }

                if (!name.endsWith(".apk", ignoreCase = true) || !isTrustedReleaseDownloadUrl(downloadUrl)) {
                    continue
                }

                // Prefer the APK built for this device's CPU ABI (per-ABI release splits),
                // then a universal APK, and never an APK for an ABI the device cannot run.
                val score = scoreApkAsset(name, deviceAbis)
                if (score > bestScore) {
                    bestScore = score
                    chosenName = name
                    chosenUrl = downloadUrl
                    chosenSize = (asset["size"] as? Number)?.toLong() ?: 0L
                }
            }

            if (chosenUrl.isEmpty()) return null

            val title = (obj["name"] as? String).orEmpty().ifBlank { "OpenFile $tagName" }
            val body = (obj["body"] as? String).orEmpty().ifBlank { "New release $tagName available on GitHub." }
            val publishedAt = (obj["published_at"] as? String).orEmpty()
            val rawHtmlUrl = (obj["html_url"] as? String).orEmpty()
            val htmlUrl = if (isTrustedReleaseDownloadUrl(rawHtmlUrl)) rawHtmlUrl else RELEASES_PAGE_URL
            val isPrerelease = obj["prerelease"] as? Boolean ?: false

            return GitHubReleaseInfo(
                tagName = tagName,
                versionName = normalizeVersionString(tagName),
                releaseTitle = title,
                changelog = body,
                publishedAt = publishedAt,
                htmlUrl = htmlUrl,
                apkAssetName = chosenName,
                apkDownloadUrl = chosenUrl,
                apkSizeBytes = chosenSize,
                isPrerelease = isPrerelease
            )
        }
    }
}
