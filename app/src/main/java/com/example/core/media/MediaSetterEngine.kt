package com.example.core.media

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Sets images as wallpaper and audio files as default ringtone / notification / alarm sounds.
 *
 * Setting default sounds writes system settings, so [Settings.System.canWrite] must be granted
 * first - use [needsWriteSettings] and [openWriteSettingsPermission] to prompt the user.
 */
enum class DefaultSoundType(val label: String) {
    RINGTONE("Ringtone"),
    NOTIFICATION("Notification Sound"),
    ALARM("Alarm Sound")
}

object MediaSetterEngine {

    fun needsWriteSettings(context: Context): Boolean = !Settings.System.canWrite(context)

    fun openWriteSettingsPermission(context: Context) {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    suspend fun setWallpaper(
        context: Context,
        file: FileReference,
        lockScreen: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val manager = WallpaperManager.getInstance(context)
            openSource(context, file)?.use { input ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    manager.setStream(
                        input,
                        null,
                        true,
                        if (lockScreen) WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM
                    )
                } else {
                    manager.setStream(input)
                }
            } ?: error("Cannot read image file")
            Unit
        }
    }

    suspend fun setDefaultSound(
        context: Context,
        file: FileReference,
        type: DefaultSoundType
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!Settings.System.canWrite(context)) {
                throw SecurityException("Allow OpenFile to modify system settings first")
            }
            val resolver = context.contentResolver
            val targetDir = when (type) {
                DefaultSoundType.RINGTONE -> Environment.DIRECTORY_RINGTONES
                DefaultSoundType.NOTIFICATION -> Environment.DIRECTORY_NOTIFICATIONS
                DefaultSoundType.ALARM -> Environment.DIRECTORY_ALARMS
            }
            val ringtoneType = when (type) {
                DefaultSoundType.RINGTONE -> RingtoneManager.TYPE_RINGTONE
                DefaultSoundType.NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
                DefaultSoundType.ALARM -> RingtoneManager.TYPE_ALARM
            }

            val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, file.mimeType.takeIf { it.startsWith("audio/") } ?: "audio/mpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, targetDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                    when (type) {
                        DefaultSoundType.RINGTONE -> put(MediaStore.Audio.Media.IS_RINGTONE, true)
                        DefaultSoundType.NOTIFICATION -> put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                        DefaultSoundType.ALARM -> put(MediaStore.Audio.Media.IS_ALARM, true)
                    }
                }
                val inserted = resolver.insert(collection, values)
                    ?: error("Could not create media entry")
                try {
                    openSource(context, file)?.use { input ->
                        resolver.openOutputStream(inserted)?.use { out -> input.copyTo(out) }
                            ?: error("Could not write media entry")
                    } ?: error("Cannot read audio file")
                    val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(inserted, ready, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(inserted, null, null) }
                    throw t
                }
                inserted
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(targetDir).apply { mkdirs() }
                val target = File(dir, file.displayName)
                openSource(context, file)?.use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                } ?: error("Cannot read audio file")
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(target.absolutePath), arrayOf(file.mimeType), null
                )
                Uri.fromFile(target)
            }

            RingtoneManager.setActualDefaultRingtoneUri(context, ringtoneType, uri)
            Unit
        }
    }

    private fun openSource(context: Context, file: FileReference): InputStream? = runCatching {
        val backing = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
        when {
            file.uriOrPath.startsWith("content://") ->
                context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))
            backing != null && backing.startsWith("content://") ->
                context.contentResolver.openInputStream(Uri.parse(backing))
            backing != null -> File(backing).takeIf { it.exists() }?.inputStream()
            file.providerType == ProviderType.LOCAL -> File(file.uriOrPath).takeIf { it.exists() }?.inputStream()
            else -> null
        }
    }.getOrNull()
}
