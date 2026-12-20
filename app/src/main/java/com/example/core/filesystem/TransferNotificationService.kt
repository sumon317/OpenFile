package com.example.core.filesystem

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.database.OpenFileDatabase
import com.example.core.database.TransferJobEntity
import com.example.core.model.formatByteSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that mirrors active transfer/archive jobs (copy, move, extract,
 * compress, upload, download) into an ongoing progress notification, so long
 * operations keep the process alive and stay visible outside the app.
 */
class TransferNotificationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collector: Job? = null

    companion object {
        private const val CHANNEL_ID = "openfile_transfer_channel"
        private const val NOTIFICATION_ID = 4203

        /** Starts (or reuses) the service so the ongoing transfer notification appears. */
        fun ensureRunning(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TransferNotificationService::class.java)
                )
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(emptyList()),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification(emptyList()))
        }
        if (collector?.isActive != true) {
            collector = scope.launch {
                OpenFileDatabase.getInstance(this@TransferNotificationService).dao()
                    .observeTransferJobs()
                    .collectLatest { jobs ->
                        val active = jobs.filter {
                            it.status == "RUNNING" || it.status == "PAUSED" || it.status == "QUEUED"
                        }
                        if (active.isEmpty()) {
                            stopForegroundAndSelf()
                        } else {
                            runCatching {
                                val manager = getSystemService(NotificationManager::class.java)
                                manager?.notify(NOTIFICATION_ID, buildNotification(active))
                            }
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    private fun stopForegroundAndSelf() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        collector?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(active: List<TransferJobEntity>): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val totalBytes = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
        val doneBytes = active.sumOf { it.transferredBytes.coerceAtLeast(0L) }
        val indeterminate = active.isEmpty() || totalBytes <= 0L
        val title = when {
            active.isEmpty() -> "Preparing transfer..."
            active.size == 1 -> active.first().title
            else -> "${active.size} operations in progress"
        }
        val text = when {
            active.isEmpty() -> "Starting file operation"
            active.size == 1 -> {
                val job = active.first()
                val sizeText = if (job.totalBytes > 0L) {
                    "${formatByteSize(job.transferredBytes)} / ${formatByteSize(job.totalBytes)}"
                } else if (job.totalFiles > 0) {
                    "${job.processedFiles}/${job.totalFiles} files • ${formatByteSize(job.transferredBytes)}"
                } else {
                    formatByteSize(job.transferredBytes)
                }
                val statusText = job.status.lowercase().replaceFirstChar { it.uppercase() }
                "$sizeText • $statusText"
            }
            else -> "${formatByteSize(doneBytes)}" +
                if (totalBytes > 0L) " / ${formatByteSize(totalBytes)}" else ""
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(
                1000,
                if (indeterminate) 0 else ((doneBytes * 1000L) / totalBytes).toInt().coerceIn(0, 1000),
                indeterminate
            )
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.transfer_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progress of file transfers and archive operations"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }
}
