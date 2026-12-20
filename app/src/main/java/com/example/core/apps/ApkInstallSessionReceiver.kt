package com.example.core.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Receives installation status callbacks from Android's [PackageInstaller.Session]
 * when fallback session-based installation is used. Launches the OS user-confirmation
 * dialog on [PackageInstaller.STATUS_PENDING_USER_ACTION].
 */
class ApkInstallSessionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    val resolved = context.packageManager.resolveActivity(confirmIntent, 0)
                    val resolvedPkg = resolved?.activityInfo?.packageName.orEmpty()
                    val isSystemApp = resolved?.activityInfo?.applicationInfo?.let { appInfo ->
                        (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    } == true
                    val isInstallerPkg = resolvedPkg.contains("packageinstaller", ignoreCase = true) ||
                        resolvedPkg == "com.android.vending" ||
                        resolvedPkg == "com.miui.packageinstaller" ||
                        resolvedPkg == "com.samsung.android.packageinstaller"
                    if (!isSystemApp || !isInstallerPkg) {
                        emitStatus("Blocked untrusted installer confirmation intent.")
                        return
                    }
                    confirmIntent.selector = null
                    confirmIntent.flags = (confirmIntent.flags and
                        (Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION).inv()) or
                        Intent.FLAG_ACTIVITY_NEW_TASK
                    runCatching { context.startActivity(confirmIntent) }
                        .onFailure { err ->
                            emitStatus("Unable to open system installer confirmation: ${err.message}")
                        }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty()
                if (pkg.isNotBlank()) {
                    emitStatus("Installed $pkg")
                }
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                emitStatus("APK installation cancelled.")
            }

            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Package installer error (code $status)"
                emitStatus("Install failed: $detail")
            }
        }
    }

    companion object {
        private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

        internal fun emitStatus(message: String) {
            _statusMessages.tryEmit(message)
        }
    }
}
