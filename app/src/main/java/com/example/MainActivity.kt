package com.example

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.view.WindowManager
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.document.DetectedDocumentType
import com.example.core.document.DocumentFormatDetector
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.security.FilePasswordEngine
import com.example.ui.OpenFileAppShell
import com.example.ui.OpenFileViewModel
import com.example.ui.theme.OpenFileTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

class MainActivity : ComponentActivity() {

    internal val viewModel: OpenFileViewModel by viewModels()

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val initialThemeMode = viewModel.settingsStore.getInitialThemeMode()
        val initialPreset = viewModel.settingsStore.getInitialAppThemePreset()
        val systemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val isDark = when (initialThemeMode) {
            com.example.ui.theme.ThemeMode.LIGHT -> false
            com.example.ui.theme.ThemeMode.DARK, com.example.ui.theme.ThemeMode.AMOLED -> true
            com.example.ui.theme.ThemeMode.SYSTEM -> systemDark
        }
        val bgColor = when {
            initialThemeMode == com.example.ui.theme.ThemeMode.AMOLED -> 0xFF000000.toInt()
            isDark -> initialPreset.previewSurfaceDark.toInt()
            else -> initialPreset.previewSurfaceLight.toInt()
        }
        window.decorView.setBackgroundColor(bgColor)
        window.decorView.filterTouchesWhenObscured = true
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        )
        FilePasswordEngine.ensurePdfBoxInitialized(applicationContext)
        configureFastImageLoader()
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settings.autoClearCacheOnExit) {
                com.example.core.storage.EphemeralCachePolicy.autoClearOnExit = settings.autoClearCacheOnExit
            }
            OpenFileTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.useDynamicColor,
                themePreset = settings.appThemePreset
            ) {
                OpenFileAppShell(viewModel = viewModel)
            }
        }
        handleIncomingIntent(intent)
        // Purge (auto-clear on) or bound the caches on every cold start, honoring the
        // persisted setting so leftovers from a process that was killed also go away.
        lifecycleScope.launch {
            val autoClear = runCatching {
                viewModel.settingsStore.settingsFlow.first().autoClearCacheOnExit
            }.getOrDefault(true)
            com.example.core.storage.EphemeralCachePolicy.autoClearOnExit = autoClear
            withContext(Dispatchers.IO) {
                if (autoClear) {
                    // Coil owns its disk cache directory - clear it through its API
                    // instead of deleting files underneath a live cache.
                    runCatching { Coil.imageLoader(applicationContext).diskCache?.clear() }
                    runCatching { Coil.imageLoader(applicationContext).memoryCache?.clear() }
                    runCatching {
                        com.example.core.storage.AppCacheManager.clearAll(
                            cacheDir,
                            excludeNames = setOf(COIL_DISK_CACHE_DIR)
                        )
                    }
                } else {
                    runCatching { com.example.core.storage.AppCacheManager.prune(cacheDir) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        // Home-screen widget taps: destination shortcut, favorite shortcut, FTP start.
        intent.getStringExtra(com.example.widget.WidgetIntents.EXTRA_OPEN_DESTINATION)?.let { name ->
            com.example.ui.OpenFileDestination.entries.firstOrNull { it.name == name }?.let {
                viewModel.navigateToDestination(it)
            }
        }
        intent.getLongExtra(com.example.widget.WidgetIntents.EXTRA_OPEN_BOOKMARK_ID, -1L)
            .takeIf { it >= 0L }
            ?.let { viewModel.openBookmarkFromWidget(it) }
        val clipFirstUri: Uri? = runCatching {
            intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }.getOrNull()

        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_EDIT -> listOfNotNull(intent.data ?: clipFirstUri)
            Intent.ACTION_SEND -> {
                val singleUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                listOfNotNull(singleUri ?: intent.data ?: clipFirstUri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val extraList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
                extraList?.takeIf { it.isNotEmpty() } ?: listOfNotNull(clipFirstUri)
            }
            else -> emptyList()
        }

        val targetUri = uris.firstOrNull() ?: return

        val scheme = targetUri.scheme?.lowercase(java.util.Locale.ROOT)
        if (scheme != "content" && scheme != "file") {
            viewModel.showStatus("Unsupported external URI scheme.")
            return
        }

        if (isSelfFileProviderUri(targetUri, packageName)) {
            viewModel.showStatus("Access to protected app-internal files is not permitted.")
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            var name = "Document"
            var size = 0L
            try {
                contentResolver.query(targetUri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx != -1) {
                            val queried = cursor.getString(nameIdx)
                            if (!queried.isNullOrBlank()) name = queried
                        }
                        if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx)
                        }
                    }
                }
            } catch (_: Exception) {}

            if (name == "Document" && targetUri.lastPathSegment != null) {
                name = targetUri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { "Document" } ?: "Document"
            }

            // Cache incoming content stream to a local temp file so random-access readers
            // (PdfRenderer, PDFBox, ZIP, Video, Office, Print-to-PDF) work reliably
            var localBackingPath: String? = null
            if (targetUri.scheme.equals("file", ignoreCase = true)) {
                val rawPath = targetUri.path
                val privateDirs = listOfNotNull(
                    applicationInfo?.dataDir?.let { File(it) },
                    filesDir,
                    cacheDir,
                    noBackupFilesDir,
                    codeCacheDir
                )
                if (rawPath.isNullOrBlank() || isPathInsideAppPrivateDir(rawPath, privateDirs)) {
                    withContext(Dispatchers.Main) {
                        viewModel.showStatus("Access to protected app-internal files is not permitted.")
                    }
                    return@launch
                }
                localBackingPath = rawPath
                if (size == 0L) size = File(rawPath).length()
            } else if (targetUri.scheme.equals("content", ignoreCase = true)) {
                runCatching {
                    val safeDir = File(cacheDir, "opened_externally").apply { mkdirs() }
                    pruneStaleExternalCacheFiles(safeDir)
                    val sanitizedName = sanitizeIncomingCacheFilename(name)
                    val uniqueName = "${java.util.UUID.randomUUID().toString().take(8)}_$sanitizedName"
                    val tempFile = File(safeDir, uniqueName)
                    val canonicalRoot = safeDir.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
                    if (!tempFile.canonicalFile.path.startsWith(canonicalRoot)) {
                        throw SecurityException("Invalid incoming file name")
                    }
                    var copiedBytes = 0L
                    var exceededCap = false
                    try {
                        val stream: InputStream? = runCatching {
                            contentResolver.openInputStream(targetUri)
                        }.getOrNull()
                            ?: runCatching {
                                contentResolver.openFileDescriptor(targetUri, "r")?.let { pfd ->
                                    ParcelFileDescriptor.AutoCloseInputStream(pfd)
                                }
                            }.getOrNull()
                            ?: runCatching {
                                contentResolver.openAssetFileDescriptor(targetUri, "r")?.createInputStream()
                            }.getOrNull()

                        stream?.use { input ->
                            tempFile.outputStream().use { output ->
                                val buffer = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    copiedBytes += read
                                    if (copiedBytes > MAX_INCOMING_CONTENT_BYTES) {
                                        exceededCap = true
                                        break
                                    }
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                        if (exceededCap) {
                            tempFile.delete()
                        } else if (tempFile.exists() && tempFile.length() > 0L) {
                            localBackingPath = tempFile.absolutePath
                            if (size == 0L) size = tempFile.length()
                        } else {
                            tempFile.delete()
                        }
                    } catch (e: Exception) {
                        tempFile.delete()
                        throw e
                    }
                }
            }

            val resolverMime = runCatching { contentResolver.getType(targetUri) }.getOrNull()
            val cachedFile = localBackingPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            val (resolvedMime, resolvedDisplayName, inferredExt) = resolveIncomingMimeAndFilename(
                rawName = name,
                intentType = intent.type,
                resolverType = resolverMime,
                backingFile = cachedFile
            )

            // If the cached temp file lacks the inferred extension (e.g., Android Print-to-PDF named "Document"),
            // rename the temp file to include the proper extension so downstream readers identify it cleanly.
            var finalBackingPath = localBackingPath
            if (cachedFile != null &&
                targetUri.scheme.equals("content", ignoreCase = true) &&
                inferredExt.isNotBlank() &&
                !cachedFile.name.endsWith(".$inferredExt", ignoreCase = true)
            ) {
                val renamed = File(cachedFile.parentFile, "${cachedFile.name}.$inferredExt")
                if (cachedFile.renameTo(renamed)) {
                    finalBackingPath = renamed.absolutePath
                }
            }

            val meta: Map<String, String> = if (!finalBackingPath.isNullOrBlank()) {
                mapOf("localBackingPath" to finalBackingPath)
            } else {
                emptyMap()
            }

            val ref = FileReference(
                providerType = ProviderType.SAF,
                uriOrPath = targetUri.toString(),
                displayName = resolvedDisplayName,
                parentUriOrPath = null,
                isDirectory = false,
                sizeBytes = size,
                mimeType = resolvedMime,
                metadata = meta
            )

            withContext(Dispatchers.Main) {
                viewModel.openIncomingExternalFile(ref)
            }
        }
    }

    private fun configureFastImageLoader() {
        if (imageLoaderConfigured) return
        synchronized(Companion) {
            if (imageLoaderConfigured) return
            val appCtx = applicationContext
            val isLowRam = com.example.core.image.HeifDecoder.isLowRamDevice(appCtx)
            val parallelism = if (isLowRam) 1 else 2
            val memPercent = if (isLowRam) 0.08 else 0.15
            val loader = ImageLoader.Builder(appCtx)
                .components {
                    add(com.example.core.image.HeifDecoder.Factory())
                    add(coil.decode.SvgDecoder.Factory())
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        add(coil.decode.ImageDecoderDecoder.Factory())
                    } else {
                        add(coil.decode.GifDecoder.Factory())
                    }
                }
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(memPercent)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appCtx.cacheDir.resolve(COIL_DISK_CACHE_DIR))
                        .maxSizeBytes(if (isLowRam) 32L * 1024L * 1024L else 64L * 1024L * 1024L)
                        .build()
                }
                .bitmapConfig(Bitmap.Config.RGB_565)
                // Without allowRgb565 the per-request RGB_565 configs are silently ignored.
                .allowRgb565(true)
                .allowHardware(true)
                // Bound concurrent decodes: HEIC/HEVC decoding is memory-hungry and a grid of
                // large images could otherwise run one decode per CPU core at once (#31).
                .bitmapFactoryMaxParallelism(parallelism)
                .decoderDispatcher(Dispatchers.IO.limitedParallelism(parallelism))
                .crossfade(false)
                .build()
            Coil.setImageLoader(loader)
            imageLoaderConfigured = true
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStorageVolumes()
        viewModel.refreshShizukuStatus()
        viewModel.onResumeCheckPendingUpdateInstall()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { com.example.widget.OpenFileWidgets.refreshAll(applicationContext) }
        }
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            com.example.core.storage.EphemeralCachePolicy.applyOnExit(
                cacheDir = cacheDir,
                context = applicationContext,
                respectActiveSessions = false
            )
        }
        super.onDestroy()
    }

    // Keep legacy trim levels for API 24-33 devices alongside API 34+ TRIM_MEMORY_BACKGROUND.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            runCatching { Coil.imageLoader(applicationContext).memoryCache?.clear() }
            runCatching { com.example.ui.components.PdfPageCache.clear() }
            runCatching { com.example.ui.components.SlideMediaCache.clear() }
            runCatching { com.example.ui.components.MediaThumbnailCache.clear() }
            runCatching { com.example.ui.components.AppIconCache.clear() }
        }
        // TRIM_MEMORY_COMPLETE (or above) is delivered when the app is in the background
        // and about to be reclaimed - prune stale caches without wiping Coil or active sessions.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            com.example.core.storage.EphemeralCachePolicy.applyOnExit(
                cacheDir = cacheDir,
                context = null,
                respectActiveSessions = true
            )
        }
    }

    companion object {
        private const val MAX_INCOMING_CONTENT_BYTES = 512L * 1024L * 1024L // 512 MB cap for external intent caching
        private const val MAX_EXTERNAL_CACHE_FILES = 20
        private const val EXTERNAL_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val COIL_DISK_CACHE_DIR = "openfile_thumb_cache"

        @Volatile
        private var imageLoaderConfigured = false

        internal fun isSelfFileProviderAuthority(
            scheme: String?,
            authority: String?,
            ownPackageName: String
        ): Boolean {
            if (!scheme.equals("content", ignoreCase = true)) return false
            if (authority.isNullOrBlank() || ownPackageName.isBlank()) return false
            val hostAuthority = authority.substringAfterLast('@').trim()
            return hostAuthority.equals("$ownPackageName.fileprovider", ignoreCase = true)
        }

        internal fun isSelfFileProviderUri(uri: Uri, ownPackageName: String): Boolean {
            return isSelfFileProviderAuthority(uri.scheme, uri.authority, ownPackageName)
        }

        private fun isGenericMime(mime: String?): Boolean {
            if (mime.isNullOrBlank()) return true
            val normalized = mime.trim().lowercase()
            return normalized == "*/*" || normalized == "application/octet-stream" || normalized == "binary/octet-stream"
        }

        /**
         * Resolves the true MIME type, display name (appending an inferred extension when missing,
         * such as Android Print-to-PDF URIs named "Document"), and inferred extension from intent
         * metadata + file magic bytes.
         */
        internal fun resolveIncomingMimeAndFilename(
            rawName: String,
            intentType: String?,
            resolverType: String?,
            backingFile: File?
        ): Triple<String, String, String> {
            var mime = when {
                !isGenericMime(resolverType) -> resolverType!!.trim()
                !isGenericMime(intentType) -> intentType!!.trim()
                else -> "application/octet-stream"
            }
            var inferredExt = ""

            // Inspect file magic bytes whenever a local file is available (critical for Print-to-PDF,
            // Downloads, and cloud providers that omit extensions or pass generic MIME types).
            if (backingFile != null && backingFile.exists() && backingFile.isFile && backingFile.length() >= 4) {
                val header = ByteArray(16)
                val read = runCatching {
                    FileInputStream(backingFile).use { it.read(header) }
                }.getOrDefault(0)

                if (read >= 4) {
                    when {
                        // %PDF-
                        header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
                            header[2] == 0x44.toByte() && header[3] == 0x46.toByte() -> {
                            mime = "application/pdf"
                            inferredExt = "pdf"
                        }
                        // OFLK (OpenFile password-protected container)
                        header[0] == 0x4F.toByte() && header[1] == 0x46.toByte() &&
                            header[2] == 0x4C.toByte() && header[3] == 0x4B.toByte() -> {
                            mime = FilePasswordEngine.LOCKED_MIME_TYPE
                            inferredExt = FilePasswordEngine.LOCKED_EXTENSION
                        }
                        // PNG
                        header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
                            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() -> {
                            mime = "image/png"
                            inferredExt = "png"
                        }
                        // JPEG
                        header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte() -> {
                            mime = "image/jpeg"
                            inferredExt = "jpg"
                        }
                        // GIF
                        header[0] == 0x47.toByte() && header[1] == 0x49.toByte() &&
                            header[2] == 0x46.toByte() && header[3] == 0x38.toByte() -> {
                            mime = "image/gif"
                            inferredExt = "gif"
                        }
                        // WEBP (RIFF....WEBP)
                        read >= 12 &&
                            header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
                            header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
                            header[8] == 0x57.toByte() && header[9] == 0x45.toByte() &&
                            header[10] == 0x42.toByte() && header[11] == 0x50.toByte() -> {
                            mime = "image/webp"
                            inferredExt = "webp"
                        }
                        // ZIP-based Office / ODF / ZIP archive
                        header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte()) -> {
                            when (runCatching { DocumentFormatDetector.detect(backingFile) }.getOrNull()) {
                                DetectedDocumentType.Docx -> {
                                    mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    inferredExt = "docx"
                                }
                                DetectedDocumentType.Xlsx -> {
                                    mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                    inferredExt = "xlsx"
                                }
                                DetectedDocumentType.Pptx -> {
                                    mime = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                    inferredExt = "pptx"
                                }
                                DetectedDocumentType.Odt -> {
                                    mime = "application/vnd.oasis.opendocument.text"
                                    inferredExt = "odt"
                                }
                                DetectedDocumentType.Ods -> {
                                    mime = "application/vnd.oasis.opendocument.spreadsheet"
                                    inferredExt = "ods"
                                }
                                DetectedDocumentType.Odp -> {
                                    mime = "application/vnd.oasis.opendocument.presentation"
                                    inferredExt = "odp"
                                }
                                DetectedDocumentType.Cbz -> {
                                    mime = "application/x-cbz"
                                    inferredExt = "cbz"
                                }
                                else -> {
                                    if (isGenericMime(mime)) {
                                        mime = "application/zip"
                                    }
                                    if (inferredExt.isBlank()) inferredExt = "zip"
                                }
                            }
                        }
                    }
                }
            }

            if (inferredExt.isBlank() && !isGenericMime(mime)) {
                inferredExt = when (mime.lowercase()) {
                    "application/pdf", "application/x-pdf", "application/acrobat", "application/vnd.pdf" -> "pdf"
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
                    "application/msword" -> "doc"
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
                    "application/vnd.ms-excel" -> "xls"
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
                    "application/vnd.ms-powerpoint" -> "ppt"
                    "application/vnd.oasis.opendocument.text" -> "odt"
                    "application/vnd.oasis.opendocument.spreadsheet" -> "ods"
                    "application/vnd.oasis.opendocument.presentation" -> "odp"
                    "text/plain" -> "txt"
                    "text/markdown", "text/x-markdown" -> "md"
                    "text/csv", "application/csv" -> "csv"
                    "application/json" -> "json"
                    "application/xml", "text/xml" -> "xml"
                    FilePasswordEngine.LOCKED_MIME_TYPE -> FilePasswordEngine.LOCKED_EXTENSION
                    else -> runCatching {
                        MimeTypeMap.getSingleton().getExtensionFromMimeType(mime.lowercase())
                    }.getOrNull().orEmpty()
                }
            }

            val cleanName = rawName.trim().ifBlank { "Document" }
            val existingExt = cleanName.substringAfterLast('.', "").takeIf { cleanName.contains('.') }.orEmpty()
            val displayName = if (existingExt.isBlank() && inferredExt.isNotBlank()) {
                "$cleanName.$inferredExt"
            } else {
                cleanName
            }

            return Triple(mime, displayName, inferredExt.ifBlank { existingExt.lowercase() })
        }

        internal fun isPathInsideAppPrivateDir(path: String, privateDirs: List<File>): Boolean {
            if (path.contains('\u0000')) return true
            val targetCanonical = runCatching { File(path).canonicalFile.path }.getOrNull() ?: return true
            for (dir in privateDirs) {
                val rootCanonical = runCatching { dir.canonicalFile.path }.getOrNull() ?: continue
                if (targetCanonical == rootCanonical || targetCanonical.startsWith(rootCanonical.trimEnd(File.separatorChar) + File.separator)) {
                    return true
                }
            }
            return false
        }

        internal fun sanitizeIncomingCacheFilename(rawName: String): String {
            val baseName = rawName.replace('\\', '/').substringAfterLast('/')
            val cleaned = baseName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("\\.{2,}"), "_")
                .trimStart('.', '_')
                .take(120)
            return if (cleaned.isBlank() || cleaned.none { it.isLetterOrDigit() }) "opened_file" else cleaned
        }

        private fun pruneStaleExternalCacheFiles(dir: File) {
            val now = System.currentTimeMillis()
            val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return
            files.forEachIndexed { idx, file ->
                if (idx >= MAX_EXTERNAL_CACHE_FILES || now - file.lastModified() > EXTERNAL_CACHE_TTL_MS) {
                    file.delete()
                }
            }
        }
    }
}
