package com.example.drivesyncfix

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.drivesyncfix.domain.ConflictResolutionChoice

/**
 * Manages system notifications alerting users when Two-Way Sync detects file conflicts,
 * surfacing the newest-wins default and allowing manual override.
 */
object ConflictNotificationHelper {

    const val CHANNEL_CONFLICTS_ID = "sync_conflict_channel"
    const val NOTIFICATION_CONFLICT_ID = 2002
    const val EXTRA_OPEN_CONFLICTS = "extra_open_conflicts"

    fun postConflictNotification(context: Context, pendingConflicts: List<SyncConflict>) {
        if (pendingConflicts.isEmpty()) {
            cancelConflictNotification(context)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)

        val first = pendingConflicts.first()
        val defaultDesc = when (first.defaultResolutionChoice()) {
            ConflictResolutionChoice.KEEP_LOCAL -> "Default (Newest): Keep Device copy"
            ConflictResolutionChoice.KEEP_REMOTE -> "Default (Newest): Keep Drive copy"
            else -> "Default: Keep newer file"
        }

        val title = if (pendingConflicts.size == 1) {
            "Two-Way Conflict: ${first.fileName}"
        } else {
            "${pendingConflicts.size} Two-Way Sync Conflicts Detected"
        }

        val body = if (pendingConflicts.size == 1) {
            "$defaultDesc. Tap to review or manually override."
        } else {
            "Latest: ${first.fileName} ($defaultDesc). Tap to review or override."
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CONFLICTS, true)
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            201,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val applyDefaultIntent = Intent(context, ConflictActionReceiver::class.java).apply {
            action = ConflictActionReceiver.ACTION_APPLY_DEFAULT_ALL
        }
        val applyDefaultPendingIntent = PendingIntent.getBroadcast(
            context,
            202,
            applyDefaultIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_CONFLICTS_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_edit,
                "Review / Override",
                openAppPendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_save,
                "Use Newest",
                applyDefaultPendingIntent
            )

        nm.notify(NOTIFICATION_CONFLICT_ID, builder.build())
    }

    fun cancelConflictNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(NOTIFICATION_CONFLICT_ID)
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_CONFLICTS_ID,
                "Sync Conflict Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when Two-Way Sync detects conflicting edits on device and Google Drive"
            }
            nm.createNotificationChannel(channel)
        }
    }
}
