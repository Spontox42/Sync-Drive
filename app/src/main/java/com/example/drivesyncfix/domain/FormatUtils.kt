package com.example.drivesyncfix.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure formatting helpers for byte sizes and log timestamps.
 */
object FormatUtils {

    private const val KB = 1024L
    private const val MB = 1024L * 1024L
    private const val GB = 1024L * 1024L * 1024L
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    fun formatFileSize(bytes: Long): String {
        val safeBytes = bytes.coerceAtLeast(0L)
        return when {
            safeBytes < KB -> "$safeBytes B"
            safeBytes < MB -> "${safeBytes / KB} KB"
            safeBytes < GB -> String.format(Locale.US, "%.1f MB", safeBytes / MB.toDouble())
            else -> String.format(Locale.US, "%.2f GB", safeBytes / GB.toDouble())
        }
    }

    fun formatLogTimestamp(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault()
    ): String {
        val diff = now - timestamp
        val pattern = if (diff in 0 until ONE_DAY_MS) "HH:mm" else "MMM d, HH:mm"
        return SimpleDateFormat(pattern, locale).format(Date(timestamp))
    }

    fun formatFullTimestamp(
        timestamp: Long,
        locale: Locale = Locale.getDefault()
    ): String {
        return SimpleDateFormat("MMM d, yyyy · HH:mm:ss", locale).format(Date(timestamp))
    }

    fun formatIntervalLabel(intervalHours: Int): String = when (intervalHours) {
        1 -> "Every 1h"
        3 -> "Every 3h"
        6 -> "Every 6h"
        12 -> "Every 12h"
        else -> "Every 24h"
    }
}
