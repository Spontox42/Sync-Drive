package com.example.drivesyncfix

import android.content.Context
import android.util.Log
import com.example.drivesyncfix.domain.DriveQuotaState
import com.example.drivesyncfix.domain.StorageUsageMetrics
import com.google.api.client.http.*
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.util.DateTime
import com.google.api.client.util.ExponentialBackOff
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File as DriveFile
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * Robust Google Drive transfer & quota manager using the official Google Drive Java client library.
 *
 * Supports:
 * - Resumable/direct file creation (`uploadFile`) and in-place updates (`updateFile`)
 * - Atomic temporary-file downloads (`downloadFile`) preserving remote modified timestamps
 * - Safe remote trashing (`trashFile`) for Move-to-Device workflows
 * - Real Drive quota telemetry (`fetchStorageQuota`) via `about.get(fields="storageQuota")`
 */
class DriveUploadManager(
    private val context: Context,
    private val accessTokenProvider: () -> String
) {
    companion object {
        private const val TAG = "DriveUploadManager"
        private const val DIRECT_UPLOAD_LIMIT = 5L * 1024 * 1024  // 5 MB
        private const val CHUNK_SIZE = 8 * 1024 * 1024  // 8 MB chunks
        private const val MAX_RETRIES = 5
    }

    private val driveService: Drive by lazy {
        val transport = NetHttpTransport()
        val jsonFactory = GsonFactory.getDefaultInstance()

        Drive.Builder(transport, jsonFactory) { request ->
            request.headers.authorization = "Bearer ${accessTokenProvider()}"
            request.numberOfRetries = MAX_RETRIES

            // Exponential backoff: 1s, 2s, 4s, 8s, 16s... up to 60s
            val backOff = ExponentialBackOff.Builder()
                .setInitialIntervalMillis(1000)
                .setMultiplier(2.0)
                .setMaxIntervalMillis(15000)
                .setMaxElapsedTimeMillis(60000)
                .build()

            val backOffHandler = HttpBackOffUnsuccessfulResponseHandler(backOff).apply {
                setBackOffRequired { response ->
                    val code = response.statusCode
                    code == 403 || code == 429 || code in 500..599
                }
            }

            request.unsuccessfulResponseHandler = HttpUnsuccessfulResponseHandler { req, res, supportsRetry ->
                if (res.statusCode == 401) {
                    Log.w(TAG, "Access token expired (401). Refreshing token…")
                    val freshToken = AuthManager.refreshAccessToken(context)
                    req.headers.authorization = "Bearer $freshToken"
                    true
                } else {
                    backOffHandler.handleResponse(req, res, supportsRetry)
                }
            }

            request.ioExceptionHandler = HttpBackOffIOExceptionHandler(backOff)
        }
            .setApplicationName("SyncDrive")
            .build()
    }

    /**
     * Uploads a new file to Drive. Handles files of any size with automatic retries.
     */
    fun uploadFile(
        localFile: File,
        driveFolderId: String,
        progressListener: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): String {
        ensureReadableLocalFile(localFile)
        return retryOperation("upload ${localFile.name}") {
            executeUpload(localFile, driveFolderId, progressListener)
        }
    }

    /**
     * Updates an existing Drive file in-place, preserving its Drive ID and updating its content
     * and modified timestamp.
     */
    fun updateFile(
        existingDriveFileId: String,
        localFile: File,
        progressListener: ((bytesUploaded: Long, totalBytes: Long) -> Unit)? = null
    ): String {
        ensureReadableLocalFile(localFile)
        return retryOperation("update ${localFile.name}") {
            executeUpdate(existingDriveFileId, localFile, progressListener)
        }
    }

    /**
     * Downloads a Drive file safely to a temporary sibling file, verifies integrity, atomically
     * moves it to [destinationFile], and restores [remoteModifiedTimeMs] when available.
     */
    fun downloadFile(
        driveFileId: String,
        destinationFile: File,
        expectedSize: Long,
        remoteModifiedTimeMs: Long = 0L,
        progressListener: ((bytesDownloaded: Long, totalBytes: Long) -> Unit)? = null
    ): File {
        val parentDir = destinationFile.parentFile
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            throw IOException("Unable to create local directory: ${parentDir.absolutePath}")
        }

        return retryOperation("download ${destinationFile.name}") {
            executeDownload(
                driveFileId = driveFileId,
                destinationFile = destinationFile,
                expectedSize = expectedSize,
                remoteModifiedTimeMs = remoteModifiedTimeMs,
                progressListener = progressListener
            )
        }
    }

    /**
     * Moves a Drive file to Trash (non-permanent deletion for safety on Move-to-Device).
     */
    fun trashFile(driveFileId: String) {
        retryOperation("trash $driveFileId") {
            val metadata = DriveFile().apply {
                trashed = true
            }
            driveService.files().update(driveFileId, metadata)
                .setFields("id, trashed")
                .execute()
        }
    }

    /**
     * Fetches real Google Drive storage quota via the Drive About API.
     */
    fun fetchStorageQuota(): DriveQuotaState.Loaded {
        val about = driveService.about().get()
            .setFields("storageQuota")
            .execute()
        val quota = about.storageQuota
        val usage = quota?.usage ?: 0L
        val limit = quota?.limit ?: 0L
        return if (limit <= 0L) {
            DriveQuotaState.Loaded(
                metrics = StorageUsageMetrics(usedBytes = usage, totalBytes = 0L),
                isUnlimited = true
            )
        } else {
            DriveQuotaState.Loaded(
                metrics = StorageUsageMetrics(usedBytes = usage, totalBytes = limit),
                isUnlimited = false
            )
        }
    }

    private fun ensureReadableLocalFile(localFile: File) {
        if (!localFile.exists()) {
            throw FileNotFoundException("File no longer exists: ${localFile.absolutePath}")
        }
        if (!localFile.canRead()) {
            throw IOException("File cannot be read (permission or locked): ${localFile.name}")
        }
    }

    private fun <T> retryOperation(label: String, block: () -> T): T {
        var attempt = 0
        var lastException: Exception? = null

        while (attempt < 3) {
            try {
                return block()
            } catch (e: Exception) {
                lastException = e
                attempt++
                Log.w(TAG, "Attempt $attempt failed for $label: ${e.message}")

                if (attempt < 3) {
                    try {
                        Thread.sleep(1000L * attempt)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
            }
        }

        throw lastException ?: IOException("Operation failed after multiple attempts: $label")
    }

    private fun executeUpload(
        localFile: File,
        driveFolderId: String,
        progressListener: ((bytesUploaded: Long, totalBytes: Long) -> Unit)?
    ): String {
        val mimeType = guessMimeType(localFile)

        val fileMetadata = DriveFile().apply {
            name = localFile.name
            parents = listOf(driveFolderId)
            if (localFile.lastModified() > 0L) {
                modifiedTime = DateTime(localFile.lastModified())
            }
        }

        val mediaContent = FileContent(mimeType, localFile)

        val request = driveService.files().create(fileMetadata, mediaContent)
            .setFields("id")

        configureUploader(request.mediaHttpUploader, localFile.length(), progressListener)

        val driveFile = request.execute()
        return driveFile.id
    }

    private fun executeUpdate(
        existingDriveFileId: String,
        localFile: File,
        progressListener: ((bytesUploaded: Long, totalBytes: Long) -> Unit)?
    ): String {
        val mimeType = guessMimeType(localFile)

        val fileMetadata = DriveFile().apply {
            name = localFile.name
            if (localFile.lastModified() > 0L) {
                modifiedTime = DateTime(localFile.lastModified())
            }
        }

        val mediaContent = FileContent(mimeType, localFile)

        val request = driveService.files().update(existingDriveFileId, fileMetadata, mediaContent)
            .setFields("id")

        configureUploader(request.mediaHttpUploader, localFile.length(), progressListener)

        val driveFile = request.execute()
        return driveFile.id
    }

    private fun configureUploader(
        uploader: com.google.api.client.googleapis.media.MediaHttpUploader,
        totalBytes: Long,
        progressListener: ((bytesUploaded: Long, totalBytes: Long) -> Unit)?
    ) {
        if (totalBytes < DIRECT_UPLOAD_LIMIT) {
            uploader.isDirectUploadEnabled = true
        } else {
            uploader.isDirectUploadEnabled = false
            uploader.chunkSize = CHUNK_SIZE
        }

        if (progressListener != null) {
            uploader.setProgressListener { progress ->
                progressListener(progress.numBytesUploaded, totalBytes)
            }
        }
    }

    private fun executeDownload(
        driveFileId: String,
        destinationFile: File,
        expectedSize: Long,
        remoteModifiedTimeMs: Long,
        progressListener: ((bytesDownloaded: Long, totalBytes: Long) -> Unit)?
    ): File {
        val tempFile = File(
            destinationFile.parentFile,
            ".syncdrive_part_${UUID.randomUUID().toString().take(8)}"
        )

        try {
            val request = driveService.files().get(driveFileId)
            val downloader = request.mediaHttpDownloader
            downloader.isDirectDownloadEnabled = expectedSize in 0 until DIRECT_UPLOAD_LIMIT
            if (!downloader.isDirectDownloadEnabled) {
                downloader.chunkSize = CHUNK_SIZE
            }
            if (progressListener != null) {
                downloader.setProgressListener { progress ->
                    val downloaded = progress.numBytesDownloaded.coerceAtMost(
                        if (expectedSize > 0L) expectedSize else Long.MAX_VALUE
                    )
                    progressListener(downloaded, expectedSize)
                }
            }

            FileOutputStream(tempFile).use { output ->
                request.executeMediaAndDownloadTo(output)
                output.flush()
            }

            if (!tempFile.exists()) {
                throw IOException("Downloaded temporary file missing for ${destinationFile.name}")
            }
            if (expectedSize > 0L && tempFile.length() != expectedSize) {
                throw IOException(
                    "Downloaded size mismatch for ${destinationFile.name}: got ${tempFile.length()}, expected $expectedSize"
                )
            }

            if (destinationFile.exists() && !destinationFile.delete()) {
                throw IOException("Could not overwrite existing local file: ${destinationFile.absolutePath}")
            }
            if (!tempFile.renameTo(destinationFile)) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }

            if (remoteModifiedTimeMs > 0L) {
                destinationFile.setLastModified(remoteModifiedTimeMs)
            }
            progressListener?.invoke(destinationFile.length(), expectedSize.coerceAtLeast(destinationFile.length()))
            return destinationFile
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun guessMimeType(file: File): String {
        val ext = file.extension.lowercase()
        return android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
