package com.example

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.OpenFileAppShell
import com.example.ui.OpenFileViewModel
import com.example.ui.theme.OpenFileTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    internal val viewModel: OpenFileViewModel by viewModels()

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
        super.onCreate(savedInstanceState)
        configureFastImageLoader()
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            OpenFileTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.useDynamicColor,
                themePreset = settings.appThemePreset
            ) {
                OpenFileAppShell(viewModel = viewModel)
            }
        }
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> {
                val singleUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                listOfNotNull(singleUri ?: intent.data)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                } ?: emptyList()
            }
            else -> emptyList()
        }

        val targetUri = uris.firstOrNull() ?: return

        lifecycleScope.launch(Dispatchers.IO) {
            var name = "Document"
            var size = 0L
            try {
                contentResolver.query(targetUri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx != -1) name = cursor.getString(nameIdx) ?: name
                        if (sizeIdx != -1) size = cursor.getLong(sizeIdx)
                    }
                }
            } catch (_: Exception) {}

            if (name == "Document" && targetUri.lastPathSegment != null) {
                name = targetUri.lastPathSegment?.substringAfterLast('/') ?: "Document"
            }

            // Cache incoming content stream to a local temp file so random-access readers (PDF, ZIP, Video, Office) work reliably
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
                        contentResolver.openInputStream(targetUri)?.use { input ->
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

            val resolvedPath = localBackingPath
            val meta: Map<String, String> = if (!resolvedPath.isNullOrBlank()) {
                mapOf("localBackingPath" to resolvedPath)
            } else {
                emptyMap()
            }

            val ref = FileReference(
                providerType = ProviderType.SAF,
                uriOrPath = targetUri.toString(),
                displayName = name,
                parentUriOrPath = null,
                isDirectory = false,
                sizeBytes = size,
                mimeType = intent.type ?: contentResolver.getType(targetUri) ?: "application/octet-stream",
                metadata = meta
            )

            withContext(Dispatchers.Main) {
                viewModel.onFileItemClicked(ref)
            }
        }
    }

    private fun configureFastImageLoader() {
        if (imageLoaderConfigured) return
        synchronized(Companion) {
            if (imageLoaderConfigured) return
            val appCtx = applicationContext
            val loader = ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appCtx.cacheDir.resolve("openfile_thumb_cache"))
                        .maxSizeBytes(64L * 1024L * 1024L)
                        .build()
                }
                .bitmapConfig(Bitmap.Config.RGB_565)
                .allowHardware(true)
                .crossfade(false)
                .build()
            Coil.setImageLoader(loader)
            imageLoaderConfigured = true
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStorageVolumes()
        viewModel.onResumeCheckPendingUpdateInstall()
    }

    companion object {
        private const val MAX_INCOMING_CONTENT_BYTES = 512L * 1024L * 1024L // 512 MB cap for external intent caching
        private const val MAX_EXTERNAL_CACHE_FILES = 20
        private const val EXTERNAL_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

        @Volatile
        private var imageLoaderConfigured = false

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
