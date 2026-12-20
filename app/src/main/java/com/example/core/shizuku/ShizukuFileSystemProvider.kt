package com.example.core.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import com.example.BuildConfig
import com.example.core.filesystem.VirtualFileSystemProvider
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.isPathInsideHiddenDirectory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

data class ShizukuState(
    val status: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val uid: Int = -1,
    val isServiceBound: Boolean = false
) {
    val isReady: Boolean
        get() = status == ShizukuStatus.READY

    val privilegeLabel: String
        get() = when (uid) {
            0 -> "Root (UID 0)"
            2000 -> "ADB Shell (UID 2000)"
            in 1..Int.MAX_VALUE -> "UID $uid"
            else -> "Privileged"
        }

    val statusSummary: String
        get() = when (status) {
            ShizukuStatus.READY -> "Active • $privilegeLabel"
            ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku running • Tap to grant permission"
            ShizukuStatus.NOT_RUNNING -> "Installed but not running • Start Shizuku"
            ShizukuStatus.NOT_INSTALLED -> "Not installed • Required for Android/data & obb on Android 13+"
        }
}

/**
 * Manages Shizuku binder lifecycle, permission state, and lazy binding to [ShizukuFileService].
 */
class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
        private const val PERMISSION_REQUEST_CODE = 0x5348 // "SH"
        private const val BIND_TIMEOUT_MS = 6_000L
    }

    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val bindMutex = Mutex()
    @Volatile
    private var boundService: IShizukuFileService? = null
    @Volatile
    private var activeConnection: ServiceConnection? = null
    @Volatile
    private var pendingBindDeferred: CompletableDeferred<IShizukuFileService>? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        boundService = null
        activeConnection = null
        pendingBindDeferred?.completeExceptionally(IOException("Shizuku binder disconnected"))
        pendingBindDeferred = null
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == PERMISSION_REQUEST_CODE) {
                refreshStatus()
                if (grantResult != PackageManager.PERMISSION_GRANTED) {
                    boundService = null
                }
            }
        }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    fun isShizukuInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun isReady(): Boolean = _state.value.isReady

    fun refreshStatus(): ShizukuState {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val newState = when {
            !binderAlive -> {
                val installed = isShizukuInstalled()
                ShizukuState(
                    status = if (installed) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED,
                    uid = -1,
                    isServiceBound = false
                )
            }
            else -> {
                val granted = runCatching {
                    !Shizuku.isPreV11() &&
                        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                }.getOrDefault(false)
                val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
                ShizukuState(
                    status = if (granted) ShizukuStatus.READY else ShizukuStatus.PERMISSION_REQUIRED,
                    uid = uid,
                    isServiceBound = boundService?.asBinder()?.isBinderAlive == true
                )
            }
        }
        _state.value = newState
        return newState
    }

    fun requestPermission(): Boolean {
        val current = refreshStatus()
        if (current.status == ShizukuStatus.READY) return true
        if (current.status != ShizukuStatus.PERMISSION_REQUIRED) return false
        return runCatching {
            if (!Shizuku.isPreV11()) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Launches Android's hidden built-in DocumentsUI (`FilesActivity`), which has system
     * privileges to browse `/Android/data` and `/Android/obb` on many Android 14-16 devices
     * with zero setup.
     */
    fun openSystemDocumentsUi(): Boolean {
        val candidates = listOf(
            ComponentName("com.google.android.documentsui", "com.android.documentsui.files.FilesActivity"),
            ComponentName("com.android.documentsui", "com.android.documentsui.files.FilesActivity")
        )
        for (component in candidates) {
            val launched = runCatching {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setComponent(component)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        for (pkg in listOf("com.google.android.documentsui", "com.android.documentsui")) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                val launched = runCatching {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }
        return false
    }

    fun openShizukuAppOrDownload(): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launchIntent != null) {
            return runCatching {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }
        return runCatching {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
            true
        }.getOrDefault(false)
    }

    private fun buildUserServiceArgs(): Shizuku.UserServiceArgs {
        return Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuFileService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_fs")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    suspend fun getService(): IShizukuFileService = bindMutex.withLock {
        val existing = boundService
        if (existing != null && runCatching { existing.asBinder().isBinderAlive }.getOrDefault(false)) {
            return@withLock existing
        }

        val current = refreshStatus()
        if (!current.isReady) {
            throw SecurityException("SHIZUKU_NOT_READY:${current.status.name}")
        }

        val deferred = CompletableDeferred<IShizukuFileService>()
        pendingBindDeferred = deferred

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val iface = service?.let { IShizukuFileService.Stub.asInterface(it) }
                if (iface != null) {
                    boundService = iface
                    _state.value = _state.value.copy(isServiceBound = true)
                    deferred.complete(iface)
                } else {
                    deferred.completeExceptionally(IOException("Shizuku returned a null file service binder"))
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                boundService = null
                activeConnection = null
                _state.value = _state.value.copy(isServiceBound = false)
                if (!deferred.isCompleted) {
                    deferred.completeExceptionally(IOException("Shizuku file service disconnected"))
                }
            }
        }
        activeConnection = connection

        try {
            Shizuku.bindUserService(buildUserServiceArgs(), connection)
            withTimeout(BIND_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (t: Throwable) {
            pendingBindDeferred = null
            boundService = null
            activeConnection = null
            runCatching { Shizuku.unbindUserService(buildUserServiceArgs(), connection, true) }
            throw t
        } finally {
            pendingBindDeferred = null
        }
    }

    fun dispose() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        val conn = activeConnection
        if (conn != null) {
            runCatching {
                Shizuku.unbindUserService(buildUserServiceArgs(), conn, true)
            }
        }
        activeConnection = null
        boundService = null
        _state.value = _state.value.copy(isServiceBound = false)
    }
}

/**
 * [VirtualFileSystemProvider] backed by [ShizukuFileService], enabling full read/write/stream
 * access to `/Android/data` and `/Android/obb` on Android 13/14+ without root.
 */
class ShizukuFileSystemProvider(
    private val context: Context,
    val shizukuManager: ShizukuManager
) : VirtualFileSystemProvider {

    override val providerType: ProviderType = ProviderType.SHIZUKU

    private fun sanitizeName(name: String): String {
        val trimmed = name.trim()
        require(
            trimmed.isNotEmpty() &&
                !trimmed.contains('/') &&
                !trimmed.contains('\\') &&
                trimmed.none { it.code < 0x20 || it.code == 0x7F } &&
                trimmed != "." &&
                trimmed != ".."
        ) {
            "Invalid file or folder name: '$name'"
        }
        return trimmed
    }

    private fun guessMimeType(ext: String): String {
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
            ?: when (ext.lowercase()) {
                "obb" -> "application/octet-stream"
                "apk", "apks", "xapk" -> "application/vnd.android.package-archive"
                "md", "markdown" -> "text/markdown"
                "json" -> "application/json"
                "xml" -> "application/xml"
                "kt", "java", "py", "js", "ts", "c", "cpp", "h", "sh", "yaml", "yml", "ini", "cfg", "log" -> "text/plain"
                else -> "application/octet-stream"
            }
    }

    fun toShizukuReference(
        path: String,
        isDirectory: Boolean = true,
        sizeBytes: Long = 0L,
        lastModifiedEpochMs: Long = 0L,
        canWrite: Boolean = true
    ): FileReference {
        val normPath = path.replace('\\', '/').trimEnd('/').ifEmpty { "/" }
        val name = normPath.substringAfterLast('/', normPath)
        val parent = normPath.substringBeforeLast('/', "").ifEmpty { null }
        val ext = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
        val caps = if (canWrite) {
            FileReference.defaultCapabilitiesFor(ProviderType.SHIZUKU, isDirectory)
        } else {
            FileReference.readOnlyCapabilitiesFor(ProviderType.SHIZUKU, isDirectory)
        }
        return FileReference(
            providerType = ProviderType.SHIZUKU,
            uriOrPath = normPath,
            displayName = name,
            parentUriOrPath = parent,
            isDirectory = isDirectory,
            sizeBytes = if (isDirectory) 0L else sizeBytes,
            lastModifiedEpochMs = lastModifiedEpochMs,
            mimeType = if (isDirectory) "inode/directory" else guessMimeType(ext),
            extension = ext,
            isHidden = name.startsWith(".") || isPathInsideHiddenDirectory(normPath),
            capabilities = caps,
            metadata = mapOf(
                "permissions" to if (isDirectory) {
                    if (canWrite) "drwxrwx---" else "dr-xr-x---"
                } else {
                    if (canWrite) "-rw-rw----" else "-r--r-----"
                },
                "shizukuMounted" to "true"
            )
        )
    }

    override suspend fun listChildren(
        directory: FileReference,
        showHidden: Boolean
    ): Result<List<FileReference>> = withContext(Dispatchers.IO) {
        runCatching {
            val service = shizukuManager.getService()
            val dirPath = directory.uriOrPath.replace('\\', '/').trimEnd('/')
            val encodedEntries = service.listEntries(dirPath, showHidden)
            encodedEntries.mapNotNull { encoded ->
                val decoded = ShizukuFileService.decodeEntry(encoded) ?: return@mapNotNull null
                val childPath = "$dirPath/${decoded.name}"
                toShizukuReference(
                    path = childPath,
                    isDirectory = decoded.isDirectory,
                    sizeBytes = decoded.sizeBytes,
                    lastModifiedEpochMs = decoded.lastModifiedEpochMs,
                    canWrite = decoded.canWrite
                )
            }
        }
    }

    override suspend fun createDirectory(
        parent: FileReference,
        name: String
    ): Result<FileReference> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = sanitizeName(name)
            val service = shizukuManager.getService()
            val parentPath = parent.uriOrPath.replace('\\', '/').trimEnd('/')
            val targetPath = "$parentPath/$sanitized"
            if (service.exists(targetPath)) {
                throw IllegalStateException("A file or folder named '$sanitized' already exists.")
            }
            if (!service.mkdirs(targetPath)) {
                throw IOException("Shizuku failed to create directory '$sanitized'.")
            }
            toShizukuReference(
                path = targetPath,
                isDirectory = true,
                lastModifiedEpochMs = service.lastModified(targetPath)
            )
        }
    }

    override suspend fun createTextFile(
        parent: FileReference,
        name: String,
        content: String
    ): Result<FileReference> = withContext(Dispatchers.IO) {
        runCatching {
            val (ref, out) = openOutputStream(parent, name, append = false).getOrThrow()
            out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            val service = shizukuManager.getService()
            ref.copy(
                sizeBytes = service.length(ref.uriOrPath),
                lastModifiedEpochMs = service.lastModified(ref.uriOrPath)
            )
        }
    }

    override suspend fun rename(
        target: FileReference,
        newName: String
    ): Result<FileReference> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = sanitizeName(newName)
            val service = shizukuManager.getService()
            val srcPath = target.uriOrPath.replace('\\', '/').trimEnd('/')
            val parentPath = srcPath.substringBeforeLast('/', "")
            val destPath = if (parentPath.isEmpty()) "/$sanitized" else "$parentPath/$sanitized"
            if (service.exists(destPath)) {
                throw IllegalStateException("'$sanitized' already exists in this folder.")
            }
            if (!service.renameTo(srcPath, destPath)) {
                throw IOException("Shizuku failed to rename '${target.displayName}' to '$sanitized'.")
            }
            toShizukuReference(
                path = destPath,
                isDirectory = target.isDirectory,
                sizeBytes = if (target.isDirectory) 0L else service.length(destPath),
                lastModifiedEpochMs = service.lastModified(destPath)
            )
        }
    }

    override suspend fun delete(target: FileReference): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val service = shizukuManager.getService()
            val path = target.uriOrPath.replace('\\', '/').trimEnd('/')
            if (!service.deleteRecursively(path)) {
                throw IOException("Shizuku failed to delete '${target.displayName}'.")
            }
            true
        }
    }

    override suspend fun openInputStream(target: FileReference): Result<InputStream> = withContext(Dispatchers.IO) {
        runCatching {
            val service = shizukuManager.getService()
            val pfd = service.openFileRead(target.uriOrPath)
                ?: throw IOException("Shizuku could not open '${target.displayName}' for reading.")
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }
    }

    override suspend fun openOutputStream(
        parent: FileReference,
        fileName: String,
        append: Boolean
    ): Result<Pair<FileReference, OutputStream>> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = sanitizeName(fileName)
            val service = shizukuManager.getService()
            val parentPath = parent.uriOrPath.replace('\\', '/').trimEnd('/')
            val targetPath = "$parentPath/$sanitized"
            val pfd = service.openFileWrite(targetPath, append)
                ?: throw IOException("Shizuku could not open '$sanitized' for writing.")
            val ref = toShizukuReference(
                path = targetPath,
                isDirectory = false,
                lastModifiedEpochMs = System.currentTimeMillis()
            )
            ref to ParcelFileDescriptor.AutoCloseOutputStream(pfd)
        }
    }

    override suspend fun exists(parent: FileReference, childName: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val service = shizukuManager.getService()
            val safeChild = sanitizeName(childName)
            val parentPath = parent.uriOrPath.replace('\\', '/').trimEnd('/')
            service.exists("$parentPath/$safeChild")
        }.getOrDefault(false)
    }

    /**
     * Stages a Shizuku-backed file into app cache so built-in viewers or external apps
     * (via FileProvider) can read it without needing Shizuku privileges themselves.
     */
    suspend fun stageToCacheFile(
        target: FileReference,
        cacheSubDir: String = "shizuku_staged",
        maxBytes: Long = 256L * 1024L * 1024L
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val safeSubDir = sanitizeName(cacheSubDir)
            val cacheRootPrefix = context.cacheDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
            val dir = File(context.cacheDir, safeSubDir).apply { mkdirs() }
            if (!dir.canonicalPath.startsWith(cacheRootPrefix)) {
                throw SecurityException("Staging directory escapes app cache.")
            }
            val safeName = target.displayName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .take(80)
                .ifBlank { "staged_file" }
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest("${target.uriOrPath}|${target.sizeBytes}|${target.lastModifiedEpochMs}".toByteArray(Charsets.UTF_8))
                .take(16).joinToString("") { "%02x".format(it) }
            val outFile = File(dir, "${digest}_$safeName")
            if (outFile.exists() && outFile.length() > 0L && (target.sizeBytes <= 0L || outFile.length() == target.sizeBytes)) {
                return@runCatching outFile
            }
            val tmpFile = File(dir, ".${digest}_${java.util.UUID.randomUUID().toString().take(8)}.tmp")
            var copied = 0L
            try {
                openInputStream(target).getOrThrow().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            copied += read
                            if (copied > maxBytes) {
                                throw IOException("File exceeds staging limit (${maxBytes / (1024 * 1024)} MB)")
                            }
                            output.write(buf, 0, read)
                        }
                    }
                }
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (t: Throwable) {
                runCatching { tmpFile.delete() }
                throw t
            }
            if (outFile.exists()) outFile else null
        }.getOrNull()
    }
}
