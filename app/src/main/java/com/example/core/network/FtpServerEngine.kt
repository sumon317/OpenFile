package com.example.core.network

import com.example.core.model.formatByteSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class FtpServerConfig(
    val bindAddress: String,
    val port: Int = 2121,
    val passivePortStart: Int = 50000,
    val passivePortEnd: Int = 50050,
    val rootDirectory: File,
    val virtualMounts: Map<String, File> = emptyMap(),
    val username: String = "openfile",
    val password: String = "",
    val allowAnonymous: Boolean = false,
    val allowWrite: Boolean = true,
    val useExplicitTls: Boolean = false,
    val idleTimeoutMinutes: Int = 15
)

data class FtpLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val clientAddress: String,
    val message: String,
    val isWarning: Boolean = false
)

data class FtpServerRuntimeState(
    val isRunning: Boolean = false,
    val boundIpAddress: String = "127.0.0.1",
    val port: Int = 2121,
    val passivePortRange: String = "50000-50050",
    val rootPath: String = "",
    val mountedVolumesSummary: String = "",
    val activeClientsCount: Int = 0,
    val bytesTransferred: Long = 0L,
    val allowWrite: Boolean = true,
    val allowAnonymous: Boolean = false,
    val useExplicitTls: Boolean = false,
    val lastActivityEpochMs: Long = System.currentTimeMillis(),
    val logs: List<FtpLogEntry> = emptyList()
) {
    val connectionUrl: String
        get() = "${if (useExplicitTls) "ftps" else "ftp"}://$boundIpAddress:$port/"
}

/**
 * Resolved target for an FTP path request:
 * - [VirtualRoot]: represents `/` when [FtpServerConfig.virtualMounts] is active (File Manager + style `/device` & `/sdcard` root).
 * - [PhysicalTarget]: a validated [file] inside a specific volume root, along with its canonical [virtualPath].
 */
sealed class ResolvedFtpTarget {
    data object VirtualRoot : ResolvedFtpTarget()
    data class PhysicalTarget(
        val file: File,
        val virtualPath: String
    ) : ResolvedFtpTarget()
}

/**
 * RFC-959 / RFC-2428 (PASV & EPSV) / RFC-3659 (SIZE, MDTM, REST) local LAN FTP server engine.
 * - Binds strictly to the resolved local Wi-Fi / LAN interface IPv4 address.
 * - Allocates passive data sockets inside the configured passivePortStart..passivePortEnd range.
 * - Supports File Manager + style multi-storage virtual mounts (`/device` for Internal Storage, `/sdcard` for SD Card)
 *   as well as single-directory root confinement.
 * - Enforces canonical path confinement so clients cannot escape mounted storage roots.
 * - Tracks live client sessions, byte counters, and idle auto-shutdown.
 */
object FtpServerEngine {

    private val _state = MutableStateFlow(FtpServerRuntimeState())
    val state: StateFlow<FtpServerRuntimeState> = _state.asStateFlow()

    private val lifecycleLock = Any()
    private var serverScope: CoroutineScope? = null
    private var serverSocket: ServerSocket? = null
    private var idleWatchdogJob: Job? = null
    private val activeClientSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activePassiveSockets = java.util.concurrent.CopyOnWriteArraySet<ServerSocket>()
    private val failedAuthByIp = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Long>>()
    private val nextPassivePortIndex = AtomicInteger(0)
    private const val MAX_FAILED_AUTH_ATTEMPTS = 5
    private const val MAX_CONCURRENT_CLIENTS = 16
    private const val MAX_COMMAND_LINE_BYTES = 4096
    private const val MAX_IP_FAILED_AUTH_ATTEMPTS = 15
    private const val IP_AUTH_WINDOW_MS = 10L * 60L * 1000L
    private const val DATA_SOCKET_TIMEOUT_MS = 15_000

    /**
     * Resolves the device's active local Wi-Fi (`wlan0`), hotspot (`ap0`/`rndis0`), or emulator (`eth0`)
     * private IPv4 address. Never returns a public cellular WAN address.
     */
    fun resolveLocalLanIpAddress(): String {
        return resolveAllLocalLanIpAddresses().firstOrNull() ?: "127.0.0.1"
    }

    /**
     * Returns true for cellular WAN, VPN tunnel, or virtual dummy interfaces whose private
     * RFC1918/CGNAT addresses (e.g. `10.x.y.z` on `rmnet_data0` or `tun0`) are NOT part of
     * the local Wi-Fi/hotspot/Ethernet LAN and would otherwise pollute subnet scans.
     */
    internal fun isExcludedNonLanInterface(ifName: String): Boolean {
        val lower = ifName.lowercase(Locale.ROOT)
        val excludedPrefixes = listOf(
            "rmnet", "v4-rmnet", "ccmni", "pdp", "wwan", "clat", "seth_lte",
            "tun", "tap", "ppp", "wg", "ipsec", "dummy", "lo"
        )
        return excludedPrefixes.any { lower == it || lower.startsWith(it) }
    }

    /**
     * Returns true when [hostAddr] is a valid RFC1918 private LAN IPv4 address
     * (`10.0.0.0/8`, `172.16.0.0/12`, or `192.168.0.0/16`) and not loopback (`127.0.0.0/8`)
     * or link-local (`169.254.0.0/16`).
     */
    internal fun isPrivateLanIpv4(hostAddr: String): Boolean {
        val parts = hostAddr.trim().split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        if (a == 127 || (a == 169 && b == 254)) return false
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    /**
     * Resolves all active private IPv4 addresses across Wi-Fi, hotspot, Wi-Fi Direct, USB tether,
     * and Ethernet interfaces, ordered by local-network priority. Excludes cellular WAN (`rmnet*`),
     * VPN tunnels (`tun*`), dummy, and loopback interfaces.
     */
    fun resolveAllLocalLanIpAddresses(): List<String> {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val preferredPrefixes = listOf("wlan", "swlan", "ap", "softap", "p2p", "tiwlan", "wigig", "eth", "en", "rndis")
            val candidates = mutableListOf<Pair<String, String>>()

            for (nif in interfaces) {
                val isUp = runCatching { nif.isUp }.getOrDefault(true)
                if (!isUp || nif.isLoopback || isExcludedNonLanInterface(nif.name)) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val hostAddr = addr.hostAddress ?: continue
                        if (isPrivateLanIpv4(hostAddr)) {
                            candidates.add(nif.name.lowercase(Locale.ROOT) to hostAddr)
                        }
                    }
                }
            }

            val ordered = linkedSetOf<String>()
            // Prioritize standard Android hotspot (192.168.43.x) and Wi-Fi Direct (192.168.49.x)
            candidates
                .filter { it.second.startsWith("192.168.43.") || it.second.startsWith("192.168.49.") }
                .forEach { ordered.add(it.second) }

            for (prefix in preferredPrefixes) {
                candidates.filter { it.first.startsWith(prefix) }.forEach { ordered.add(it.second) }
            }
            candidates.forEach { ordered.add(it.second) }
            ordered.toList()
        }.getOrDefault(emptyList())
    }

    /**
     * Returns ALL IPv4 addresses bound on this device (across every active interface plus `127.0.0.1`)
     * so LAN scanners and mDNS discovery never report this phone itself as a remote server.
     */
    fun resolveAllDeviceIpv4Addresses(): Set<String> {
        val result = linkedSetOf("127.0.0.1")
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (nif in interfaces) {
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address) {
                        addr.hostAddress?.trim()?.takeIf { it.isNotBlank() }?.let { result.add(it) }
                    }
                }
            }
        }
        return result
    }

    /**
     * Normalizes a virtual FTP path (combining [currentWorkingDir] and [argumentPath]) into clean segments.
     */
    fun normalizeVirtualPathSegments(currentWorkingDir: String, argumentPath: String): List<String> {
        val combinedVirtualPath = if (argumentPath.startsWith("/")) {
            argumentPath
        } else {
            "$currentWorkingDir/$argumentPath"
        }
        val normalizedSegments = mutableListOf<String>()
        for (segment in combinedVirtualPath.replace('\\', '/').split('/')) {
            when (segment) {
                "", "." -> {}
                ".." -> if (normalizedSegments.isNotEmpty()) normalizedSegments.removeAt(normalizedSegments.lastIndex)
                else -> normalizedSegments.add(segment)
            }
        }
        return normalizedSegments
    }

    /**
     * Validates that a client-requested FTP path stays strictly inside [rootDir].
     */
    fun resolveSafeFtpFile(rootDir: File, currentWorkingDir: String, argumentPath: String): File {
        val canonicalRoot = rootDir.canonicalFile
        val normalizedSegments = normalizeVirtualPathSegments(currentWorkingDir, argumentPath)
        val relativePath = normalizedSegments.joinToString(File.separator)
        val candidate = if (relativePath.isEmpty()) {
            canonicalRoot
        } else {
            File(canonicalRoot, relativePath).canonicalFile
        }
        val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separator
        if (candidate != canonicalRoot && !candidate.path.startsWith(rootPrefix)) {
            throw SecurityException("FTP path access outside server root denied.")
        }
        return candidate
    }

    /**
     * Resolves an FTP path against either [FtpServerConfig.virtualMounts] (when non-empty, exposing `/device`, `/sdcard`, etc.)
     * or the single [FtpServerConfig.rootDirectory].
     */
    fun resolveTargetForConfig(
        config: FtpServerConfig,
        currentWorkingDir: String,
        argumentPath: String
    ): ResolvedFtpTarget {
        if (config.virtualMounts.isEmpty()) {
            val file = resolveSafeFtpFile(config.rootDirectory, currentWorkingDir, argumentPath)
            val vPath = toVirtualPath(config.rootDirectory, file)
            return ResolvedFtpTarget.PhysicalTarget(file, vPath)
        }

        val segments = normalizeVirtualPathSegments(currentWorkingDir, argumentPath)
        if (segments.isEmpty()) {
            return ResolvedFtpTarget.VirtualRoot
        }

        val mountSegment = segments.first()
        val mountEntry = config.virtualMounts.entries.firstOrNull {
            it.key.equals(mountSegment, ignoreCase = true)
        } ?: throw SecurityException("Unknown FTP virtual storage mount: /$mountSegment")

        val mountName = mountEntry.key
        val mountRootDir = mountEntry.value
        val subPath = segments.drop(1).joinToString("/")
        val resolvedFile = resolveSafeFtpFile(mountRootDir, "/", subPath)
        val subVirtual = toVirtualPath(mountRootDir, resolvedFile)
        val fullVirtualPath = if (subVirtual == "/") {
            "/$mountName"
        } else {
            "/$mountName$subVirtual"
        }
        return ResolvedFtpTarget.PhysicalTarget(resolvedFile, fullVirtualPath)
    }

    fun startServer(config: FtpServerConfig, onIdleTimeoutStop: () -> Unit = {}): Result<Unit> {
        synchronized(lifecycleLock) {
            stopServer()
            return runCatching {
                if (config.useExplicitTls) {
                    throw UnsupportedOperationException(
                        "Explicit FTPS (AUTH TLS) is not supported by this local FTP server yet."
                    )
                }
                if (config.virtualMounts.isEmpty() && !config.rootDirectory.exists()) {
                    config.rootDirectory.mkdirs()
                }
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                serverScope = scope

                val bindInet = resolveBindInetAddress(config.bindAddress)
                val listener = ServerSocket(config.port, 50, bindInet)
                serverSocket = listener

                val mountsSummary = if (config.virtualMounts.isNotEmpty()) {
                    config.virtualMounts.entries.joinToString(" • ") { (name, dir) ->
                        "/$name → ${dir.absolutePath}"
                    }
                } else {
                    "/ → ${config.rootDirectory.absolutePath}"
                }

                _state.value = FtpServerRuntimeState(
                    isRunning = true,
                    boundIpAddress = config.bindAddress,
                    port = config.port,
                    passivePortRange = "${config.passivePortStart}-${config.passivePortEnd}",
                    rootPath = if (config.virtualMounts.isNotEmpty()) "ALL" else config.rootDirectory.absolutePath,
                    mountedVolumesSummary = mountsSummary,
                    activeClientsCount = 0,
                    bytesTransferred = 0L,
                    allowWrite = config.allowWrite,
                    allowAnonymous = config.allowAnonymous,
                    useExplicitTls = config.useExplicitTls,
                    lastActivityEpochMs = System.currentTimeMillis(),
                    logs = listOf(
                        FtpLogEntry(
                            clientAddress = config.bindAddress,
                            message = "FTP Server started on ${config.bindAddress}:${config.port} ($mountsSummary)"
                        )
                    )
                )

                // Accept loop
                scope.launch {
                    while (isActive && !listener.isClosed) {
                        val client = runCatching { listener.accept() }.getOrNull() ?: break
                        if (activeClientSockets.size >= MAX_CONCURRENT_CLIENTS) {
                            runCatching {
                                client.getOutputStream().write("421 Too many active connections\r\n".toByteArray(Charsets.UTF_8))
                                client.close()
                            }
                            continue
                        }
                        activeClientSockets.add(client)
                        updateClientCount()
                        launch {
                            handleClientSession(client, config)
                        }
                    }
                }

                // Idle watchdog loop
                idleWatchdogJob = scope.launch {
                    val timeoutMs = config.idleTimeoutMinutes.coerceAtLeast(1) * 60_000L
                    while (isActive) {
                        delay(15_000L)
                        val idleElapsed = System.currentTimeMillis() - _state.value.lastActivityEpochMs
                        if (activeClientSockets.isEmpty() && idleElapsed >= timeoutMs) {
                            appendLog("Server", "Auto-stopping FTP server after ${config.idleTimeoutMinutes} min of inactivity.", isWarning = true)
                            stopServer()
                            onIdleTimeoutStop()
                            break
                        }
                    }
                }
            }
        }
    }

    fun stopServer() {
        synchronized(lifecycleLock) {
            runCatching { idleWatchdogJob?.cancel() }
            idleWatchdogJob = null
            activeClientSockets.forEach { runCatching { it.close() } }
            activeClientSockets.clear()
            activePassiveSockets.forEach { runCatching { it.close() } }
            activePassiveSockets.clear()
            runCatching { serverSocket?.close() }
            serverSocket = null
            serverScope?.cancel()
            serverScope = null
            _state.update {
                it.copy(
                    isRunning = false,
                    activeClientsCount = 0
                )
            }
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    private fun isProtectedRootOrMount(config: FtpServerConfig, target: File): Boolean {
        val canonicalTarget = runCatching { target.canonicalFile }.getOrNull() ?: return true
        val canonicalRoot = runCatching { config.rootDirectory.canonicalFile }.getOrNull()
        if (canonicalRoot != null && canonicalTarget == canonicalRoot) return true
        return config.virtualMounts.values.any { mountDir ->
            runCatching { mountDir.canonicalFile }.getOrNull() == canonicalTarget
        }
    }

    private fun acceptAuthorizedDataSocket(pasv: ServerSocket, controlSocket: Socket): Socket {
        pasv.soTimeout = DATA_SOCKET_TIMEOUT_MS
        val dataSocket = pasv.accept()
        val expectedPeer = controlSocket.inetAddress
        val actualPeer = dataSocket.inetAddress
        if (expectedPeer != null && actualPeer != null && expectedPeer != actualPeer) {
            runCatching { dataSocket.close() }
            throw IOException("Rejected data connection from mismatched peer ${actualPeer.hostAddress}")
        }
        dataSocket.soTimeout = DATA_SOCKET_TIMEOUT_MS
        return dataSocket
    }

    private fun resolveBindInetAddress(bindAddress: String): InetAddress {
        val trimmed = bindAddress.trim()
        if (trimmed.isBlank() || trimmed == "0.0.0.0") {
            return InetAddress.getByName("0.0.0.0")
        }
        return runCatching { InetAddress.getByName(trimmed) }
            .getOrElse { InetAddress.getByName("127.0.0.1") }
    }

    private fun allocatePassiveServerSocket(config: FtpServerConfig): ServerSocket {
        val bindInet = resolveBindInetAddress(config.bindAddress)
        val rangeSize = (config.passivePortEnd - config.passivePortStart + 1).coerceAtLeast(1)
        for (attempt in 0 until rangeSize) {
            val offset = (nextPassivePortIndex.getAndIncrement() and Int.MAX_VALUE) % rangeSize
            val candidatePort = config.passivePortStart + offset
            try {
                val sock = ServerSocket(candidatePort, 50, bindInet).apply {
                    receiveBufferSize = 512 * 1024
                    reuseAddress = true
                }
                activePassiveSockets.add(sock)
                return sock
            } catch (_: Exception) {
                // Port in use, try next in passive range
            }
        }
        return ServerSocket(0, 50, bindInet).apply {
            receiveBufferSize = 512 * 1024
            reuseAddress = true
        }.also { activePassiveSockets.add(it) }
    }

    private fun readBoundedFtpLine(input: java.io.InputStream, maxBytes: Int = MAX_COMMAND_LINE_BYTES): String? {
        val buf = java.io.ByteArrayOutputStream(128)
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buf.size() == 0) null else buf.toString("UTF-8").trimEnd('\r')
            }
            if (b == '\n'.code) {
                return buf.toString("UTF-8").trimEnd('\r')
            }
            if (buf.size() >= maxBytes) {
                throw IOException("FTP command line exceeded maximum length ($maxBytes bytes)")
            }
            buf.write(b)
        }
    }

    private suspend fun handleClientSession(controlSocket: Socket, config: FtpServerConfig) {
        val clientAddr = controlSocket.inetAddress?.hostAddress ?: "unknown"
        var passiveServer: ServerSocket? = null
        try {
            controlSocket.tcpNoDelay = true
            controlSocket.soTimeout = config.idleTimeoutMinutes.coerceAtLeast(1) * 60_000
            val controlInput = java.io.BufferedInputStream(controlSocket.getInputStream())
            val writer = PrintWriter(OutputStreamWriter(controlSocket.getOutputStream(), Charsets.UTF_8), false)

            fun reply(code: Int, text: String) {
                val safeText = text.filter {
                    it.code >= 0x20 && it.code != 0x7F &&
                        it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069'
                }.take(512)
                writer.print("$code $safeText\r\n")
                writer.flush()
            }

            appendLog(clientAddr, "Client connected")
            reply(220, "OpenFile Local FTP Server Ready")

            var pendingUser = ""
            var isAuthenticated = false
            var failedAuthAttempts = 0
            var currentVirtualDir = "/"
            var renameFromFile: File? = null
            var restartByteOffset = 0L

            while (!controlSocket.isClosed) {
                val rawLine = readBoundedFtpLine(controlInput) ?: break
                touchActivity()
                val spaceIdx = rawLine.indexOf(' ')
                val cmd = (if (spaceIdx > 0) rawLine.substring(0, spaceIdx) else rawLine).uppercase(Locale.ROOT)
                val arg = if (spaceIdx > 0) rawLine.substring(spaceIdx + 1).trim() else ""

                try {
                when (cmd) {
                    "FEAT" -> {
                        writer.print("211-Features:\r\n UTF8\r\n PASV\r\n EPSV\r\n SIZE\r\n MDTM\r\n REST STREAM\r\n TVFS\r\n211 End\r\n")
                        writer.flush()
                    }
                    "SYST" -> reply(215, "UNIX Type: L8")
                    "OPTS" -> reply(200, "UTF8 mode enabled")
                    "NOOP" -> reply(200, "OK")
                    "TYPE" -> reply(200, "Type set to $arg")
                    "MODE" -> reply(200, "Mode set")
                    "STRU" -> reply(200, "Structure set")
                    "USER" -> {
                        // Reset authentication & transient state on every USER command
                        isAuthenticated = false
                        renameFromFile = null
                        restartByteOffset = 0L
                        pendingUser = arg
                        if (config.allowAnonymous && (arg.equals("anonymous", true) || arg.equals("ftp", true))) {
                            isAuthenticated = true
                            failedAuthAttempts = 0
                            appendLog(clientAddr, "Anonymous login accepted")
                            reply(230, "Anonymous login granted")
                        } else {
                            reply(331, "User name okay, need password")
                        }
                    }
                    "PASS" -> {
                        val now = System.currentTimeMillis()
                        val existingIpLock = failedAuthByIp[clientAddr]
                        if (existingIpLock != null &&
                            now - existingIpLock.second < IP_AUTH_WINDOW_MS &&
                            existingIpLock.first >= MAX_IP_FAILED_AUTH_ATTEMPTS
                        ) {
                            reply(421, "Too many failed login attempts from this address")
                            break
                        }
                        if (config.allowAnonymous && (pendingUser.equals("anonymous", true) || pendingUser.equals("ftp", true))) {
                            isAuthenticated = true
                            failedAuthAttempts = 0
                            failedAuthByIp.remove(clientAddr)
                            reply(230, "Anonymous login granted")
                        } else if (constantTimeEquals(pendingUser, config.username) && constantTimeEquals(arg, config.password)) {
                            isAuthenticated = true
                            failedAuthAttempts = 0
                            failedAuthByIp.remove(clientAddr)
                            appendLog(clientAddr, "User '$pendingUser' authenticated")
                            reply(230, "User logged in, proceed")
                        } else {
                            isAuthenticated = false
                            failedAuthAttempts++
                            appendLog(clientAddr, "Authentication failed for '$pendingUser'", isWarning = true)
                            if (failedAuthByIp.size > 1024) {
                                failedAuthByIp.entries.removeIf { now - it.value.second >= IP_AUTH_WINDOW_MS }
                                if (failedAuthByIp.size > 1024) failedAuthByIp.clear()
                            }
                            val ipFails = if (existingIpLock != null && now - existingIpLock.second < IP_AUTH_WINDOW_MS) {
                                existingIpLock.first + 1
                            } else {
                                1
                            }
                            failedAuthByIp[clientAddr] = ipFails to now
                            if (failedAuthAttempts >= MAX_FAILED_AUTH_ATTEMPTS || ipFails >= MAX_IP_FAILED_AUTH_ATTEMPTS) {
                                reply(421, "Too many failed login attempts")
                                break
                            }
                            delay(200L)
                            reply(530, "Authentication failed")
                        }
                    }
                    "QUIT" -> {
                        reply(221, "Goodbye")
                        break
                    }
                    else -> {
                        if (!isAuthenticated) {
                            reply(530, "Please log in with USER and PASS")
                            continue
                        }
                        when (cmd) {
                            "PWD", "XPWD" -> reply(257, "\"$currentVirtualDir\" is current directory")
                            "CWD", "XCWD" -> {
                                val resolved = runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg.ifBlank { "/" })
                                }.getOrNull()
                                when (resolved) {
                                    is ResolvedFtpTarget.VirtualRoot -> {
                                        currentVirtualDir = "/"
                                        reply(250, "Directory changed to /")
                                    }
                                    is ResolvedFtpTarget.PhysicalTarget -> {
                                        if (resolved.file.exists() && resolved.file.isDirectory) {
                                            currentVirtualDir = resolved.virtualPath
                                            reply(250, "Directory changed to $currentVirtualDir")
                                        } else {
                                            reply(550, "Failed to change directory")
                                        }
                                    }
                                    null -> reply(550, "Failed to change directory")
                                }
                            }
                            "CDUP", "XCUP" -> {
                                val resolved = runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, "..")
                                }.getOrNull()
                                when (resolved) {
                                    is ResolvedFtpTarget.VirtualRoot -> {
                                        currentVirtualDir = "/"
                                        reply(250, "Directory changed to /")
                                    }
                                    is ResolvedFtpTarget.PhysicalTarget -> {
                                        if (resolved.file.exists()) {
                                            currentVirtualDir = resolved.virtualPath
                                            reply(250, "Directory changed to $currentVirtualDir")
                                        } else {
                                            reply(550, "Failed to change directory")
                                        }
                                    }
                                    null -> reply(550, "Failed to change directory")
                                }
                            }
                            "PASV" -> {
                                passiveServer?.let { ps -> activePassiveSockets.remove(ps); runCatching { ps.close() } }
                                val pasv = allocatePassiveServerSocket(config)
                                passiveServer = pasv
                                val activeLocalIp = controlSocket.localAddress?.hostAddress?.takeIf {
                                    it.contains('.') && it != "0.0.0.0"
                                } ?: config.bindAddress.takeIf { it.contains('.') && it != "0.0.0.0" } ?: "127.0.0.1"
                                val ipParts = activeLocalIp.split('.').map { it.toIntOrNull() ?: 0 }
                                val p1 = (pasv.localPort shr 8) and 0xFF
                                val p2 = pasv.localPort and 0xFF
                                val tuple = "${ipParts.getOrElse(0) { 127 }},${ipParts.getOrElse(1) { 0 }},${ipParts.getOrElse(2) { 0 }},${ipParts.getOrElse(3) { 1 }},$p1,$p2"
                                reply(227, "Entering Passive Mode ($tuple)")
                            }
                            "EPSV" -> {
                                passiveServer?.let { ps -> activePassiveSockets.remove(ps); runCatching { ps.close() } }
                                val pasv = allocatePassiveServerSocket(config)
                                passiveServer = pasv
                                reply(229, "Entering Extended Passive Mode (|||${pasv.localPort}|)")
                            }
                            "LIST", "NLST" -> {
                                val pasv = passiveServer
                                if (pasv == null) {
                                    reply(425, "Use PASV or EPSV first")
                                    continue
                                }
                                // Strip only LEADING ls-style option flags (-a, -l, -la, -lah). Anything after them is
                                // the path verbatim, so folders like "Show - Season 1" or "-backup" keep their dashes.
                                var cleanArg = arg.trim()
                                val optionFlag = Regex("^-[A-Za-z]+(\\s+|$)")
                                while (true) {
                                    val match = optionFlag.find(cleanArg) ?: break
                                    cleanArg = cleanArg.substring(match.value.length)
                                }
                                val listTargetPath = cleanArg.ifBlank { "." }
                                val resolved = runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, listTargetPath)
                                }.getOrNull()

                                when (resolved) {
                                    is ResolvedFtpTarget.VirtualRoot -> {
                                        reply(150, "Opening data connection for directory listing")
                                        acceptAuthorizedDataSocket(pasv, controlSocket).use { dataSocket ->
                                            val dataWriter = PrintWriter(OutputStreamWriter(dataSocket.getOutputStream(), Charsets.UTF_8), false)
                                            val dateFmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                                            for ((mountName, mountDir) in config.virtualMounts) {
                                                if (cmd == "NLST") {
                                                    dataWriter.print("$mountName\r\n")
                                                } else {
                                                    val perms = if (config.allowWrite && mountDir.canWrite()) "drwxrwxr-x" else "drwxr-xr-x"
                                                    val lastMod = mountDir.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                                                    val dateStr = lsDate(lastMod, dateFmt)
                                                    dataWriter.print("$perms 1 openfile openfile 4096 $dateStr $mountName\r\n")
                                                }
                                            }
                                            dataWriter.flush()
                                        }
                                        activePassiveSockets.remove(pasv)
                                        runCatching { pasv.close() }
                                        passiveServer = null
                                        reply(226, "Transfer complete")
                                    }
                                    is ResolvedFtpTarget.PhysicalTarget -> {
                                        val dir = resolved.file
                                        if (!dir.exists()) {
                                            reply(550, "Directory not found")
                                            continue
                                        }
                                        reply(150, "Opening data connection for directory listing")
                                        acceptAuthorizedDataSocket(pasv, controlSocket).use { dataSocket ->
                                            val dataWriter = PrintWriter(OutputStreamWriter(dataSocket.getOutputStream(), Charsets.UTF_8), false)
                                            val dirCanon = runCatching { dir.canonicalPath }.getOrNull()
                                            val dirPrefix = dirCanon?.trimEnd(File.separatorChar)?.plus(File.separator)
                                            val children = if (dir.isDirectory) dir.listFiles().orEmpty() else arrayOf(dir)
                                            val dateFmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                                            for (child in children) {
                                                val childCanon = runCatching { child.canonicalPath }.getOrNull() ?: continue
                                                if (dirPrefix != null && childCanon != dirCanon && !childCanon.startsWith(dirPrefix)) {
                                                    continue
                                                }
                                                val safeChildName = child.name.filter { it.code >= 0x20 && it.code != 0x7F && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }
                                                if (safeChildName.isEmpty()) continue
                                                if (cmd == "NLST") {
                                                    dataWriter.print("$safeChildName\r\n")
                                                } else {
                                                    val perms = buildString {
                                                        append(if (child.isDirectory) 'd' else '-')
                                                        append(if (child.canRead()) "r-x" else "---")
                                                        append(if (child.canWrite() && config.allowWrite) "rwx" else "r-x")
                                                        append("r-x")
                                                    }
                                                    val lastMod = child.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                                                    val dateStr = lsDate(lastMod, dateFmt)
                                                    val size = if (child.isDirectory) 4096L else child.length()
                                                    dataWriter.print("$perms 1 openfile openfile $size $dateStr $safeChildName\r\n")
                                                }
                                            }
                                            dataWriter.flush()
                                        }
                                        activePassiveSockets.remove(pasv)
                                        runCatching { pasv.close() }
                                        passiveServer = null
                                        reply(226, "Transfer complete")
                                    }
                                    null -> {
                                        reply(550, "Directory not found")
                                    }
                                }
                            }
                            "SIZE" -> {
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target != null && target.exists() && target.isFile) {
                                    reply(213, target.length().toString())
                                } else {
                                    reply(550, "Could not get file size")
                                }
                            }
                            "MDTM" -> {
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target != null && target.exists()) {
                                    val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                                        timeZone = TimeZone.getTimeZone("UTC")
                                    }
                                    val lastMod = target.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                                    reply(213, fmt.format(Date(lastMod)))
                                } else {
                                    reply(550, "File not found")
                                }
                            }
                            "REST" -> {
                                restartByteOffset = arg.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                                reply(350, "Restarting at $restartByteOffset")
                            }
                            "RETR" -> {
                                val pasv = passiveServer
                                if (pasv == null) {
                                    reply(425, "Use PASV or EPSV first")
                                    continue
                                }
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target == null || !target.exists() || !target.isFile) {
                                    reply(550, "File not found")
                                    continue
                                }
                                reply(150, "Opening binary mode data connection for ${target.name} (${target.length()} bytes)")
                                var sentBytes = 0L
                                acceptAuthorizedDataSocket(pasv, controlSocket).use { dataSocket ->
                                    dataSocket.tcpNoDelay = true
                                    dataSocket.sendBufferSize = 512 * 1024
                                    dataSocket.receiveBufferSize = 512 * 1024
                                    dataSocket.setPerformancePreferences(0, 1, 2)
                                    FileInputStream(target).use { rawFis ->
                                        if (restartByteOffset > 0L) {
                                            rawFis.channel.position(restartByteOffset.coerceAtMost(target.length()))
                                        }
                                        BufferedInputStream(rawFis, 256 * 1024).use { fis ->
                                            BufferedOutputStream(dataSocket.getOutputStream(), 256 * 1024).use { out ->
                                                val buf = ByteArray(256 * 1024)
                                                var r = fis.read(buf)
                                                while (r > 0) {
                                                    out.write(buf, 0, r)
                                                    sentBytes += r
                                                    r = fis.read(buf)
                                                }
                                                out.flush()
                                            }
                                        }
                                    }
                                }
                                restartByteOffset = 0L
                                activePassiveSockets.remove(pasv)
                                runCatching { pasv.close() }
                                passiveServer = null
                                recordTransferredBytes(sentBytes)
                                appendLog(clientAddr, "Downloaded ${target.name} (${formatByteSize(sentBytes)})")
                                reply(226, "Transfer complete")
                            }
                            "STOR" -> {
                                if (!config.allowWrite) {
                                    reply(550, "Server is in Read-Only mode")
                                    continue
                                }
                                val pasv = passiveServer
                                if (pasv == null) {
                                    reply(425, "Use PASV or EPSV first")
                                    continue
                                }
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target == null || isProtectedRootOrMount(config, target)) {
                                    reply(550, "Select a storage folder (/device or /sdcard) before uploading")
                                    continue
                                }
                                target.parentFile?.mkdirs()
                                reply(150, "Ok to send data")
                                var receivedBytes = 0L
                                acceptAuthorizedDataSocket(pasv, controlSocket).use { dataSocket ->
                                    dataSocket.tcpNoDelay = true
                                    dataSocket.sendBufferSize = 512 * 1024
                                    dataSocket.receiveBufferSize = 512 * 1024
                                    dataSocket.setPerformancePreferences(0, 1, 2)
                                    val offset = restartByteOffset
                                    if (offset > 0L) {
                                        RandomAccessFile(target, "rw").use { raf ->
                                            raf.seek(offset.coerceAtMost(raf.length()))
                                            BufferedInputStream(dataSocket.getInputStream(), 256 * 1024).use { input ->
                                                val buf = ByteArray(256 * 1024)
                                                var r = input.read(buf)
                                                while (r > 0) {
                                                    raf.write(buf, 0, r)
                                                    receivedBytes += r
                                                    r = input.read(buf)
                                                }
                                            }
                                        }
                                    } else {
                                        BufferedOutputStream(FileOutputStream(target, false), 256 * 1024).use { fos ->
                                            BufferedInputStream(dataSocket.getInputStream(), 256 * 1024).use { input ->
                                                val buf = ByteArray(256 * 1024)
                                                var r = input.read(buf)
                                                while (r > 0) {
                                                    fos.write(buf, 0, r)
                                                    receivedBytes += r
                                                    r = input.read(buf)
                                                }
                                                fos.flush()
                                            }
                                        }
                                    }
                                }
                                restartByteOffset = 0L
                                activePassiveSockets.remove(pasv)
                                runCatching { pasv.close() }
                                passiveServer = null
                                recordTransferredBytes(receivedBytes)
                                appendLog(clientAddr, "Uploaded ${target.name} (${formatByteSize(receivedBytes)})")
                                reply(226, "Transfer complete")
                            }
                            "MKD", "XMKD" -> {
                                if (!config.allowWrite) {
                                    reply(550, "Read-only mode")
                                    continue
                                }
                                val resolved = runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget
                                val dir = resolved?.file
                                if (dir != null && !isProtectedRootOrMount(config, dir) && dir.mkdirs()) {
                                    appendLog(clientAddr, "Created directory ${dir.name}")
                                    reply(257, "\"${resolved.virtualPath}\" created")
                                } else {
                                    reply(550, "Create directory operation failed")
                                }
                            }
                            "DELE" -> {
                                if (!config.allowWrite) {
                                    reply(550, "Read-only mode")
                                    continue
                                }
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target != null && !isProtectedRootOrMount(config, target) && target.isFile && target.delete()) {
                                    appendLog(clientAddr, "Deleted file ${target.name}")
                                    reply(250, "Delete operation successful")
                                } else {
                                    reply(550, "Delete operation failed")
                                }
                            }
                            "RMD", "XRMD" -> {
                                if (!config.allowWrite) {
                                    reply(550, "Read-only mode")
                                    continue
                                }
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target != null && !isProtectedRootOrMount(config, target) && target.isDirectory && target.delete()) {
                                    appendLog(clientAddr, "Removed directory ${target.name}")
                                    reply(250, "Remove directory operation successful")
                                } else {
                                    reply(550, "Remove directory failed (directory may not be empty)")
                                }
                            }
                            "RNFR" -> {
                                if (!config.allowWrite) {
                                    reply(550, "Read-only mode")
                                    continue
                                }
                                val target = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                if (target != null && !isProtectedRootOrMount(config, target) && target.exists()) {
                                    renameFromFile = target
                                    reply(350, "Ready for RNTO")
                                } else {
                                    reply(550, "RNFR target does not exist")
                                }
                            }
                            "RNTO" -> {
                                val src = renameFromFile
                                renameFromFile = null
                                if (!config.allowWrite) {
                                    reply(550, "Read-only mode")
                                    continue
                                }
                                val dst = (runCatching {
                                    resolveTargetForConfig(config, currentVirtualDir, arg)
                                }.getOrNull() as? ResolvedFtpTarget.PhysicalTarget)?.file
                                val srcStillAllowed = src != null && runCatching {
                                    val srcCanon = src.canonicalPath
                                    val rootCanon = config.rootDirectory.canonicalPath.trimEnd(File.separatorChar) + File.separator
                                    srcCanon.startsWith(rootCanon) || config.virtualMounts.any {
                                        val mCanon = it.value.canonicalPath.trimEnd(File.separatorChar) + File.separator
                                        srcCanon.startsWith(mCanon)
                                    }
                                }.getOrDefault(false)
                                if (src != null && srcStillAllowed && dst != null && !isProtectedRootOrMount(config, src) && !isProtectedRootOrMount(config, dst) && src.renameTo(dst)) {
                                    appendLog(clientAddr, "Renamed ${src.name} -> ${dst.name}")
                                    reply(250, "Rename successful")
                                } else {
                                    reply(550, "Rename failed")
                                }
                            }
                            else -> reply(502, "Command '$cmd' not implemented")
                        }
                    }
                }
                } catch (e: IOException) {
                    // A data-connection timeout or client abort must not kill the whole control session.
                    passiveServer?.let { ps -> activePassiveSockets.remove(ps); runCatching { ps.close() } }
                    passiveServer = null
                    restartByteOffset = 0L
                    appendLog(clientAddr, "Data transfer aborted: ${e.message ?: "I/O error"}", isWarning = true)
                    reply(425, "Can't open data connection or transfer aborted")
                }
            }
        } catch (e: Exception) {
            appendLog(clientAddr, "Session closed: ${e.message ?: "disconnected"}")
        } finally {
            passiveServer?.let { ps -> activePassiveSockets.remove(ps); runCatching { ps.close() } }
            activeClientSockets.remove(controlSocket)
            runCatching { controlSocket.close() }
            updateClientCount()
        }
    }

    private fun toVirtualPath(rootDir: File, target: File): String {
        val rootCanonical = rootDir.canonicalFile.path
        val targetCanonical = target.canonicalFile.path
        val rel = targetCanonical.removePrefix(rootCanonical).replace('\\', '/')
        return if (rel.isEmpty()) "/" else if (rel.startsWith("/")) rel else "/$rel"
    }

    /** Unix `ls -l` date: "MMM dd HH:mm" for recent files, "MMM dd  yyyy" for files older than ~6 months. */
    private fun lsDate(lastModifiedMs: Long, recentFormat: SimpleDateFormat): String {
        val ageMs = System.currentTimeMillis() - lastModifiedMs
        return if (ageMs in 0L..(180L * 24 * 60 * 60 * 1000)) {
            recentFormat.format(Date(lastModifiedMs))
        } else {
            SimpleDateFormat("MMM dd  yyyy", Locale.US).format(Date(lastModifiedMs))
        }
    }

    // Atomic updates: several client sessions touch the shared state concurrently.
    private fun touchActivity() {
        _state.update { it.copy(lastActivityEpochMs = System.currentTimeMillis()) }
    }

    private fun updateClientCount() {
        _state.update { it.copy(activeClientsCount = activeClientSockets.size) }
    }

    private fun recordTransferredBytes(delta: Long) {
        _state.update {
            it.copy(
                bytesTransferred = it.bytesTransferred + delta,
                lastActivityEpochMs = System.currentTimeMillis()
            )
        }
    }

    fun appendLog(client: String, message: String, isWarning: Boolean = false) {
        val safeClient = client.filter { it.code >= 0x20 && it.code != 0x7F && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }.take(64)
        val safeMessage = message.filter { it.code >= 0x20 && it.code != 0x7F && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }.take(256)
        val entry = FtpLogEntry(clientAddress = safeClient, message = safeMessage, isWarning = isWarning)
        _state.update { it.copy(logs = (listOf(entry) + it.logs).take(60)) }
    }
}
