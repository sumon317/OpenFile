package com.example.core.filesystem

import android.content.Context
import android.webkit.MimeTypeMap
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.isPathInsideHiddenDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * Full-capability [VirtualFileSystemProvider] backed by `su` for rooted devices.
 * Supports listing, creating directories/files, renaming, recursive deletion, and
 * streaming reads/writes across `/`, `/data/data`, `/system`, `/Android/data`, and `/Android/obb`.
 */
class RootFileSystemProvider(private val context: Context) : VirtualFileSystemProvider {

    override val providerType: ProviderType = ProviderType.ROOT

    @Volatile
    private var cachedSuBinary: String? = null
    @Volatile
    private var suChecked: Boolean = false

    fun findSuBinary(): String? {
        if (suChecked) return cachedSuBinary
        val found = SU_CANDIDATES.firstOrNull { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
        cachedSuBinary = found
        suChecked = true
        return found
    }

    fun isRootAvailable(): Boolean = findSuBinary() != null

    fun resetAvailabilityCache() {
        suChecked = false
        cachedSuBinary = null
    }

    private fun requireSuBinary(): String {
        return findSuBinary() ?: throw SecurityException("Root (su) binary not found on this device.")
    }

    private fun execSu(command: String, timeoutMs: Long = 10_000L, maxOutputChars: Int = 4 * 1024 * 1024): Pair<Int, String> {
        val su = requireSuBinary()
        val process = ProcessBuilder(su, "-c", command)
            .redirectErrorStream(true)
            .start()
        val output = StringBuffer()
        val readerThread = Thread {
            runCatching {
                process.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        if (output.length >= maxOutputChars) break
                        if (output.isNotEmpty()) output.append('\n')
                        val remaining = maxOutputChars - output.length
                        if (line.length <= remaining) {
                            output.append(line)
                        } else {
                            output.append(line, 0, remaining)
                            break
                        }
                    }
                }
            }
        }
        readerThread.start()
        val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            runCatching { process.destroyForcibly() }
            readerThread.interrupt()
            throw IOException("Root command timed out after ${timeoutMs}ms")
        }
        readerThread.join(1_000L)
        return process.exitValue() to output.toString()
    }

    fun toRootReference(
        path: String,
        isDirectory: Boolean = true,
        sizeBytes: Long = 0L,
        lastModifiedEpochMs: Long = 0L,
        permissions: String? = null
    ): FileReference {
        val normPath = normalizeRootPath(path)
        val name = if (normPath == "/") "Root (/)" else normPath.substringAfterLast('/')
        val parent = when {
            normPath == "/" -> null
            normPath.lastIndexOf('/') <= 0 -> "/"
            else -> normPath.substringBeforeLast('/')
        }
        val ext = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
        val mime = if (isDirectory) "inode/directory" else guessMimeType(ext)
        return FileReference(
            providerType = ProviderType.ROOT,
            uriOrPath = normPath,
            displayName = name,
            parentUriOrPath = parent,
            isDirectory = isDirectory,
            sizeBytes = if (isDirectory) 0L else sizeBytes,
            lastModifiedEpochMs = lastModifiedEpochMs,
            mimeType = mime,
            extension = ext,
            isHidden = normPath != "/" && (name.startsWith(".") || isPathInsideHiddenDirectory(normPath)),
            capabilities = FileReference.defaultCapabilitiesFor(ProviderType.ROOT, isDirectory),
            metadata = mapOf(
                "permissions" to (permissions ?: if (isDirectory) "drwxr-xr-x" else "-rw-r--r--"),
                "rootResolved" to "true"
            )
        )
    }

    private fun guessMimeType(ext: String): String {
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
            ?: LocalFileSystemProvider.guessMimeType(ext)
    }

    override suspend fun listChildren(
        directory: FileReference,
        showHidden: Boolean
    ): Result<List<FileReference>> = withContext(Dispatchers.IO) {
        runCatching {
            val dirPath = validateShellPath(normalizeRootPath(directory.uriOrPath))
            val escaped = shellSingleQuote(dirPath)
            val (exitCode, rawOut) = execSu("ls -1Ap -- $escaped")
            if (exitCode != 0) {
                throw SecurityException("Root listing failed for '$dirPath': ${rawOut.ifBlank { "exit $exitCode" }}")
            }
            val names = parseLsEntries(rawOut, showHidden)
            names.map { (name, isDir) ->
                val childPath = if (dirPath == "/") "/$name" else "$dirPath/$name"
                val localFile = File(childPath)
                val size = if (isDir) 0L else runCatching { localFile.length() }.getOrDefault(0L)
                val lastMod = runCatching { localFile.lastModified() }.getOrDefault(0L)
                toRootReference(
                    path = childPath,
                    isDirectory = isDir,
                    sizeBytes = size,
                    lastModifiedEpochMs = lastMod
                )
            }
        }
    }

    override suspend fun createDirectory(
        parent: FileReference,
        name: String
    ): Result<FileReference> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = LocalFileSystemProvider.sanitizeFileName(name)
            val parentPath = validateShellPath(normalizeRootPath(parent.uriOrPath))
            val targetPath = if (parentPath == "/") "/$sanitized" else "$parentPath/$sanitized"
            val (code, out) = execSu("mkdir -p -- ${shellSingleQuote(targetPath)}")
            if (code != 0) {
                throw IOException("Root mkdir failed for '$sanitized': ${out.ifBlank { "exit $code" }}")
            }
            toRootReference(path = targetPath, isDirectory = true, lastModifiedEpochMs = System.currentTimeMillis())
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
            ref.copy(
                sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
                lastModifiedEpochMs = System.currentTimeMillis()
            )
        }
    }

    override suspend fun rename(
        target: FileReference,
        newName: String
    ): Result<FileReference> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = LocalFileSystemProvider.sanitizeFileName(newName)
            val srcPath = validateShellPath(normalizeRootPath(target.uriOrPath))
            val parentPath = if (srcPath.lastIndexOf('/') <= 0) "/" else srcPath.substringBeforeLast('/')
            val destPath = if (parentPath == "/") "/$sanitized" else "$parentPath/$sanitized"
            val qSrc = shellSingleQuote(srcPath)
            val qDst = shellSingleQuote(destPath)
            val (code, out) = execSu("if [ -e $qDst ] || [ -L $qDst ]; then echo 'Destination already exists'; exit 17; fi; mv -- $qSrc $qDst")
            if (code != 0) {
                throw IOException("Root rename failed: ${out.ifBlank { "exit $code" }}")
            }
            toRootReference(
                path = destPath,
                isDirectory = target.isDirectory,
                sizeBytes = target.sizeBytes,
                lastModifiedEpochMs = System.currentTimeMillis()
            )
        }
    }

    override suspend fun delete(target: FileReference): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val path = validateShellPath(normalizeRootPath(target.uriOrPath))
            if (path == "/") {
                throw SecurityException("Refusing to delete root filesystem '/'.")
            }
            val (code, out) = execSu("rm -rf -- ${shellSingleQuote(path)}")
            if (code != 0) {
                throw IOException("Root delete failed for '${target.displayName}': ${out.ifBlank { "exit $code" }}")
            }
            true
        }
    }

    override suspend fun openInputStream(target: FileReference): Result<InputStream> = withContext(Dispatchers.IO) {
        runCatching {
            val su = requireSuBinary()
            val path = validateShellPath(normalizeRootPath(target.uriOrPath))
            val (linkCode, _) = execSu("test -L ${shellSingleQuote(path)}")
            if (linkCode == 0) {
                throw SecurityException("Refusing to read symbolic link as root: '$path'")
            }
            val process = ProcessBuilder(su, "-c", "cat -- ${shellSingleQuote(path)}")
                .start()
            object : FilterInputStream(process.inputStream) {
                override fun close() {
                    try {
                        super.close()
                    } finally {
                        runCatching { process.waitFor(2, TimeUnit.SECONDS) }
                        runCatching { process.destroy() }
                    }
                }
            }
        }
    }

    override suspend fun openOutputStream(
        parent: FileReference,
        fileName: String,
        append: Boolean
    ): Result<Pair<FileReference, OutputStream>> = withContext(Dispatchers.IO) {
        runCatching {
            val su = requireSuBinary()
            val sanitized = LocalFileSystemProvider.sanitizeFileName(fileName)
            val parentPath = validateShellPath(normalizeRootPath(parent.uriOrPath))
            val targetPath = if (parentPath == "/") "/$sanitized" else "$parentPath/$sanitized"
            val (linkCode, _) = execSu("test -L ${shellSingleQuote(targetPath)}")
            if (linkCode == 0) {
                throw SecurityException("Refusing to write through symbolic link as root: '$targetPath'")
            }
            val redirectOp = if (append) ">>" else ">"
            val process = ProcessBuilder(su, "-c", "cat $redirectOp ${shellSingleQuote(targetPath)}")
                .redirectErrorStream(true)
                .start()
            val ref = toRootReference(
                path = targetPath,
                isDirectory = false,
                lastModifiedEpochMs = System.currentTimeMillis()
            )
            val stream = object : FilterOutputStream(process.outputStream) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }

                override fun close() {
                    try {
                        out.flush()
                        super.close()
                    } finally {
                        val finished = runCatching { process.waitFor(10, TimeUnit.SECONDS) }.getOrDefault(false)
                        if (!finished) {
                            runCatching { process.destroyForcibly() }
                        }
                    }
                    val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
                    if (exitCode != 0) {
                        val err = runCatching { process.inputStream.bufferedReader().readText() }.getOrDefault("")
                        throw IOException("Root write failed for '$sanitized': ${err.ifBlank { "exit $exitCode" }}")
                    }
                }
            }
            ref to stream
        }
    }

    override suspend fun exists(parent: FileReference, childName: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val parentPath = validateShellPath(normalizeRootPath(parent.uriOrPath))
            val safeChild = LocalFileSystemProvider.sanitizeFileName(childName)
            val targetPath = if (parentPath == "/") "/$safeChild" else "$parentPath/$safeChild"
            val (code, _) = execSu("test -e ${shellSingleQuote(targetPath)}")
            code == 0
        }.getOrDefault(false)
    }

    suspend fun stageToCacheFile(
        target: FileReference,
        cacheSubDir: String = "root_staged",
        maxBytes: Long = 256L * 1024L * 1024L
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val safeSubDir = LocalFileSystemProvider.sanitizeFileName(cacheSubDir)
            val cacheRootPrefix = context.cacheDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
            val dir = File(context.cacheDir, safeSubDir).apply { mkdirs() }
            if (!dir.canonicalPath.startsWith(cacheRootPrefix)) {
                throw SecurityException("Staging directory escapes app cache.")
            }
            val safeName = target.displayName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .take(80)
                .ifBlank { "root_file" }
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

    companion object {
        private val SU_CANDIDATES = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
            "/su/bin/su"
        )

        fun normalizeRootPath(path: String): String {
            val raw = path.replace('\\', '/')
            val stack = ArrayDeque<String>()
            for (seg in raw.split('/')) {
                when {
                    seg.isEmpty() || seg == "." -> Unit
                    seg == ".." -> if (stack.isNotEmpty()) stack.removeLast()
                    else -> stack.addLast(seg)
                }
            }
            return if (stack.isEmpty()) "/" else "/" + stack.joinToString("/")
        }

        fun validateShellPath(path: String): String {
            require(path.startsWith("/") && path.none { it.code < 0x20 || it.code == 0x7F }) {
                "Unsafe path rejected: '$path'"
            }
            return path
        }

        fun shellSingleQuote(value: String): String {
            return "'" + value.replace("'", "'\\''") + "'"
        }

        fun parseLsEntries(rawOutput: String, showHidden: Boolean): List<Pair<String, Boolean>> {
            if (rawOutput.isBlank()) return emptyList()
            val results = mutableListOf<Pair<String, Boolean>>()
            for (rawLine in rawOutput.lineSequence()) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) continue
                val isDir = trimmed.endsWith("/")
                val name = trimmed.trimEnd('/')
                if (name.isEmpty() || name == "." || name == ".." || name.contains('/') || name.contains('\\')) continue
                if (!showHidden && name.startsWith(".")) continue
                results.add(name to isDir)
            }
            return results
        }
    }
}
