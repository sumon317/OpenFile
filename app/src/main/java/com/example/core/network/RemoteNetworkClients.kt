package com.example.core.network

import com.example.core.database.NetworkProfileEntity
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.EnumSet
import java.util.Properties
import java.util.Vector
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Thrown when an SFTP server presents an SSH host key whose SHA-256 fingerprint has not yet
 * been verified and pinned by the user, or when the server's fingerprint changed.
 * OpenFile never disables SSH host-key verification silently.
 */
class SshHostKeyVerificationRequiredException(
    val host: String,
    val port: Int,
    val keyType: String,
    val sha256Fingerprint: String,
    val mismatchWithPinned: Boolean
) : SecurityException(
    if (mismatchWithPinned) {
        "WARNING: Remote SSH host key for $host:$port has changed! Expected pinned fingerprint does not match $sha256Fingerprint."
    } else {
        "First connection to SFTP host $host:$port. Verify SSH host key fingerprint ($keyType): $sha256Fingerprint"
    }
)

data class DiscoveredLanHost(
    val ipAddress: String,
    val port: Int,
    val protocolGuess: String,
    val bannerOrName: String,
    /** Normalised connection protocol: FTP, FTPS, SFTP or SMB. */
    val protocol: String = "FTP"
)

/** Returns true when [message] looks like a wrong username / password failure for any protocol. */
fun isAuthenticationFailureMessage(message: String?): Boolean {
    val m = message?.lowercase() ?: return false
    return "login failed" in m || "auth fail" in m || "authentication" in m ||
        "logon_failure" in m || "access_denied" in m || "not logged in" in m
}

/**
 * Real remote network client engine for FTP, FTPS, SFTP (JSch with strict host-key verification),
 * and SMB2/3 (SMBJ), plus local subnet LAN service discovery.
 */
object RemoteNetworkClients {

    /** FileReference.metadata key carrying the saved [NetworkProfileEntity.id] a remote item belongs to. */
    const val REMOTE_PROFILE_ID_KEY = "remoteProfileId"

    /**
     * Rejects remote entry names containing path separators, null bytes, or dot-traversal tokens
     * so a malicious FTP/SFTP/SMB server cannot trick the app into writing outside its target folder.
     */
    fun isSafeRemoteEntryName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        if (name == "." || name == "..") return false
        if (name.contains('/') || name.contains('\\') || name.contains('\u0000')) return false
        if (name.any { it.code < 0x20 || it.code == 0x7F }) return false
        return true
    }

    private fun sanitizeRemoteServerReply(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.replace(Regex("[\r\n\u0000-\u001F\u007F]+"), " ").trim().take(200)
    }

    /**
     * Lists a remote directory on an FTP, FTPS, SFTP, or SMB2/3 server using [profile] and [decryptedSecret].
     */
    suspend fun listRemoteDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): Result<List<FileReference>> = withContext(Dispatchers.IO) {
        runCatching {
            val safePath = validateRemotePath(remotePath)
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> listFtpDirectory(profile, decryptedSecret, safePath)
                "SFTP" -> listSftpDirectory(profile, decryptedSecret, safePath)
                "SMB" -> listSmbDirectory(profile, decryptedSecret, safePath)
                else -> throw IllegalArgumentException("Unsupported network protocol: ${profile.protocol}")
            }
        }
    }

    suspend fun downloadRemoteFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteFile: FileReference,
        localDestinationFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeRemotePath = validateRemotePath(remoteFile.uriOrPath)
            localDestinationFile.parentFile?.mkdirs()
            try {
                when (profile.protocol.uppercase()) {
                    "FTP", "FTPS" -> downloadFtpFile(profile, decryptedSecret, safeRemotePath, localDestinationFile)
                    "SFTP" -> downloadSftpFile(profile, decryptedSecret, safeRemotePath, localDestinationFile)
                    "SMB" -> downloadSmbFile(profile, decryptedSecret, safeRemotePath, localDestinationFile)
                    else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
                }
            } catch (e: Exception) {
                runCatching { if (localDestinationFile.exists()) localDestinationFile.delete() }
                throw e
            }
            localDestinationFile
        }
    }

    /**
     * Opens a direct streaming network [InputStream] for reading bytes from a remote FTP/FTPS/SFTP/SMB file.
     * Closing the returned stream cleanly finishes pending protocol transactions and closes the connection.
     */
    suspend fun openRemoteInputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): InputStream = withContext(Dispatchers.IO) {
        val safePath = validateRemotePath(remotePath)
        when (profile.protocol.uppercase()) {
            "FTP", "FTPS" -> openFtpInputStream(profile, decryptedSecret, safePath)
            "SFTP" -> openSftpInputStream(profile, decryptedSecret, safePath)
            "SMB" -> openSmbInputStream(profile, decryptedSecret, safePath)
            else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
        }
    }

    /**
     * Opens a direct streaming network [OutputStream] for writing bytes to a remote FTP/FTPS/SFTP/SMB file.
     * Closing the returned stream cleanly finishes pending protocol transactions and closes the connection.
     */
    suspend fun openRemoteOutputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteTargetFilePath: String
    ): OutputStream = withContext(Dispatchers.IO) {
        val safePath = validateRemotePath(remoteTargetFilePath)
        when (profile.protocol.uppercase()) {
            "FTP", "FTPS" -> openFtpOutputStream(profile, decryptedSecret, safePath)
            "SFTP" -> openSftpOutputStream(profile, decryptedSecret, safePath)
            "SMB" -> openSmbOutputStream(profile, decryptedSecret, safePath)
            else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
        }
    }

    suspend fun uploadLocalFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        localSourceFile: File,
        remoteParentDirPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safeParent = validateRemotePath(remoteParentDirPath)
            if (!isSafeRemoteEntryName(localSourceFile.name)) {
                throw SecurityException("Invalid local filename for remote upload: '${localSourceFile.name}'")
            }
            val remoteTarget = validateRemotePath(
                if (safeParent.endsWith("/")) "$safeParent${localSourceFile.name}" else "$safeParent/${localSourceFile.name}"
            )
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> uploadFtpFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                "SFTP" -> uploadSftpFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                "SMB" -> uploadSmbFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
            }
            Unit
        }
    }

    internal fun validateRemotePath(path: String): String {
        if (path.isBlank()) throw IllegalArgumentException("Remote path cannot be blank")
        if (path.any { it == '\r' || it == '\n' || it == '\u0000' || it.code < 0x20 || it.code == 0x7F }) {
            throw SecurityException("Remote path contains prohibited control characters")
        }
        val segments = path.replace('\\', '/').split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Remote path contains prohibited traversal segment")
        }
        return path
    }

    suspend fun createRemoteDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteDirPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safeDirPath = validateRemotePath(remoteDirPath)
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    if (!client.makeDirectory(safeDirPath)) {
                        throw IllegalStateException("FTP MKD failed: ${sanitizeRemoteServerReply(client.replyString)}")
                    }
                }
                "SFTP" -> withSftpChannel(profile, decryptedSecret) { channel ->
                    channel.mkdir(safeDirPath)
                }
                "SMB" -> withSmbDiskShare(profile, decryptedSecret) { share ->
                    share.mkdir(safeDirPath.trim('/').replace('/', '\\'))
                }
                else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
            }
            Unit
        }
    }

    suspend fun deleteRemoteItem(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteItem: FileReference
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            validateRemotePath(remoteItem.uriOrPath)
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    val ok = if (remoteItem.isDirectory) {
                        client.removeDirectory(remoteItem.uriOrPath)
                    } else {
                        client.deleteFile(remoteItem.uriOrPath)
                    }
                    if (!ok) throw IllegalStateException("FTP delete failed: ${sanitizeRemoteServerReply(client.replyString)}")
                }
                "SFTP" -> withSftpChannel(profile, decryptedSecret) { channel ->
                    if (remoteItem.isDirectory) channel.rmdir(remoteItem.uriOrPath)
                    else channel.rm(remoteItem.uriOrPath)
                }
                "SMB" -> withSmbDiskShare(profile, decryptedSecret) { share ->
                    val smbPath = remoteItem.uriOrPath.trim('/').replace('/', '\\')
                    if (remoteItem.isDirectory) share.rmdir(smbPath, true)
                    else share.rm(smbPath)
                }
                else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
            }
            Unit
        }
    }

    suspend fun renameRemoteItem(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteItem: FileReference,
        newName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isSafeRemoteEntryName(newName)) {
                throw IllegalArgumentException("Invalid target filename: '$newName'")
            }
            val safeOldPath = validateRemotePath(remoteItem.uriOrPath)
            val parent = validateRemotePath(remoteItem.parentUriOrPath ?: "/")
            val newPath = validateRemotePath(if (parent.endsWith("/")) "$parent$newName" else "$parent/$newName")
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    if (!client.rename(safeOldPath, newPath)) {
                        throw IllegalStateException("FTP rename failed: ${sanitizeRemoteServerReply(client.replyString)}")
                    }
                }
                "SFTP" -> withSftpChannel(profile, decryptedSecret) { channel ->
                    channel.rename(remoteItem.uriOrPath, newPath)
                }
                "SMB" -> withSmbDiskShare(profile, decryptedSecret) { share ->
                    val oldSmb = remoteItem.uriOrPath.trim('/').replace('/', '\\')
                    val newSmb = newPath.trim('/').replace('/', '\\')
                    share.open(
                        oldSmb,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    ).use { entry ->
                        entry.rename(newSmb, false)
                    }
                }
                else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
            }
            Unit
        }
    }

    // ---------------------------------------------------------------------------------------------
    // FTP / FTPS Implementation (Apache Commons Net)
    // ---------------------------------------------------------------------------------------------

    private fun connectFtpClient(
        profile: NetworkProfileEntity,
        decryptedSecret: String
    ): FTPClient {
        val client: FTPClient = if (profile.protocol.equals("FTPS", ignoreCase = true)) {
            // Port 990 is the IANA implicit-FTPS port; everything else uses explicit AUTH TLS.
            FTPSClient(profile.port == 990).apply {
                isEndpointCheckingEnabled = true
            }
        } else {
            FTPClient()
        }
        client.connectTimeout = 10_000
        client.defaultTimeout = 15_000
        client.controlEncoding = "UTF-8"
        try {
            client.connect(profile.host, profile.port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw IllegalStateException("FTP server refused connection: ${sanitizeRemoteServerReply(client.replyString)}")
            }
            if (client is FTPSClient) {
                client.execPBSZ(0)
                client.execPROT("P")
            }
            val user = if (profile.isAnonymous) "anonymous" else profile.username
            val pass = if (profile.isAnonymous) "anonymous@openfile.local" else decryptedSecret
            if (user.any { it == '\r' || it == '\n' || it == '\u0000' || it.code < 0x20 || it.code == 0x7F } ||
                pass.any { it == '\r' || it == '\n' || it == '\u0000' || it.code < 0x20 || it.code == 0x7F }
            ) {
                throw SecurityException("FTP credentials contain prohibited control characters")
            }
            if (!client.login(user, pass)) {
                throw SecurityException("FTP login failed for user '$user': ${sanitizeRemoteServerReply(client.replyString)}")
            }
            if (profile.usePassiveMode) {
                client.enterLocalPassiveMode()
            } else {
                client.enterLocalActiveMode()
            }
            client.setFileType(FTP.BINARY_FILE_TYPE)
            client.bufferSize = 256 * 1024
            client.setReceiveBufferSize(512 * 1024)
            client.setSendBufferSize(512 * 1024)
            client.tcpNoDelay = true
            return client
        } catch (e: Exception) {
            runCatching { if (client.isConnected) client.disconnect() }
            throw e
        }
    }

    private fun <T> withFtpClient(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        block: (FTPClient) -> T
    ): T {
        val client = connectFtpClient(profile, decryptedSecret)
        try {
            return block(client)
        } finally {
            runCatching { if (client.isConnected) client.logout() }
            runCatching { if (client.isConnected) client.disconnect() }
        }
    }

    private fun openFtpInputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): InputStream {
        val client = connectFtpClient(profile, decryptedSecret)
        try {
            val raw = client.retrieveFileStream(remotePath)
                ?: throw IllegalStateException("FTP cannot retrieve '$remotePath': ${sanitizeRemoteServerReply(client.replyString)}")
            return object : java.io.FilterInputStream(raw) {
                private var closed = false
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                        runCatching { client.completePendingCommand() }
                    } finally {
                        runCatching { if (client.isConnected) client.logout() }
                        runCatching { if (client.isConnected) client.disconnect() }
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { if (client.isConnected) client.disconnect() }
            throw e
        }
    }

    private fun openFtpOutputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): OutputStream {
        val client = connectFtpClient(profile, decryptedSecret)
        try {
            val raw = client.storeFileStream(remotePath)
                ?: throw IllegalStateException("FTP cannot store '$remotePath': ${sanitizeRemoteServerReply(client.replyString)}")
            return object : java.io.FilterOutputStream(raw) {
                private var closed = false
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }
                override fun write(b: ByteArray) {
                    out.write(b, 0, b.size)
                }
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                        runCatching { client.completePendingCommand() }
                    } finally {
                        runCatching { if (client.isConnected) client.logout() }
                        runCatching { if (client.isConnected) client.disconnect() }
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { if (client.isConnected) client.disconnect() }
            throw e
        }
    }

    private fun listFtpDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): List<FileReference> = withFtpClient(profile, decryptedSecret) { client ->
        val normalized = remotePath.ifBlank { "/" }
        // CWD + argument-less LIST avoids servers misreading dashes/spaces in the path as ls options.
        val rawFiles = if (client.changeWorkingDirectory(normalized)) {
            client.listFiles()
        } else {
            client.listFiles(normalized)
        }
        val files = (rawFiles ?: emptyArray()).filterNotNull()
        if (files.isEmpty() && !FTPReply.isPositiveCompletion(client.replyCode)) {
            throw IllegalStateException("FTP cannot list '$normalized': ${sanitizeRemoteServerReply(client.replyString)}")
        }
        val provider = if (profile.protocol.equals("FTPS", true)) ProviderType.FTPS else ProviderType.FTP
        files.filter { isSafeRemoteEntryName(it.name) }.map { ftpFile ->
            val fullPath = if (normalized.endsWith("/")) "$normalized${ftpFile.name}" else "$normalized/${ftpFile.name}"
            FileReference(
                providerType = provider,
                uriOrPath = fullPath,
                displayName = ftpFile.name,
                parentUriOrPath = normalized,
                isDirectory = ftpFile.isDirectory,
                sizeBytes = if (ftpFile.isDirectory) 0L else ftpFile.size.coerceAtLeast(0L),
                lastModifiedEpochMs = ftpFile.timestamp?.timeInMillis ?: 0L,
                metadata = mapOf(REMOTE_PROFILE_ID_KEY to profile.id.toString())
            )
        }
    }

    private fun downloadFtpFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String,
        localFile: File
    ) = withFtpClient(profile, decryptedSecret) { client ->
        localFile.outputStream().buffered(256 * 1024).use { out ->
            if (!client.retrieveFile(remotePath, out)) {
                throw IllegalStateException("FTP download failed: ${sanitizeRemoteServerReply(client.replyString)}")
            }
        }
    }

    private fun uploadFtpFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        localFile: File,
        remotePath: String
    ) = withFtpClient(profile, decryptedSecret) { client ->
        localFile.inputStream().buffered(256 * 1024).use { input ->
            if (!client.storeFile(remotePath, input)) {
                throw IllegalStateException("FTP upload failed: ${sanitizeRemoteServerReply(client.replyString)}")
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // SFTP Implementation (JSch with strict SHA-256 Host-Key Fingerprint Verification)
    // ---------------------------------------------------------------------------------------------

    private fun connectSftpChannel(
        profile: NetworkProfileEntity,
        decryptedSecret: String
    ): Pair<com.jcraft.jsch.Session, ChannelSftp> {
        val jsch = JSch()
        // If decryptedSecret looks like an OpenSSH/PEM private key, load as identity
        val isPrivateKey = decryptedSecret.contains("-----BEGIN ")
        if (isPrivateKey) {
            val keyBytes = decryptedSecret.toByteArray(Charsets.UTF_8)
            try {
                jsch.addIdentity(
                    "openfile_key",
                    keyBytes,
                    null,
                    null
                )
            } finally {
                keyBytes.fill(0)
            }
        }

        val session = jsch.getSession(profile.username, profile.host, profile.port)
        if (!isPrivateKey) {
            session.setPassword(decryptedSecret)
        }

        // Strict Host-Key Verification: never set StrictHostKeyChecking=no silently
        val pinnedFingerprint = profile.expectedHostKeyFingerprint?.trim()
        session.hostKeyRepository = object : HostKeyRepository {
            override fun check(host: String, key: ByteArray): Int {
                val actualFingerprint = computeSshKeySha256Fingerprint(key)
                if (pinnedFingerprint.isNullOrBlank()) {
                    throw SshHostKeyVerificationRequiredException(
                        host = profile.host,
                        port = profile.port,
                        keyType = "SSH Host Key",
                        sha256Fingerprint = actualFingerprint,
                        mismatchWithPinned = false
                    )
                }
                return if (java.security.MessageDigest.isEqual(
                        pinnedFingerprint.toByteArray(Charsets.UTF_8),
                        actualFingerprint.toByteArray(Charsets.UTF_8)
                    )
                ) {
                    HostKeyRepository.OK
                } else {
                    throw SshHostKeyVerificationRequiredException(
                        host = profile.host,
                        port = profile.port,
                        keyType = "SSH Host Key",
                        sha256Fingerprint = actualFingerprint,
                        mismatchWithPinned = true
                    )
                }
            }

            override fun add(hostkey: HostKey?, ui: UserInfo?) {}
            override fun remove(host: String?, type: String?) {}
            override fun remove(host: String?, type: String?, key: ByteArray?) {}
            override fun getKnownHostsRepositoryID(): String = "openfile_known_hosts"
            override fun getHostKey(): Array<HostKey> = emptyArray()
            override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
        }

        val config = Properties().apply {
            put("StrictHostKeyChecking", "ask")
        }
        session.setConfig(config)
        session.connect(12_000)
        try {
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(12_000)
            return session to channel
        } catch (e: Exception) {
            runCatching { session.disconnect() }
            throw e
        }
    }

    private fun <T> withSftpChannel(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        block: (ChannelSftp) -> T
    ): T {
        val (session, channel) = connectSftpChannel(profile, decryptedSecret)
        try {
            return block(channel)
        } finally {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
        }
    }

    private fun openSftpInputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): InputStream {
        val (session, channel) = connectSftpChannel(profile, decryptedSecret)
        try {
            val raw = channel.get(remotePath)
            return object : java.io.FilterInputStream(raw) {
                private var closed = false
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                    } finally {
                        runCatching { channel.disconnect() }
                        runCatching { session.disconnect() }
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
            throw e
        }
    }

    private fun openSftpOutputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): OutputStream {
        val (session, channel) = connectSftpChannel(profile, decryptedSecret)
        try {
            val raw = channel.put(remotePath)
            return object : java.io.FilterOutputStream(raw) {
                private var closed = false
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }
                override fun write(b: ByteArray) {
                    out.write(b, 0, b.size)
                }
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                    } finally {
                        runCatching { channel.disconnect() }
                        runCatching { session.disconnect() }
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { channel.disconnect() }
            runCatching { session.disconnect() }
            throw e
        }
    }

    private fun computeSshKeySha256Fingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        val b64 = android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        return "SHA256:$b64"
    }

    private fun listSftpDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): List<FileReference> = withSftpChannel(profile, decryptedSecret) { channel ->
        val normalized = remotePath.ifBlank { runCatching { channel.home }.getOrNull() ?: "/" }
        @Suppress("UNCHECKED_CAST")
        val rawVector = channel.ls(normalized) as Vector<ChannelSftp.LsEntry>
        rawVector.filter { isSafeRemoteEntryName(it.filename) }.map { entry ->
            val attrs = entry.attrs
            val fullPath = if (normalized.endsWith("/")) "$normalized${entry.filename}" else "$normalized/${entry.filename}"
            // Symlinked folders report isDir=false; resolve the target so they stay browsable.
            val isDirectory = attrs.isDir ||
                (attrs.isLink && runCatching { channel.stat(fullPath).isDir }.getOrDefault(false))
            FileReference(
                providerType = ProviderType.SFTP,
                uriOrPath = fullPath,
                displayName = entry.filename,
                parentUriOrPath = normalized,
                isDirectory = isDirectory,
                sizeBytes = if (isDirectory) 0L else attrs.size,
                lastModifiedEpochMs = attrs.mTime * 1000L,
                metadata = mapOf(
                    "permissions" to attrs.permissionsString,
                    REMOTE_PROFILE_ID_KEY to profile.id.toString()
                )
            )
        }
    }

    private fun downloadSftpFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String,
        localFile: File
    ) = withSftpChannel(profile, decryptedSecret) { channel ->
        localFile.outputStream().buffered(256 * 1024).use { out ->
            channel.get(remotePath, out)
        }
    }

    private fun uploadSftpFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        localFile: File,
        remotePath: String
    ) = withSftpChannel(profile, decryptedSecret) { channel ->
        localFile.inputStream().buffered(256 * 1024).use { input ->
            channel.put(input, remotePath)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // SMB2 / SMB3 Implementation (SMBJ)
    // ---------------------------------------------------------------------------------------------

    private class SmbResourceHolder(
        val client: SMBClient,
        val connection: com.hierynomus.smbj.connection.Connection,
        val session: com.hierynomus.smbj.session.Session,
        val share: DiskShare
    ) : java.io.Closeable {
        override fun close() {
            runCatching { share.close() }
            runCatching { session.close() }
            runCatching { connection.close() }
            runCatching { client.close() }
        }
    }

    private fun connectSmbShare(
        profile: NetworkProfileEntity,
        decryptedSecret: String
    ): SmbResourceHolder {
        val shareName = profile.shareName.ifBlank {
            profile.remoteInitialPath.trim('/').substringBefore('/').ifBlank { "Public" }
        }
        if (!isSafeRemoteEntryName(shareName)) {
            throw SecurityException("Invalid SMB share name: '$shareName'")
        }
        val smbConfig = SmbConfig.builder()
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build()
        val client = SMBClient(smbConfig)
        var connection: com.hierynomus.smbj.connection.Connection? = null
        var session: com.hierynomus.smbj.session.Session? = null
        try {
            connection = client.connect(profile.host, profile.port)
            val authContext = if (profile.isAnonymous) {
                AuthenticationContext.anonymous()
            } else {
                val domain = profile.username.substringBefore('\\', "")
                val user = profile.username.substringAfter('\\')
                AuthenticationContext(user, decryptedSecret.toCharArray(), domain.ifBlank { null })
            }
            session = connection.authenticate(authContext)
            val share = session.connectShare(shareName) as? DiskShare
                ?: throw IllegalStateException("SMB share '$shareName' is not a DiskShare.")
            return SmbResourceHolder(client, connection, session, share)
        } catch (e: Exception) {
            runCatching { session?.close() }
            runCatching { connection?.close() }
            runCatching { client.close() }
            throw e
        }
    }

    private fun <T> withSmbDiskShare(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        block: (DiskShare) -> T
    ): T {
        val holder = connectSmbShare(profile, decryptedSecret)
        try {
            return block(holder.share)
        } finally {
            holder.close()
        }
    }

    private fun openSmbInputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): InputStream {
        val holder = connectSmbShare(profile, decryptedSecret)
        try {
            val smbPath = remotePath.trim('/').replace('/', '\\')
            val file = holder.share.openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            val raw = file.inputStream
            return object : java.io.FilterInputStream(raw) {
                private var closed = false
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                        runCatching { file.close() }
                    } finally {
                        holder.close()
                    }
                }
            }
        } catch (e: Exception) {
            holder.close()
            throw e
        }
    }

    private fun openSmbOutputStream(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): OutputStream {
        val holder = connectSmbShare(profile, decryptedSecret)
        try {
            val smbPath = remotePath.trim('/').replace('/', '\\')
            val file = holder.share.openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_WRITE),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                null
            )
            val raw = file.outputStream
            return object : java.io.FilterOutputStream(raw) {
                private var closed = false
                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                }
                override fun write(b: ByteArray) {
                    out.write(b, 0, b.size)
                }
                override fun close() {
                    if (closed) return
                    closed = true
                    try {
                        super.close()
                        runCatching { file.close() }
                    } finally {
                        holder.close()
                    }
                }
            }
        } catch (e: Exception) {
            holder.close()
            throw e
        }
    }

    private fun listSmbDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String
    ): List<FileReference> = withSmbDiskShare(profile, decryptedSecret) { share ->
        val smbDir = remotePath.trim('/').replace('/', '\\')
        val entries = share.list(smbDir)
        entries.filter { isSafeRemoteEntryName(it.fileName) }.map { info ->
            val isDir = (info.fileAttributes and 0x10L) != 0L // FILE_ATTRIBUTE_DIRECTORY
            val childPath = if (remotePath.isBlank() || remotePath == "/") {
                "/${info.fileName}"
            } else {
                "${remotePath.trimEnd('/')}/${info.fileName}"
            }
            FileReference(
                providerType = ProviderType.SMB,
                uriOrPath = childPath,
                displayName = info.fileName,
                parentUriOrPath = remotePath.ifBlank { "/" },
                isDirectory = isDir,
                sizeBytes = if (isDir) 0L else info.endOfFile,
                lastModifiedEpochMs = info.lastWriteTime.toEpochMillis(),
                metadata = mapOf(REMOTE_PROFILE_ID_KEY to profile.id.toString())
            )
        }
    }

    private fun downloadSmbFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remotePath: String,
        localFile: File
    ) = withSmbDiskShare(profile, decryptedSecret) { share ->
        val smbPath = remotePath.trim('/').replace('/', '\\')
        share.openFile(
            smbPath,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null
        ).use { remoteFile ->
            remoteFile.inputStream.use { input ->
                localFile.outputStream().buffered(256 * 1024).use { out ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            }
        }
    }

    private fun uploadSmbFile(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        localFile: File,
        remotePath: String
    ) = withSmbDiskShare(profile, decryptedSecret) { share ->
        val smbPath = remotePath.trim('/').replace('/', '\\')
        share.openFile(
            smbPath,
            EnumSet.of(AccessMask.GENERIC_WRITE),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OVERWRITE_IF,
            null
        ).use { remoteFile ->
            remoteFile.outputStream.use { out ->
                localFile.inputStream().buffered(256 * 1024).use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            }
        }
    }

    data class LanScanPortSpec(
        val port: Int,
        val protocolLabel: String,
        val protocol: String,
        val defaultFriendlyName: String,
        /**
         * When true, a connected socket must present a matching protocol greeting banner
         * (e.g., `220` for FTP or `SSH-` for SFTP) so unrelated high-port services are ignored.
         */
        val requireBanner: Boolean = false
    )

    val DEFAULT_LAN_SCAN_PORTS: List<LanScanPortSpec> = listOf(
        // Standard & widely used FTP servers (desktop, NAS, router, OpenFile, File Manager+, MiXplorer, WiFi FTP, Xiaomi, Cx, Primitive FTPd)
        LanScanPortSpec(21, "FTP", "FTP", "FTP Server", requireBanner = false),
        LanScanPortSpec(2121, "FTP (OpenFile / File Manager+ / Alt)", "FTP", "FTP Server", requireBanner = false),
        LanScanPortSpec(2221, "FTP (WiFi FTP / File Manager+ / Solid)", "FTP", "FTP Server", requireBanner = false),
        LanScanPortSpec(3721, "FTP (File Manager+ / Xiaomi / Cx / ES)", "FTP", "FTP Server", requireBanner = false),
        LanScanPortSpec(4721, "FTP (File Manager+ / Alt)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(2120, "FTP (File Manager+ / Alt)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(2122, "FTP (Alt Android)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(5234, "FTP (File Manager+ / Alt)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(8021, "FTP (Termux / Alt)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(8888, "FTP (Alt Android)", "FTP", "FTP Server", requireBanner = true),
        LanScanPortSpec(12345, "FTP (Primitive FTPd)", "FTP", "Primitive FTPd", requireBanner = true),
        LanScanPortSpec(990, "FTPS (Implicit TLS)", "FTPS", "FTPS Server", requireBanner = false),
        // SMB & SFTP/SSH
        LanScanPortSpec(445, "SMB2/3 Share", "SMB", "SMB Share", requireBanner = false),
        LanScanPortSpec(22, "SFTP / SSH", "SFTP", "SFTP Server", requireBanner = false),
        LanScanPortSpec(2222, "SFTP / SSH (Alt)", "SFTP", "SFTP Server", requireBanner = true),
        LanScanPortSpec(8022, "SFTP / SSH (Termux)", "SFTP", "SFTP Server", requireBanner = true)
    )

    /** Primary ports scanned first across the full /24 subnet so common FTP/SMB/SFTP servers appear immediately. */
    private val PRIMARY_LAN_SCAN_PORTS: Set<Int> = setOf(2121, 2221, 3721, 21, 445, 22)

    /**
     * Returns true when [ip] is a loopback address (`127.0.0.0/8`, `::1`, `localhost`),
     * unspecified (`0.0.0.0`), link-local (`169.254.x.x`), or belongs to this device's own
     * [excludedIps]. Prevents self-discovery and `127.x.x.x` entries in LAN scan results.
     */
    internal fun isLoopbackOrExcludedIp(ip: String, excludedIps: Set<String> = emptySet()): Boolean {
        val clean = ip.trim().lowercase()
        if (clean.isBlank()) return true
        if (clean == "localhost" || clean == "::1" || clean == "0:0:0:0:0:0:0:1" || clean == "0.0.0.0") return true
        if (clean.startsWith("127.") || clean.startsWith("169.254.") || clean.startsWith("fe80:")) return true
        return excludedIps.any { it.trim().equals(clean, ignoreCase = true) }
    }

    /**
     * Scans the local /24 subnet for responsive FTP, FTPS, SFTP/SSH, and SMB servers,
     * excluding loopback (`127.x.x.x`) and this device's own IP address.
     */
    suspend fun scanLocalNetworkForFileServers(
        localIp: String,
        onHostFound: (DiscoveredLanHost) -> Unit = {}
    ): List<DiscoveredLanHost> = scanLocalNetworkForFileServers(
        localIps = listOf(localIp),
        onHostFound = onHostFound
    )

    /**
     * Scans all active local /24 subnets concurrently for responsive FTP (including OpenFile,
     * File Manager+, FileZilla, vsFTPd, WiFi FTP Server, Xiaomi/Cx/ES, Solid Explorer, MiXplorer,
     * Primitive FTPd, and standard port 21), FTPS, SFTP/SSH, and SMB hosts.
     *
     * Key reliability & privacy guarantees:
     * - Never scans or reports loopback (`127.0.0.0/8`) or this device's own local IPs.
     * - Uses a two-tier port-outer sweep with Wi-Fi Power-Save-friendly timeouts (`550ms`+) and
     *   bounded concurrency (`48`) so sleeping phones on the same home Wi-Fi router wake up and
     *   respond instead of timing out under a 4,000-socket flood.
     * - Never aborts remaining ports on a host due to `SocketTimeoutException` (which occurs on
     *   firewalled desktop/mobile hosts that silently drop closed ports); only skips a host when
     *   the kernel reports `NoRouteToHostException`.
     */
    suspend fun scanLocalNetworkForFileServers(
        localIps: List<String>,
        excludedLocalIps: Set<String> = emptySet(),
        onHostFound: (DiscoveredLanHost) -> Unit = {},
        ports: List<LanScanPortSpec> = DEFAULT_LAN_SCAN_PORTS
    ): List<DiscoveredLanHost> = withContext(Dispatchers.IO) {
        val discoveredByKey = ConcurrentHashMap<String, DiscoveredLanHost>()
        val unreachableHosts = ConcurrentHashMap.newKeySet<String>()
        val aliveHosts = ConcurrentHashMap.newKeySet<String>()

        val validLocalIps = localIps
            .map { it.trim() }
            .filter { it.isNotBlank() && FtpServerEngine.isPrivateLanIpv4(it) }
            .distinct()

        // Always exclude this device's own IPs (plus any additional caller-supplied local IPs)
        val allExcludedIps = linkedSetOf<String>().apply {
            add("127.0.0.1")
            addAll(validLocalIps)
            addAll(excludedLocalIps)
        }

        fun addResult(host: DiscoveredLanHost) {
            if (isLoopbackOrExcludedIp(host.ipAddress, allExcludedIps)) return
            val key = "${host.ipAddress}:${host.port}"
            if (discoveredByKey.putIfAbsent(key, host) == null) {
                onHostFound(host)
            }
        }

        val prefixesToScan = linkedSetOf<String>()
        for (ip in validLocalIps) {
            val prefix = ip.substringBeforeLast('.', "")
            if (prefix.isNotBlank() && !prefix.startsWith("127.")) {
                prefixesToScan.add(prefix)
            }
        }
        if (prefixesToScan.isEmpty()) {
            // Fallback when no active private LAN IP was detected
            prefixesToScan.add("192.168.43")
            prefixesToScan.add("192.168.1")
            prefixesToScan.add("192.168.0")
        }

        // 1. High-priority targets: subnet gateways, hotspot/Wi-Fi Direct hosts, and ARP neighbors
        //    (strictly excluding loopback and this device's own IPs)
        val priorityIps = linkedSetOf<String>()
        for (prefix in prefixesToScan) {
            val gw = "$prefix.1"
            if (!isLoopbackOrExcludedIp(gw, allExcludedIps)) priorityIps.add(gw)
        }
        if (!isLoopbackOrExcludedIp("192.168.43.1", allExcludedIps)) priorityIps.add("192.168.43.1")
        if (!isLoopbackOrExcludedIp("192.168.49.1", allExcludedIps)) priorityIps.add("192.168.49.1")
        readArpNeighborIps(prefixesToScan)
            .filterNot { isLoopbackOrExcludedIp(it, allExcludedIps) }
            .forEach { priorityIps.add(it) }

        val prioritySemaphore = Semaphore(48)
        coroutineScope {
            val priorityJobs = priorityIps.flatMap { ip ->
                ports.map { spec ->
                    async {
                        if (ip in unreachableHosts) return@async null
                        prioritySemaphore.withPermit {
                            if (ip in unreachableHosts) return@withPermit null
                            probeSinglePort(
                                ip = ip,
                                spec = spec,
                                connectTimeoutMs = 600,
                                bannerTimeoutMs = 1_200,
                                unreachableHosts = unreachableHosts,
                                aliveHosts = aliveHosts
                            )
                        }
                    }
                }
            }
            priorityJobs.awaitAll().filterNotNull().forEach(::addResult)
        }

        val primarySpecs = ports.filter { it.port in PRIMARY_LAN_SCAN_PORTS }.ifEmpty { ports }
        val secondarySpecs = ports.filter { it.port !in PRIMARY_LAN_SCAN_PORTS }

        val sweepCandidates = prefixesToScan.flatMap { prefix ->
            (1..254).mapNotNull { octet ->
                val candidateIp = "$prefix.$octet"
                if (candidateIp in priorityIps || isLoopbackOrExcludedIp(candidateIp, allExcludedIps)) {
                    null
                } else {
                    candidateIp
                }
            }
        }

        // 2. Tier 1: Port-outer sweep of primary FTP/SMB/SFTP ports across the /24 subnet.
        //    Bounded to 48 concurrent sockets with a 550ms connect timeout so sleeping Android
        //    devices on a shared Wi-Fi router can wake from DTIM power-save and complete ARP + SYN.
        val tier1Semaphore = Semaphore(48)
        coroutineScope {
            val jobs = primarySpecs.flatMap { spec ->
                sweepCandidates.map { candidateIp ->
                    async {
                        if (candidateIp in unreachableHosts) return@async null
                        tier1Semaphore.withPermit {
                            if (candidateIp in unreachableHosts) return@withPermit null
                            probeSinglePort(
                                ip = candidateIp,
                                spec = spec,
                                connectTimeoutMs = 550,
                                bannerTimeoutMs = 1_200,
                                unreachableHosts = unreachableHosts,
                                aliveHosts = aliveHosts
                            )
                        }
                    }
                }
            }
            jobs.awaitAll().filterNotNull().forEach(::addResult)
        }

        // 3. Tier 2: Probe secondary/third-party alt ports (File Manager+, Primitive FTPd, Termux, etc.)
        //    on every host that proved reachable during Tier 1 (open port or TCP RST).
        if (secondarySpecs.isNotEmpty()) {
            val tier2Targets = aliveHosts.filter { it !in priorityIps && !isLoopbackOrExcludedIp(it, allExcludedIps) }
            if (tier2Targets.isNotEmpty()) {
                val tier2Semaphore = Semaphore(48)
                coroutineScope {
                    val jobs = tier2Targets.flatMap { aliveIp ->
                        secondarySpecs.map { spec ->
                            async {
                                if (aliveIp in unreachableHosts) return@async null
                                tier2Semaphore.withPermit {
                                    if (aliveIp in unreachableHosts) return@withPermit null
                                    probeSinglePort(
                                        ip = aliveIp,
                                        spec = spec,
                                        connectTimeoutMs = 650,
                                        bannerTimeoutMs = 1_200,
                                        unreachableHosts = unreachableHosts,
                                        aliveHosts = aliveHosts
                                    )
                                }
                            }
                        }
                    }
                    jobs.awaitAll().filterNotNull().forEach(::addResult)
                }
            }
        }

        discoveredByKey.values.sortedWith(compareBy<DiscoveredLanHost>({ it.ipAddress }, { it.port }))
    }

    internal suspend fun probeHostPorts(
        ip: String,
        timeoutMs: Int = 450,
        ports: List<LanScanPortSpec> = DEFAULT_LAN_SCAN_PORTS
    ): List<DiscoveredLanHost> = coroutineScope {
        val unreachableHosts = ConcurrentHashMap.newKeySet<String>()
        ports.map { spec ->
            async(Dispatchers.IO) {
                if (ip in unreachableHosts) return@async null
                probeSinglePort(
                    ip = ip,
                    spec = spec,
                    connectTimeoutMs = timeoutMs,
                    bannerTimeoutMs = 1_200,
                    unreachableHosts = unreachableHosts
                )
            }
        }.awaitAll().filterNotNull()
    }

    internal fun probeSinglePort(
        ip: String,
        spec: LanScanPortSpec,
        connectTimeoutMs: Int = 550,
        bannerTimeoutMs: Int = 1_200,
        unreachableHosts: MutableSet<String>? = null,
        aliveHosts: MutableSet<String>? = null
    ): DiscoveredLanHost? {
        return try {
            Socket().use { socket ->
                socket.reuseAddress = true
                socket.connect(InetSocketAddress(ip, spec.port), connectTimeoutMs)
                aliveHosts?.add(ip)

                when (spec.protocol) {
                    "FTP" -> {
                        val banner = readInitialBannerLine(socket, bannerTimeoutMs)
                        // Politely close FTP control session so remote servers don't log abrupt disconnects
                        runCatching {
                            socket.getOutputStream().write("QUIT\r\n".toByteArray(Charsets.US_ASCII))
                            socket.getOutputStream().flush()
                        }
                        if (banner != null) {
                            if (!isValidFtpBanner(banner)) {
                                // Explicitly non-FTP service (e.g. HTTP, SSH, proxy)
                                return null
                            }
                            val friendly = deriveFriendlyNameFromFtpBanner(banner, spec.defaultFriendlyName)
                            val label = if (friendly.contains("OpenFile", ignoreCase = true)) {
                                "FTP (OpenFile)"
                            } else {
                                spec.protocolLabel
                            }
                            DiscoveredLanHost(
                                ipAddress = ip,
                                port = spec.port,
                                protocolGuess = label,
                                bannerOrName = "$friendly • $ip",
                                protocol = "FTP"
                            )
                        } else {
                            // No banner within timeout: reject ambiguous high ports, accept well-known FTP ports
                            if (spec.requireBanner) return null
                            DiscoveredLanHost(
                                ipAddress = ip,
                                port = spec.port,
                                protocolGuess = spec.protocolLabel,
                                bannerOrName = "${spec.defaultFriendlyName} • $ip",
                                protocol = "FTP"
                            )
                        }
                    }

                    "SFTP" -> {
                        val banner = readInitialBannerLine(socket, bannerTimeoutMs)
                        if (banner != null) {
                            if (!banner.startsWith("SSH-", ignoreCase = true)) {
                                return null
                            }
                            val friendly = deriveFriendlyNameFromSshBanner(banner, spec.defaultFriendlyName)
                            DiscoveredLanHost(
                                ipAddress = ip,
                                port = spec.port,
                                protocolGuess = spec.protocolLabel,
                                bannerOrName = "$friendly • $ip",
                                protocol = "SFTP"
                            )
                        } else {
                            if (spec.requireBanner) return null
                            DiscoveredLanHost(
                                ipAddress = ip,
                                port = spec.port,
                                protocolGuess = spec.protocolLabel,
                                bannerOrName = "${spec.defaultFriendlyName} • $ip",
                                protocol = "SFTP"
                            )
                        }
                    }

                    "SMB" -> {
                        // Verify the host actually speaks SMB1/2/3 via a standard Negotiate probe
                        // so non-SMB services on port 445 are never falsely listed.
                        if (!verifySmbProtocol(socket, bannerTimeoutMs)) {
                            return null
                        }
                        val friendlyName = if (ip.endsWith(".1")) {
                            "Router / Gateway SMB"
                        } else {
                            spec.defaultFriendlyName
                        }
                        DiscoveredLanHost(
                            ipAddress = ip,
                            port = spec.port,
                            protocolGuess = spec.protocolLabel,
                            bannerOrName = "$friendlyName • $ip",
                            protocol = "SMB"
                        )
                    }

                    else -> {
                        // FTPS (implicit TLS)
                        DiscoveredLanHost(
                            ipAddress = ip,
                            port = spec.port,
                            protocolGuess = spec.protocolLabel,
                            bannerOrName = "${spec.defaultFriendlyName} • $ip",
                            protocol = spec.protocol
                        )
                    }
                }
            }
        } catch (_: ConnectException) {
            // TCP RST proves the host is online on the LAN even though this specific port is closed
            aliveHosts?.add(ip)
            null
        } catch (_: NoRouteToHostException) {
            unreachableHosts?.add(ip)
            null
        } catch (_: SocketTimeoutException) {
            // Do NOT mark host unreachable on timeout: firewalled hosts silently drop closed ports
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Sends a minimal standard SMB1→SMB2/3 Negotiate Protocol Request over NetBIOS Session Service
     * and checks for the 4-byte SMB2 (`\xFE S M B`) or SMB1 (`\xFF S M B`) response magic.
     */
    internal fun verifySmbProtocol(socket: Socket, timeoutMs: Int): Boolean {
        return try {
            socket.soTimeout = timeoutMs
            val negotiateRequest = byteArrayOf(
                // 4-byte NetBIOS Session Service header (length = 69 = 0x45)
                0x00, 0x00, 0x00, 0x45,
                // 32-byte SMB1 header: 0xFF 'S' 'M' 'B', Command = SMB_COM_NEGOTIATE (0x72)
                0xFF.toByte(), 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte(),
                0x72, 0x00, 0x00, 0x00, 0x00, 0x18, 0x53, 0xC8.toByte(),
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x00,
                // WordCount = 0, ByteCount = 34 (0x0022 LE)
                0x00, 0x22, 0x00,
                // Dialects: "NT LM 0.12", "SMB 2.002", "SMB 2.???"
                0x02, 'N'.code.toByte(), 'T'.code.toByte(), ' '.code.toByte(), 'L'.code.toByte(),
                'M'.code.toByte(), ' '.code.toByte(), '0'.code.toByte(), '.'.code.toByte(),
                '1'.code.toByte(), '2'.code.toByte(), 0x00,
                0x02, 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte(), ' '.code.toByte(),
                '2'.code.toByte(), '.'.code.toByte(), '0'.code.toByte(), '0'.code.toByte(),
                '2'.code.toByte(), 0x00,
                0x02, 'S'.code.toByte(), 'M'.code.toByte(), 'B'.code.toByte(), ' '.code.toByte(),
                '2'.code.toByte(), '.'.code.toByte(), '?'.code.toByte(), '?'.code.toByte(),
                '?'.code.toByte(), 0x00
            )
            val out = socket.getOutputStream()
            out.write(negotiateRequest)
            out.flush()

            val header = ByteArray(8)
            val input = socket.getInputStream()
            var readTotal = 0
            while (readTotal < header.size) {
                val n = input.read(header, readTotal, header.size - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            if (readTotal < 8) return false
            val isSmb2 = header[4] == 0xFE.toByte() &&
                header[5] == 'S'.code.toByte() &&
                header[6] == 'M'.code.toByte() &&
                header[7] == 'B'.code.toByte()
            val isSmb1 = header[4] == 0xFF.toByte() &&
                header[5] == 'S'.code.toByte() &&
                header[6] == 'M'.code.toByte() &&
                header[7] == 'B'.code.toByte()
            isSmb2 || isSmb1
        } catch (_: Exception) {
            false
        }
    }

    private fun readInitialBannerLine(socket: Socket, timeoutMs: Int): String? {
        return try {
            socket.soTimeout = timeoutMs
            val input = socket.getInputStream()
            val buf = ByteArray(256)
            var count = 0
            while (count < buf.size) {
                val b = input.read()
                if (b == -1) break
                if (b == '\n'.code) break
                if (b != '\r'.code) {
                    buf[count++] = b.toByte()
                }
            }
            if (count == 0) return null
            String(buf, 0, count, Charsets.UTF_8)
                .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    internal fun isValidFtpBanner(banner: String): Boolean {
        val trimmed = banner.trim()
        return trimmed.startsWith("220 ") || trimmed.startsWith("220-") || trimmed == "220"
    }

    internal fun deriveFriendlyNameFromFtpBanner(banner: String, fallbackName: String): String {
        val body = banner.trim()
            .removePrefix("220-")
            .removePrefix("220")
            .trim()
        if (body.isBlank()) return fallbackName
        val lower = body.lowercase()
        return when {
            "openfile" in lower -> "OpenFile FTP"
            "filezilla" in lower -> "FileZilla Server"
            "vsftpd" in lower -> "vsFTPd"
            "proftpd" in lower -> "ProFTPD"
            "pure-ftpd" in lower -> "Pure-FTPd"
            "microsoft ftp" in lower -> "Microsoft FTP"
            "file manager" in lower || "filemanager" in lower -> "File Manager+ FTP"
            "mixplorer" in lower -> "MiXplorer FTP"
            "primitive" in lower || "pftpd" in lower -> "Primitive FTPd"
            "solid explorer" in lower -> "Solid Explorer FTP"
            "swiftp" in lower -> "SwiFTP Server"
            "synology" in lower -> "Synology FTP"
            "service ready for new user" in lower || "apache" in lower || "mina" in lower -> "FTP Server"
            else -> body.take(36).trim().ifBlank { fallbackName }
        }
    }

    internal fun deriveFriendlyNameFromSshBanner(banner: String, fallbackName: String): String {
        val clean = banner.trim()
        val software = clean.substringAfter("SSH-2.0-", "").substringBefore(' ').trim()
        val lower = clean.lowercase()
        return when {
            "openssh" in lower -> "OpenSSH SFTP"
            "dropbear" in lower -> "Dropbear SFTP"
            "mina" in lower || "sshd" in lower -> "SFTP Server"
            software.isNotBlank() -> software.take(32)
            else -> fallbackName
        }
    }

    private fun readArpNeighborIps(allowedPrefixes: Set<String>): List<String> {
        return runCatching {
            val arpFile = File("/proc/net/arp")
            if (!arpFile.exists() || !arpFile.canRead()) return@runCatching emptyList()
            arpFile.readLines()
                .drop(1)
                .mapNotNull { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size < 4) return@mapNotNull null
                    val ip = cols[0]
                    val flags = cols[2]
                    val mac = cols[3]
                    if (flags == "0x0" || mac == "00:00:00:00:00:00") return@mapNotNull null
                    val prefix = ip.substringBeforeLast('.', "")
                    if (prefix in allowedPrefixes) ip else null
                }
        }.getOrDefault(emptyList())
    }
}
