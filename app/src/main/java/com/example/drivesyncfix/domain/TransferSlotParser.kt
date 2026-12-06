package com.example.drivesyncfix.domain

/**
 * Structured telemetry model and serializer/parser for active parallel upload slots
 * passed through WorkManager progress Data.
 */
data class ActiveTransferSlot(
    val slotIndex: Int,
    val fileName: String,
    val bytesUploaded: Long,
    val totalBytes: Long
) {
    val progressPercent: Int
        get() = if (totalBytes > 0L) {
            ((bytesUploaded.coerceAtLeast(0L) * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (bytesUploaded.coerceAtLeast(0L).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

object TransferSlotParser {

    fun encodeSlot(fileName: String, bytesUploaded: Long, totalBytes: Long): String {
        return "$fileName|${bytesUploaded.coerceAtLeast(0L)}|${totalBytes.coerceAtLeast(0L)}"
    }

    /**
     * Parses from the right so file names containing '|' characters are preserved intact.
     */
    fun parseSlot(slotIndex: Int, encoded: String?): ActiveTransferSlot? {
        if (encoded.isNullOrBlank()) return null
        val lastSep = encoded.lastIndexOf('|')
        if (lastSep <= 0) return null
        val secondLastSep = encoded.lastIndexOf('|', startIndex = lastSep - 1)
        if (secondLastSep <= 0) return null

        val fileName = encoded.substring(0, secondLastSep)
        val bytesUploaded = encoded.substring(secondLastSep + 1, lastSep).toLongOrNull() ?: return null
        val totalBytes = encoded.substring(lastSep + 1).toLongOrNull() ?: return null

        if (fileName.isBlank()) return null

        return ActiveTransferSlot(
            slotIndex = slotIndex,
            fileName = fileName,
            bytesUploaded = bytesUploaded.coerceAtLeast(0L),
            totalBytes = totalBytes.coerceAtLeast(0L)
        )
    }
}
