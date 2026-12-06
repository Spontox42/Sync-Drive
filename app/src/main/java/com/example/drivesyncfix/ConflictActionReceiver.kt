package com.example.drivesyncfix

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.drivesyncfix.domain.ConflictResolutionChoice

/**
 * Handles quick-action taps on Two-Way Sync conflict notifications.
 */
class ConflictActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_APPLY_DEFAULT_ALL) return

        val request = OneTimeWorkRequestBuilder<ConflictResolutionWorker>()
            .setInputData(
                workDataOf(
                    ConflictResolutionWorker.KEY_RESOLVE_ALL_DEFAULT to true,
                    ConflictResolutionWorker.KEY_CHOICE to ConflictResolutionChoice.KEEP_NEWER_DEFAULT.name
                )
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            ConflictResolutionWorker.WORK_NAME_CONFLICT_RESOLVE,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    companion object {
        const val ACTION_APPLY_DEFAULT_ALL = "com.example.drivesyncfix.ACTION_APPLY_DEFAULT_CONFLICTS"
    }
}
