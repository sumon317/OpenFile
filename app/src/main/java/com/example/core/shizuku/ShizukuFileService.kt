package com.example.core.shizuku

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import java.io.File
import kotlin.system.exitProcess

/**
 * Remote Shizuku UserService running in the privileged ADB shell (UID 2000) or root (UID 0)
 * process so OpenFile can list, read, write, rename, and delete inside Android/data and
 * Android/obb on Android 13/14+ without root.
 */
@Keep
class ShizukuFileService : IShizukuFileService.Stub {

    @Keep
    constructor() : super()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    private fun validateServicePath(path: String?): File? {
        if (path.isNullOrBlank()) return null
        if (!path.startsWith("/") || path.any { it.code < 0x20 || it.code == 0x7F }) return null
        val segments = path.split('/')
        // Reject both parent and current-dir segments: "/data/." must not alias "/data".
        if (segments.any { it == ".." || it == "." }) return null
        return File(path)
    }

    private fun isSymbolicLink(file: File): Boolean {
        return runCatching {
            val stat = android.system.Os.lstat(file.path)
            android.system.OsConstants.S_ISLNK(stat.st_mode)
        }.getOrElse {
            runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    java.nio.file.Files.isSymbolicLink(file.toPath())
                } else false
            }.getOrDefault(false)
        }
    }

    private fun isProtectedRootPath(file: File): Boolean {
        // Canonicalize so aliases like "/data/." or a symlink to a protected root are caught.
        val canonical = runCatching { file.canonicalPath }.getOrElse { file.path }
        val norm = canonical.replace('\\', '/').trimEnd('/').ifEmpty { "/" }
        return norm == "/" || norm == "/system" || norm == "/data" || norm == "/storage"
    }

    override fun listEntries(path: String?, showHidden: Boolean): List<String> {
        val dir = validateServicePath(path) ?: return emptyList()
        val children = dir.listFiles() ?: return emptyList()
        val maxEntries = 5_000
        val maxBinderBytes = 512 * 1024
        var totalBytes = 0
        val result = ArrayList<String>(minOf(children.size, maxEntries))
        for (child in children) {
            if (result.size >= maxEntries || totalBytes >= maxBinderBytes) break
            val name = child.name
            if (!showHidden && name.startsWith(".")) continue
            val isDir = child.isDirectory
            val size = if (isDir) 0L else child.length()
            val lastMod = child.lastModified()
            val canRead = child.canRead()
            val canWrite = child.canWrite()
            val encoded = encodeEntry(name, isDir, size, lastMod, canRead, canWrite)
            totalBytes += encoded.toByteArray(Charsets.UTF_8).size
            result.add(encoded)
        }
        return result
    }

    override fun exists(path: String?): Boolean {
        val file = validateServicePath(path) ?: return false
        return file.exists()
    }

    override fun isDirectory(path: String?): Boolean {
        val file = validateServicePath(path) ?: return false
        return file.isDirectory
    }

    override fun length(path: String?): Long {
        val file = validateServicePath(path) ?: return 0L
        return file.length()
    }

    override fun lastModified(path: String?): Long {
        val file = validateServicePath(path) ?: return 0L
        return file.lastModified()
    }

    override fun mkdirs(path: String?): Boolean {
        val dir = validateServicePath(path) ?: return false
        return dir.exists() && dir.isDirectory || dir.mkdirs()
    }

    override fun createNewFile(path: String?): Boolean {
        val file = validateServicePath(path) ?: return false
        if (isSymbolicLink(file)) return false
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        return file.createNewFile()
    }

    override fun renameTo(fromPath: String?, toPath: String?): Boolean {
        val src = validateServicePath(fromPath) ?: return false
        val dst = validateServicePath(toPath) ?: return false
        if (isProtectedRootPath(src) || isProtectedRootPath(dst) || isSymbolicLink(dst)) return false
        return src.renameTo(dst)
    }

    override fun deleteRecursively(path: String?): Boolean {
        val target = validateServicePath(path) ?: return false
        if (isProtectedRootPath(target)) return false
        if (isSymbolicLink(target)) return target.delete()
        if (!target.exists()) return true
        return deleteSafelyNoFollow(target)
    }

    private fun deleteSafelyNoFollow(file: File): Boolean {
        if (isSymbolicLink(file)) return file.delete()
        if (file.isDirectory) {
            val children = file.listFiles()
            if (children != null) {
                for (child in children) {
                    if (!deleteSafelyNoFollow(child)) return false
                }
            }
        }
        return file.delete()
    }

    override fun openFileRead(path: String?): ParcelFileDescriptor? {
        val file = validateServicePath(path) ?: return null
        if (isSymbolicLink(file) || !file.exists() || !file.isFile) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openFileWrite(path: String?, append: Boolean): ParcelFileDescriptor? {
        val file = validateServicePath(path) ?: return null
        if (isSymbolicLink(file)) return null
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val mode = ParcelFileDescriptor.MODE_CREATE or
            ParcelFileDescriptor.MODE_WRITE_ONLY or
            if (append) ParcelFileDescriptor.MODE_APPEND else ParcelFileDescriptor.MODE_TRUNCATE
        return ParcelFileDescriptor.open(file, mode)
    }

    data class DecodedEntry(
        val name: String,
        val isDirectory: Boolean,
        val sizeBytes: Long,
        val lastModifiedEpochMs: Long,
        val canRead: Boolean,
        val canWrite: Boolean
    )

    companion object {
        private const val DELIM = '\u0000'

        fun encodeEntry(
            name: String,
            isDirectory: Boolean,
            sizeBytes: Long,
            lastModifiedEpochMs: Long,
            canRead: Boolean,
            canWrite: Boolean
        ): String {
            val safeName = name.replace(DELIM, '_')
            return buildString(safeName.length + 32) {
                append(safeName)
                append(DELIM)
                append(if (isDirectory) '1' else '0')
                append(DELIM)
                append(sizeBytes)
                append(DELIM)
                append(lastModifiedEpochMs)
                append(DELIM)
                append(if (canRead) '1' else '0')
                append(DELIM)
                append(if (canWrite) '1' else '0')
            }
        }

        fun decodeEntry(encoded: String): DecodedEntry? {
            val parts = encoded.split(DELIM)
            if (parts.size < 6) return null
            val name = parts[0]
            if (name.isEmpty()) return null
            return DecodedEntry(
                name = name,
                isDirectory = parts[1] == "1",
                sizeBytes = parts[2].toLongOrNull() ?: 0L,
                lastModifiedEpochMs = parts[3].toLongOrNull() ?: 0L,
                canRead = parts[4] == "1",
                canWrite = parts[5] == "1"
            )
        }
    }
}
