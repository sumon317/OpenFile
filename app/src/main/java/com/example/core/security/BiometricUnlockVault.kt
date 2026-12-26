package com.example.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import java.io.File
import java.security.MessageDigest

/**
 * Optional device-local biometric unlock vault for `.oflock` containers (#22).
 *
 * Wraps user-approved container passwords inside [KeystoreCredentialVault] (hardware-backed
 * AndroidKeyStore AES-256-GCM) keyed by canonical path + container header salt so `.oflock`
 * files remain 100% portable across devices and stale bindings auto-invalidate on re-keying.
 */
object BiometricUnlockVault {

    private const val PREFS_NAME = "openfile_biometric_oflock_bindings"

    fun isBiometricAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(BiometricManager::class.java) ?: return false
                val res = bm.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
                res == BiometricManager.BIOMETRIC_SUCCESS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(BiometricManager::class.java) ?: return false
                @Suppress("DEPRECATION")
                bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                val pm = context.packageManager
                pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun bindingKeyFor(lockedFile: File): String? {
        val canonical = runCatching { lockedFile.canonicalPath }.getOrDefault(lockedFile.absolutePath)
        val saltHex = FilePasswordEngine.inspectLockedContainer(lockedFile)?.salt?.joinToString("") { b ->
            "%02x".format(b.toInt() and 0xFF)
        } ?: return null
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$canonical::$saltHex".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return "bio_oflk_${digest.take(32)}"
    }

    fun hasSavedPassword(context: Context, lockedFile: File): Boolean {
        val key = bindingKeyFor(lockedFile) ?: return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alias = prefs.getString(key, null)
        return !alias.isNullOrBlank()
    }

    fun savePassword(context: Context, lockedFile: File, password: String): Boolean {
        val key = bindingKeyFor(lockedFile) ?: return false
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existingAlias = prefs.getString(key, null)
            val vault = KeystoreCredentialVault(context.applicationContext)
            val alias = vault.storeSecret(existingAlias = existingAlias, plainTextSecret = password)
            prefs.edit().putString(key, alias).apply()
            true
        }.getOrDefault(false)
    }

    fun loadPassword(context: Context, lockedFile: File): String? {
        val key = bindingKeyFor(lockedFile) ?: return null
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alias = prefs.getString(key, null) ?: return null
            KeystoreCredentialVault(context.applicationContext).retrieveSecret(alias)
        }.getOrNull()
    }

    fun removePassword(context: Context, lockedFile: File) {
        val key = bindingKeyFor(lockedFile) ?: return
        removeBindingKey(context, key)
    }

    /** Removes a previously captured binding key (call after rekey/delete succeeds). */
    fun removeBindingKey(context: Context, key: String?) {
        if (key.isNullOrBlank()) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alias = prefs.getString(key, null)
            if (!alias.isNullOrBlank()) {
                KeystoreCredentialVault(context.applicationContext).deleteSecret(alias)
            }
            prefs.edit().remove(key).apply()
        }
    }

    fun revokeAll(context: Context): Int {
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val all = prefs.all
            val vault = KeystoreCredentialVault(context.applicationContext)
            var count = 0
            for ((_, value) in all) {
                val alias = value as? String
                if (!alias.isNullOrBlank()) {
                    vault.deleteSecret(alias)
                    count++
                }
            }
            prefs.edit().clear().apply()
            count
        }.getOrDefault(0)
    }

    fun savedCount(context: Context): Int {
        return runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).all.size
        }.getOrDefault(0)
    }

    /**
     * Launches Android's native [BiometricPrompt] (API 28+) without requiring FragmentActivity.
     */
    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometric unlock requires Android 9 or higher.")
            return
        }
        try {
            val cancellationSignal = CancellationSignal()
            val executor = context.mainExecutor
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use Password", executor) { _, _ ->
                    onError("")
                }

            val prompt = builder.build()
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        val msg = errString?.toString().orEmpty()
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError("")
                        } else {
                            onError(msg.ifBlank { "Biometric authentication failed" })
                        }
                    }

                    override fun onAuthenticationFailed() {
                        // System prompt remains open for retry; no terminal callback needed
                    }
                }
            )
        } catch (t: Throwable) {
            onError(t.message ?: "Biometric authentication unavailable")
        }
    }
}
