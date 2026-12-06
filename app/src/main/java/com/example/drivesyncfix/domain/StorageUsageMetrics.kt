package com.example.drivesyncfix.domain

import android.os.Environment
import android.os.StatFs

enum class StorageUsageSeverity {
    NORMAL,
    WARNING,
    CRITICAL
}

data class StorageUsageMetrics(
    val usedBytes: Long,
    val totalBytes: Long
) {
    val safeTotalBytes: Long
        get() = totalBytes.coerceAtLeast(0L)

    val safeUsedBytes: Long
        get() = if (safeTotalBytes > 0L) {
            usedBytes.coerceIn(0L, safeTotalBytes)
        } else {
            usedBytes.coerceAtLeast(0L)
        }

    val freeBytes: Long
        get() = (safeTotalBytes - safeUsedBytes).coerceAtLeast(0L)

    val usedFraction: Float
        get() = if (safeTotalBytes > 0L) {
            (safeUsedBytes.toDouble() / safeTotalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

    val usedPercent: Int
        get() = (usedFraction * 100f).toInt().coerceIn(0, 100)

    val severity: StorageUsageSeverity
        get() = when {
            usedFraction >= 0.95f -> StorageUsageSeverity.CRITICAL
            usedFraction >= 0.85f -> StorageUsageSeverity.WARNING
            else -> StorageUsageSeverity.NORMAL
        }
}

sealed interface DriveQuotaState {
    data object SignedOut : DriveQuotaState
    data object Loading : DriveQuotaState
    data class Loaded(
        val metrics: StorageUsageMetrics,
        val isUnlimited: Boolean = false
    ) : DriveQuotaState
    data class Error(val message: String) : DriveQuotaState
}

object DeviceStorageProvider {
    fun readDeviceStorage(): StorageUsageMetrics {
        return runCatching {
            val path = Environment.getDataDirectory()
            val stat = StatFs(path.path)
            val total = stat.totalBytes
            val available = stat.availableBytes
            val used = (total - available).coerceAtLeast(0L)
            StorageUsageMetrics(usedBytes = used, totalBytes = total)
        }.getOrElse {
            StorageUsageMetrics(usedBytes = 0L, totalBytes = 0L)
        }
    }
}
