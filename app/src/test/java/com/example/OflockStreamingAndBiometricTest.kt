package com.example

import com.example.core.security.BiometricUnlockVault
import com.example.core.security.FilePasswordEngine
import com.example.core.security.LockedStreamSessionRegistry
import com.example.core.security.WrongPasswordException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.RandomAccessFile

class OflockStreamingAndBiometricTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun streamingOflockSessionSupportsRandomSeekingAcrossChunkBoundariesAndZeroesNonceOnRevoke() = runBlocking {
        // 620 KB payload spans 3 chunks (256 KB + 256 KB + 108 KB)
        val payload = ByteArray(620 * 1024) { idx -> ((idx * 31 + 17) and 0xFF).toByte() }
        val srcFile = tempFolder.newFile("sample_movie.mp4").apply { writeBytes(payload) }

        val lockedFile = FilePasswordEngine.protectFileOrFolder(
            context = null,
            target = srcFile,
            password = "stream-password-123",
            deleteOriginal = true
        ).getOrThrow()

        // Wrong password must fail immediately against metadata chunk 0
        val badAttempt = FilePasswordEngine.openStreamingSession(lockedFile, "wrong-password")
        assertTrue(badAttempt.isFailure)
        assertTrue(badAttempt.exceptionOrNull() is WrongPasswordException)

        // Open streaming session with correct password — zero disk extraction
        val session = FilePasswordEngine.openStreamingSession(lockedFile, "stream-password-123").getOrThrow()
        assertEquals("sample_movie.mp4", session.originalName)
        assertEquals(payload.size.toLong(), session.plaintextSize)
        assertEquals(3, session.chunkCount)

        LockedStreamSessionRegistry.register(session)
        assertNotNull(LockedStreamSessionRegistry.get(session.sessionId))

        val cache = LinkedHashMap<Int, ByteArray>(4, 0.75f, true)
        RandomAccessFile(lockedFile, "r").use { raf ->
            // 1. Read start of file
            val headBuf = ByteArray(4096)
            val headRead = FilePasswordEngine.readDecryptedRange(session, raf, 0L, headBuf, 0, headBuf.size, cache)
            assertEquals(4096, headRead)
            assertArrayEquals(payload.copyOfRange(0, 4096), headBuf)

            // 2. Seek across chunk 1 -> chunk 2 boundary (256 KB = 262,144)
            val crossOffset = 260_000
            val crossLen = 8_000
            val crossBuf = ByteArray(crossLen)
            val crossRead = FilePasswordEngine.readDecryptedRange(
                session, raf, crossOffset.toLong(), crossBuf, 0, crossLen, cache
            )
            assertEquals(crossLen, crossRead)
            assertArrayEquals(payload.copyOfRange(crossOffset, crossOffset + crossLen), crossBuf)

            // 3. Seek near EOF (past chunk 2 -> chunk 3)
            val tailOffset = payload.size - 1234
            val tailBuf = ByteArray(4096)
            val tailRead = FilePasswordEngine.readDecryptedRange(
                session, raf, tailOffset.toLong(), tailBuf, 0, tailBuf.size, cache
            )
            assertEquals(1234, tailRead)
            assertArrayEquals(payload.copyOfRange(tailOffset, payload.size), tailBuf.copyOf(tailRead))

            // 4. Read at EOF returns 0
            val eofRead = FilePasswordEngine.readDecryptedRange(
                session, raf, payload.size.toLong(), tailBuf, 0, 128, cache
            )
            assertEquals(0, eofRead)
        }

        LockedStreamSessionRegistry.revoke(session.sessionId)
        assertNull(LockedStreamSessionRegistry.get(session.sessionId))
        assertTrue(session.baseNonce.all { it == 0.toByte() })
    }

    @Test
    fun biometricBindingKeyChangesWhenContainerIsRekeyed() = runBlocking {
        val srcFile = tempFolder.newFile("secret_clip.mp4").apply { writeBytes(ByteArray(4096) { it.toByte() }) }
        val lockedFile = FilePasswordEngine.protectFileOrFolder(
            context = null,
            target = srcFile,
            password = "first-password",
            deleteOriginal = true
        ).getOrThrow()

        val initialKey = BiometricUnlockVault.bindingKeyFor(lockedFile)
        assertNotNull(initialKey)

        FilePasswordEngine.changePassword(
            context = null,
            target = lockedFile,
            currentPassword = "first-password",
            newPassword = "second-password"
        ).getOrThrow()

        val rekeyedKey = BiometricUnlockVault.bindingKeyFor(lockedFile)
        assertNotNull(rekeyedKey)
        assertNotEquals(initialKey, rekeyedKey)
    }
}
