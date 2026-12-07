package com.example

import com.example.core.network.RemoteNetworkClients
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class LanDiscoveryAuditTest {

    @Test
    fun testDefaultLanScanPortsCoverThirdPartyAndFileManagerPlusPorts() {
        val ports = RemoteNetworkClients.DEFAULT_LAN_SCAN_PORTS.map { it.port }.toSet()
        // Standard desktop/NAS/router + OpenFile + File Manager+ + WiFi FTP + Xiaomi/Cx/ES + Primitive FTPd + Termux + FTPS/SFTP/SMB
        val expectedPorts = listOf(21, 2121, 2221, 3721, 4721, 2120, 2122, 5234, 8021, 8888, 12345, 990, 445, 22, 2222, 8022)
        for (port in expectedPorts) {
            assertTrue("Expected LAN scanner to include port $port", port in ports)
        }
    }

    @Test
    fun testBannerDetectionIdentifiesThirdPartyFtpServersAndRejectsNonFtpServices() = runBlocking {
        // 1. Simulated FileZilla Server on loopback
        val fileZillaServer = ServerSocket(0)
        val fileZillaThread = thread(isDaemon = true) {
            runCatching {
                fileZillaServer.accept().use { client ->
                    client.getOutputStream().write("220-FileZilla Server 1.8.2\r\n220 Welcome\r\n".toByteArray())
                    client.getOutputStream().flush()
                    client.soTimeout = 500
                    runCatching { client.getInputStream().read() }
                }
            }
        }

        // 2. Simulated File Manager+ (Apache MINA FtpServer) banner on a high port requiring banner check
        val fileManagerPlusServer = ServerSocket(0)
        val fmPlusThread = thread(isDaemon = true) {
            runCatching {
                fileManagerPlusServer.accept().use { client ->
                    client.getOutputStream().write("220 Service ready for new user.\r\n".toByteArray())
                    client.getOutputStream().flush()
                    client.soTimeout = 500
                    runCatching { client.getInputStream().read() }
                }
            }
        }

        // 3. Simulated non-FTP HTTP server on a high port (must NOT be misidentified as FTP)
        val fakeHttpServer = ServerSocket(0)
        val httpThread = thread(isDaemon = true) {
            runCatching {
                fakeHttpServer.accept().use { client ->
                    client.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray())
                    client.getOutputStream().flush()
                }
            }
        }

        // 4. Simulated OpenSSH SFTP server on high port
        val sshServer = ServerSocket(0)
        val sshThread = thread(isDaemon = true) {
            runCatching {
                sshServer.accept().use { client ->
                    client.getOutputStream().write("SSH-2.0-OpenSSH_9.6p1 Ubuntu\r\n".toByteArray())
                    client.getOutputStream().flush()
                }
            }
        }

        try {
            val closedPort1 = ServerSocket(0).use { it.localPort }
            val closedPort2 = ServerSocket(0).use { it.localPort }

            val customSpecs = listOf(
                // Two closed ports first to verify scanner never aborts before reaching later FTP ports
                RemoteNetworkClients.LanScanPortSpec(closedPort1, "FTP", "FTP", "FTP Server", requireBanner = false),
                RemoteNetworkClients.LanScanPortSpec(closedPort2, "SMB2/3 Share", "SMB", "SMB Share", requireBanner = false),
                RemoteNetworkClients.LanScanPortSpec(fileZillaServer.localPort, "FTP", "FTP", "FTP Server", requireBanner = false),
                RemoteNetworkClients.LanScanPortSpec(fileManagerPlusServer.localPort, "FTP (File Manager+ / Alt)", "FTP", "FTP Server", requireBanner = true),
                RemoteNetworkClients.LanScanPortSpec(fakeHttpServer.localPort, "FTP (Alt Android)", "FTP", "FTP Server", requireBanner = true),
                RemoteNetworkClients.LanScanPortSpec(sshServer.localPort, "SFTP / SSH (Alt)", "SFTP", "SFTP Server", requireBanner = true)
            )

            val discovered = RemoteNetworkClients.probeHostPorts(
                ip = "127.0.0.1",
                timeoutMs = 1000,
                ports = customSpecs
            )

            val fz = discovered.firstOrNull { it.port == fileZillaServer.localPort }
            assertNotNull("FileZilla server should be discovered", fz)
            assertEquals("FTP", fz!!.protocol)
            assertTrue("Expected FileZilla friendly name, got: ${fz.bannerOrName}", fz.bannerOrName.startsWith("FileZilla Server"))
            assertFalse("Third-party server must not be mislabeled as OpenFile", fz.bannerOrName.contains("OpenFile"))

            val fmPlus = discovered.firstOrNull { it.port == fileManagerPlusServer.localPort }
            assertNotNull("File Manager+ style FTP server should be discovered", fmPlus)
            assertEquals("FTP", fmPlus!!.protocol)
            assertTrue(fmPlus.bannerOrName.startsWith("FTP Server"))

            val httpFalsePositive = discovered.firstOrNull { it.port == fakeHttpServer.localPort }
            assertNull("HTTP server must be rejected as non-FTP", httpFalsePositive)

            val ssh = discovered.firstOrNull { it.port == sshServer.localPort }
            assertNotNull("SFTP/SSH server should be discovered", ssh)
            assertEquals("SFTP", ssh!!.protocol)
            assertTrue(ssh.bannerOrName.startsWith("OpenSSH SFTP"))
        } finally {
            runCatching { fileZillaServer.close() }
            runCatching { fileManagerPlusServer.close() }
            runCatching { fakeHttpServer.close() }
            runCatching { sshServer.close() }
            fileZillaThread.join(500)
            fmPlusThread.join(500)
            httpThread.join(500)
            sshThread.join(500)
        }
    }

    @Test
    fun testFtpBannerValidationAndFriendlyNameExtraction() {
        assertTrue(RemoteNetworkClients.isValidFtpBanner("220 OpenFile FTP Server ready"))
        assertTrue(RemoteNetworkClients.isValidFtpBanner("220-Welcome to Pure-FTPd"))
        assertFalse(RemoteNetworkClients.isValidFtpBanner("HTTP/1.1 400 Bad Request"))
        assertFalse(RemoteNetworkClients.isValidFtpBanner("SSH-2.0-OpenSSH_9.0"))

        assertEquals(
            "OpenFile FTP",
            RemoteNetworkClients.deriveFriendlyNameFromFtpBanner("220 OpenFile FTP Server Ready", "FTP Server")
        )
        assertEquals(
            "MiXplorer FTP",
            RemoteNetworkClients.deriveFriendlyNameFromFtpBanner("220 MiXplorer FTP Server", "FTP Server")
        )
        assertEquals(
            "Primitive FTPd",
            RemoteNetworkClients.deriveFriendlyNameFromFtpBanner("220 Primitive FTPd ready", "FTP Server")
        )
        assertEquals(
            "File Manager+ FTP",
            RemoteNetworkClients.deriveFriendlyNameFromFtpBanner("220 File Manager+ FTP", "FTP Server")
        )
    }
}
