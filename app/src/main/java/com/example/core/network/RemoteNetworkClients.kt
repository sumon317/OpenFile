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
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.EnumSet
import java.util.Properties
import java.util.Vector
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
        return true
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
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> listFtpDirectory(profile, decryptedSecret, remotePath)
                "SFTP" -> listSftpDirectory(profile, decryptedSecret, remotePath)
                "SMB" -> listSmbDirectory(profile, decryptedSecret, remotePath)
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
            localDestinationFile.parentFile?.mkdirs()
            try {
                when (profile.protocol.uppercase()) {
                    "FTP", "FTPS" -> downloadFtpFile(profile, decryptedSecret, remoteFile.uriOrPath, localDestinationFile)
                    "SFTP" -> downloadSftpFile(profile, decryptedSecret, remoteFile.uriOrPath, localDestinationFile)
                    "SMB" -> downloadSmbFile(profile, decryptedSecret, remoteFile.uriOrPath, localDestinationFile)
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
        when (profile.protocol.uppercase()) {
            "FTP", "FTPS" -> openFtpInputStream(profile, decryptedSecret, remotePath)
            "SFTP" -> openSftpInputStream(profile, decryptedSecret, remotePath)
            "SMB" -> openSmbInputStream(profile, decryptedSecret, remotePath)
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
        when (profile.protocol.uppercase()) {
            "FTP", "FTPS" -> openFtpOutputStream(profile, decryptedSecret, remoteTargetFilePath)
            "SFTP" -> openSftpOutputStream(profile, decryptedSecret, remoteTargetFilePath)
            "SMB" -> openSmbOutputStream(profile, decryptedSecret, remoteTargetFilePath)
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
            val remoteTarget = if (remoteParentDirPath.endsWith("/")) {
                "$remoteParentDirPath${localSourceFile.name}"
            } else {
                "$remoteParentDirPath/${localSourceFile.name}"
            }
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> uploadFtpFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                "SFTP" -> uploadSftpFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                "SMB" -> uploadSmbFile(profile, decryptedSecret, localSourceFile, remoteTarget)
                else -> throw IllegalArgumentException("Unsupported protocol: ${profile.protocol}")
            }
            Unit
        }
    }

    suspend fun createRemoteDirectory(
        profile: NetworkProfileEntity,
        decryptedSecret: String,
        remoteDirPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    if (!client.makeDirectory(remoteDirPath)) {
                        throw IllegalStateException("FTP MKD failed: ${client.replyString}")
                    }
                }
                "SFTP" -> withSftpChannel(profile, decryptedSecret) { channel ->
                    channel.mkdir(remoteDirPath)
                }
                "SMB" -> withSmbDiskShare(profile, decryptedSecret) { share ->
                    share.mkdir(remoteDirPath.trim('/').replace('/', '\\'))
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
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    val ok = if (remoteItem.isDirectory) {
                        client.removeDirectory(remoteItem.uriOrPath)
                    } else {
                        client.deleteFile(remoteItem.uriOrPath)
                    }
                    if (!ok) throw IllegalStateException("FTP delete failed: ${client.replyString}")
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
            val parent = remoteItem.parentUriOrPath ?: "/"
            val newPath = if (parent.endsWith("/")) "$parent$newName" else "$parent/$newName"
            when (profile.protocol.uppercase()) {
                "FTP", "FTPS" -> withFtpClient(profile, decryptedSecret) { client ->
                    if (!client.rename(remoteItem.uriOrPath, newPath)) {
                        throw IllegalStateException("FTP rename failed: ${client.replyString}")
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
            FTPSClient(profile.port == 990)
        } else {
            FTPClient()
        }
        client.connectTimeout = 10_000
        client.defaultTimeout = 15_000
        client.controlEncoding = "UTF-8"
        try {
            client.connect(profile.host, profile.port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw IllegalStateException("FTP server refused connection: ${client.replyString}")
            }
            if (client is FTPSClient) {
                client.execPBSZ(0)
                client.execPROT("P")
            }
            val user = if (profile.isAnonymous) "anonymous" else profile.username
            val pass = if (profile.isAnonymous) "anonymous@openfile.local" else decryptedSecret
            if (!client.login(user, pass)) {
                throw SecurityException("FTP login failed for user '$user': ${client.replyString}")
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
                ?: throw IllegalStateException("FTP cannot retrieve '$remotePath': ${client.replyString}")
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
                ?: throw IllegalStateException("FTP cannot store '$remotePath': ${client.replyString}")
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
            throw IllegalStateException("FTP cannot list '$normalized': ${client.replyString.trim()}")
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
                throw IllegalStateException("FTP download failed: ${client.replyString}")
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
                throw IllegalStateException("FTP upload failed: ${client.replyString}")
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
            jsch.addIdentity(
                "openfile_key",
                decryptedSecret.toByteArray(Charsets.UTF_8),
                null,
                null
            )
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
                return if (pinnedFingerprint.equals(actualFingerprint, ignoreCase = true)) {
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

    /**
     * Scans the local /24 subnet for responsive FTP (21, 2121), SFTP/SSH (22, 8022), and SMB (445) hosts.
     * Throttles network sockets using a Semaphore to prevent socket exhaustion (`EMFILE`) on older devices,
     * checks high-priority targets (gateways, Android hotspot hosts, localhost) first, and falls back to
     * known mobile tethering subnets (192.168.43.x, 192.168.49.x) even when offline or on 127.0.0.1.
     */
    suspend fun scanLocalNetworkForFileServers(localIp: String): List<DiscoveredLanHost> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiscoveredLanHost>()
        val seen = HashSet<String>()

        fun addResult(host: DiscoveredLanHost) {
            val key = "${host.ipAddress}:${host.port}"
            if (seen.add(key)) {
                results.add(host)
            }
        }

        val primaryPrefix = localIp.substringBeforeLast('.', "").takeIf { it.isNotBlank() && it != "127.0.0" }

        // 1. High-priority instant targets (Gateway, Hotspot Host, and Localhost)
        val priorityIps = linkedSetOf<String>()
        if (primaryPrefix != null) {
            priorityIps.add("$primaryPrefix.1")
        }
        priorityIps.add("192.168.43.1") // Standard Android hotspot host
        priorityIps.add("192.168.49.1") // Standard Android Wi-Fi Direct host
        if (localIp.isNotBlank() && localIp != "127.0.0.1") {
            priorityIps.add(localIp)
        }
        priorityIps.add("127.0.0.1")

        for (ip in priorityIps) {
            probeHostPorts(ip, timeoutMs = 600).forEach(::addResult)
        }

        // 2. Determine subnet prefixes to sweep
        val prefixesToScan = linkedSetOf<String>()
        if (primaryPrefix != null) {
            prefixesToScan.add(primaryPrefix)
        } else {
            // When localIp is 127.0.0.1 or offline/hotspot fallback
            prefixesToScan.add("192.168.43")
            prefixesToScan.add("192.168.1")
            prefixesToScan.add("192.168.0")
        }

        // 3. Sweep subnet with Semaphore throttle to prevent EMFILE socket exhaustion on older phones
        val semaphore = Semaphore(24)
        coroutineScope {
            val jobs = prefixesToScan.flatMap { prefix ->
                (1..254).map { octet ->
                    val candidateIp = "$prefix.$octet"
                    if (candidateIp in priorityIps) {
                        null
                    } else {
                        async {
                            semaphore.withPermit {
                                probeHostPorts(candidateIp, timeoutMs = 350)
                            }
                        }
                    }
                }
            }.filterNotNull()

            jobs.awaitAll().forEach { list ->
                list.forEach(::addResult)
            }
        }

        results
    }

    private fun probeHostPorts(ip: String, timeoutMs: Int = 350): List<DiscoveredLanHost> {
        val found = mutableListOf<DiscoveredLanHost>()
        // port, protocol label, normalised protocol, friendly name
        val targetPorts = listOf(
            listOf(2121, "FTP (OpenFile / Alt)", "FTP", "OpenFile FTP"),
            listOf(445, "SMB2/3 Share", "SMB", "SMB Share"),
            listOf(21, "FTP", "FTP", "FTP Server"),
            listOf(22, "SFTP / SSH", "SFTP", "SFTP Server"),
            listOf(8022, "SFTP / SSH (Termux)", "SFTP", "SFTP Server")
        )
        var timeoutsCount = 0
        for ((index, entry) in targetPorts.withIndex()) {
            val port = entry[0] as Int
            val label = entry[1] as String
            val protocol = entry[2] as String
            val friendly = entry[3] as String
            try {
                Socket().use { socket ->
                    socket.reuseAddress = true
                    socket.connect(InetSocketAddress(ip, port), timeoutMs)
                    found.add(
                        DiscoveredLanHost(
                            ipAddress = ip,
                            port = port,
                            protocolGuess = label,
                            bannerOrName = "$friendly • $ip",
                            protocol = protocol
                        )
                    )
                }
            } catch (_: SocketTimeoutException) {
                timeoutsCount++
                // If both port 2121 and port 445 time out on this IP, the host is unresponsive/dead on this LAN
                if (timeoutsCount >= 2 && index <= 1) {
                    break
                }
            } catch (_: NoRouteToHostException) {
                // Abort all subsequent ports for this dead host
                break
            } catch (_: Exception) {
                // Port closed or rejected (RST): host is alive, continue checking other ports
            }
        }
        return found
    }
}
