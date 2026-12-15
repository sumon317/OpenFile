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

    override fun listEntries(path: String?, showHidden: Boolean): List<String> {
        if (path.isNullOrBlank()) return emptyList()
        val dir = File(path)
        val children = dir.listFiles() ?: return emptyList()
        val result = ArrayList<String>(children.size)
        for (child in children) {
            val name = child.name
            if (!showHidden && name.startsWith(".")) continue
            val isDir = child.isDirectory
            val size = if (isDir) 0L else child.length()
            val lastMod = child.lastModified()
            val canRead = child.canRead()
            val canWrite = child.canWrite()
            result.add(encodeEntry(name, isDir, size, lastMod, canRead, canWrite))
        }
        return result
    }

    override fun exists(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return File(path).exists()
    }

    override fun isDirectory(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return File(path).isDirectory
    }

    override fun length(path: String?): Long {
        if (path.isNullOrBlank()) return 0L
        return File(path).length()
    }

    override fun lastModified(path: String?): Long {
        if (path.isNullOrBlank()) return 0L
        return File(path).lastModified()
    }

    override fun mkdirs(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val dir = File(path)
        return dir.exists() && dir.isDirectory || dir.mkdirs()
    }

    override fun createNewFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val file = File(path)
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        return file.createNewFile()
    }

    override fun renameTo(fromPath: String?, toPath: String?): Boolean {
        if (fromPath.isNullOrBlank() || toPath.isNullOrBlank()) return false
        return File(fromPath).renameTo(File(toPath))
    }

    override fun deleteRecursively(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val target = File(path)
        if (!target.exists()) return true
        return target.deleteRecursively()
    }

    override fun openFileRead(path: String?): ParcelFileDescriptor? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openFileWrite(path: String?, append: Boolean): ParcelFileDescriptor? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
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
            return buildString(name.length + 32) {
                append(name)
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
