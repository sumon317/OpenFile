package com.example.core.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Discovers and advertises FTP, FTPS, SFTP, and SMB servers over local mDNS / Bonjour
 * (Android [NsdManager]). Catches servers running on arbitrary or custom ports (such as OpenFile,
 * File Manager+, Primitive FTPd, Solid Explorer, NAS devices, routers, and desktop Avahi/Bonjour
 * servers) while filtering out loopback and this device's own local IP addresses.
 */
object LanMdnsDiscovery {

    private data class ServiceSpec(
        val serviceType: String,
        val protocol: String,
        val protocolLabel: String
    )

    private val SERVICE_SPECS = listOf(
        ServiceSpec("_ftp._tcp.", "FTP", "FTP (mDNS)"),
        ServiceSpec("_ftps._tcp.", "FTPS", "FTPS (mDNS)"),
        ServiceSpec("_sftp-ssh._tcp.", "SFTP", "SFTP / SSH (mDNS)"),
        ServiceSpec("_smb._tcp.", "SMB", "SMB Share (mDNS)")
    )

    /**
     * Registers OpenFile's active local FTP/FTPS server over mDNS (`_ftp._tcp.` or `_ftps._tcp.`)
     * so other OpenFile instances and third-party mDNS-aware FTP clients on the same Wi-Fi network
     * can discover it immediately—even on custom ports.
     */
    fun registerFtpService(
        context: Context,
        port: Int,
        useExplicitTls: Boolean,
        serviceName: String = defaultAdvertisedServiceName()
    ): NsdManager.RegistrationListener? {
        if (port !in 1..65535) return null
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return null

        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName.take(60)
            this.serviceType = if (useExplicitTls) "_ftps._tcp." else "_ftp._tcp."
            this.port = port
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) {}
        }

        return runCatching {
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
            listener
        }.getOrNull()
    }

    /** Unregisters a previously registered mDNS FTP/FTPS service listener safely. */
    fun unregisterFtpService(
        context: Context,
        listener: NsdManager.RegistrationListener?
    ) {
        if (listener == null) return
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return
        runCatching { nsdManager.unregisterService(listener) }
    }

    private fun defaultAdvertisedServiceName(): String {
        val model = runCatching { Build.MODEL?.trim().orEmpty() }.getOrDefault("")
        return if (model.isNotBlank()) "OpenFile ($model)" else "OpenFile FTP"
    }

    suspend fun discoverServices(
        context: Context,
        durationMs: Long = 4_000L,
        excludedLocalIps: Set<String> = emptySet(),
        onHostFound: (DiscoveredLanHost) -> Unit = {}
    ): List<DiscoveredLanHost> = withContext(Dispatchers.IO) {
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return@withContext emptyList()

        val multicastLock = runCatching {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.createMulticastLock("openfile_lan_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        val discoveredByKey = ConcurrentHashMap<String, DiscoveredLanHost>()
        val activeDiscoveryListeners = CopyOnWriteArrayList<NsdManager.DiscoveryListener>()
        val activeInfoCallbacks = CopyOnWriteArrayList<NsdManager.ServiceInfoCallback>()
        val resolveMutex = Mutex()
        val scope = CoroutineScope(Dispatchers.IO)
        val callbackExecutor = Executors.newSingleThreadExecutor()

        val maxDiscoveredHosts = 64
        val legacyQueued = java.util.concurrent.atomic.AtomicInteger(0)

        fun emitResolved(spec: ServiceSpec, serviceName: String, ip: String, port: Int) {
            if (discoveredByKey.size >= maxDiscoveredHosts) return
            val cleanIp = ip.trim()
            if (cleanIp.isBlank() || port !in 1..65535) return
            // Only accept private RFC1918 LAN IPv4 addresses and never loopback or own interfaces
            if (!FtpServerEngine.isPrivateLanIpv4(cleanIp)) return
            if (RemoteNetworkClients.isLoopbackOrExcludedIp(cleanIp, excludedLocalIps)) return
            val cleanName = serviceName
                .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
                .trim()
                .take(48)
                .ifBlank {
                    if (spec.protocol == "SMB" && cleanIp.endsWith(".1")) {
                        "Router / Gateway SMB"
                    } else {
                        "${spec.protocol} Server"
                    }
                }
            val label = spec.protocolLabel
            val host = DiscoveredLanHost(
                ipAddress = cleanIp,
                port = port,
                protocolGuess = label,
                bannerOrName = "$cleanName • $cleanIp",
                protocol = spec.protocol
            )
            val key = "$cleanIp:$port"
            if (discoveredByKey.putIfAbsent(key, host) == null) {
                onHostFound(host)
            }
        }

        try {
            for (spec in SERVICE_SPECS) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                        runCatching { nsdManager.stopServiceDiscovery(this) }
                    }

                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}

                    override fun onDiscoveryStarted(serviceType: String?) {}

                    override fun onDiscoveryStopped(serviceType: String?) {}

                    override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}

                    override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                        val info = serviceInfo ?: return
                        if (discoveredByKey.size >= maxDiscoveredHosts) return
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            if (activeInfoCallbacks.size >= maxDiscoveredHosts) return
                            val cb = object : NsdManager.ServiceInfoCallback {
                                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}

                                override fun onServiceUpdated(updated: NsdServiceInfo) {
                                    // Strictly pick a non-loopback IPv4 address (never fall back to 127.x or link-local IPv6)
                                    val ipv4 = updated.hostAddresses
                                        .filterIsInstance<Inet4Address>()
                                        .firstOrNull { addr ->
                                            !addr.isLoopbackAddress &&
                                                !addr.isLinkLocalAddress &&
                                                !RemoteNetworkClients.isLoopbackOrExcludedIp(
                                                    addr.hostAddress.orEmpty(),
                                                    excludedLocalIps
                                                )
                                        }
                                        ?.hostAddress
                                    if (!ipv4.isNullOrBlank() && updated.port > 0) {
                                        emitResolved(spec, updated.serviceName.orEmpty(), ipv4, updated.port)
                                    }
                                    runCatching { nsdManager.unregisterServiceInfoCallback(this) }
                                    activeInfoCallbacks.remove(this)
                                }

                                override fun onServiceLost() {}

                                override fun onServiceInfoCallbackUnregistered() {}
                            }
                            activeInfoCallbacks.add(cb)
                            runCatching {
                                nsdManager.registerServiceInfoCallback(info, callbackExecutor, cb)
                            }.onFailure {
                                activeInfoCallbacks.remove(cb)
                            }
                        } else {
                            // Android <14 NsdManager.resolveService fails with FAILURE_ALREADY_ACTIVE if called concurrently
                            if (legacyQueued.incrementAndGet() > maxDiscoveredHosts) return
                            scope.launch {
                                resolveMutex.withLock {
                                    resolveServiceLegacy(nsdManager, info, spec, excludedLocalIps, ::emitResolved)
                                }
                            }
                        }
                    }
                }
                activeDiscoveryListeners.add(listener)
                runCatching {
                    nsdManager.discoverServices(spec.serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                }.onFailure {
                    activeDiscoveryListeners.remove(listener)
                }
            }

            delay(durationMs.coerceIn(500L, 6_000L))
        } finally {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                for (cb in activeInfoCallbacks) {
                    runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                }
            }
            for (listener in activeDiscoveryListeners) {
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
            runCatching {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }
            runCatching { scope.cancel() }
            runCatching { callbackExecutor.shutdownNow() }
        }

        discoveredByKey.values.toList()
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceLegacy(
        nsdManager: NsdManager,
        serviceInfo: NsdServiceInfo,
        spec: ServiceSpec,
        excludedLocalIps: Set<String>,
        onResolved: (ServiceSpec, String, String, Int) -> Unit
    ) {
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        runCatching {
            nsdManager.resolveService(
                serviceInfo,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                        done.complete(Unit)
                    }

                    override fun onServiceResolved(resolved: NsdServiceInfo?) {
                        val hostAddr = resolved?.host
                        if (resolved != null && hostAddr is Inet4Address && !hostAddr.isLoopbackAddress && !hostAddr.isLinkLocalAddress) {
                            val ip = hostAddr.hostAddress
                            if (!ip.isNullOrBlank() && resolved.port > 0 &&
                                !RemoteNetworkClients.isLoopbackOrExcludedIp(ip, excludedLocalIps)
                            ) {
                                onResolved(spec, resolved.serviceName.orEmpty(), ip, resolved.port)
                            }
                        }
                        done.complete(Unit)
                    }
                }
            )
        }.onFailure {
            done.complete(Unit)
        }
        kotlinx.coroutines.withTimeoutOrNull(1_500L) { done.await() }
    }
}
