package com.example.core.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Discovers third-party FTP, FTPS, SFTP, and SMB servers advertising over local mDNS / Bonjour
 * (Android [NsdManager]). Catches servers running on arbitrary or random ports (such as File Manager+,
 * Primitive FTPd, Solid Explorer, NAS devices, routers, and desktop Avahi/Bonjour servers).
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

    suspend fun discoverServices(
        context: Context,
        durationMs: Long = 3_000L,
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

        fun emitResolved(spec: ServiceSpec, serviceName: String, ip: String, port: Int) {
            if (ip.isBlank() || port !in 1..65535) return
            val cleanName = serviceName
                .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
                .trim()
                .take(48)
                .ifBlank { "${spec.protocol} Server" }
            val host = DiscoveredLanHost(
                ipAddress = ip,
                port = port,
                protocolGuess = spec.protocolLabel,
                bannerOrName = "$cleanName • $ip",
                protocol = spec.protocol
            )
            val key = "$ip:$port"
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
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            val cb = object : NsdManager.ServiceInfoCallback {
                                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}

                                override fun onServiceUpdated(updated: NsdServiceInfo) {
                                    val ipv4 = updated.hostAddresses
                                        .filterIsInstance<Inet4Address>()
                                        .firstOrNull { !it.isLoopbackAddress }
                                        ?.hostAddress
                                        ?: updated.hostAddresses.firstOrNull()?.hostAddress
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
                            scope.launch {
                                resolveMutex.withLock {
                                    resolveServiceLegacy(nsdManager, info, spec, ::emitResolved)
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
            runCatching { callbackExecutor.shutdownNow() }
        }

        discoveredByKey.values.toList()
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceLegacy(
        nsdManager: NsdManager,
        serviceInfo: NsdServiceInfo,
        spec: ServiceSpec,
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
                        if (resolved != null) {
                            val ip = resolved.host?.hostAddress
                            if (!ip.isNullOrBlank() && resolved.port > 0) {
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
        kotlinx.coroutines.withTimeoutOrNull(1_200L) { done.await() }
    }
}
