package com.example.drivesyncfix.domain

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import java.io.File

/**
 * Pure document-ID and URI-path parsing helpers paired with an Android resolver
 * for Storage Access Framework tree URIs.
 */
object TreeUriParser {

    private const val TAG = "TreeUriParser"

    /**
     * Pure parser for external storage document IDs (e.g. "primary:DCIM/Camera", "ABCD-1234:Photos").
     */
    fun parseExternalStorageDocId(docId: String, primaryRootPath: String): String? {
        val trimmed = docId.trim()
        if (trimmed.isEmpty()) return null
        val colonIdx = trimmed.indexOf(':')
        val volume = if (colonIdx >= 0) trimmed.substring(0, colonIdx) else trimmed
        val relativePath = if (colonIdx >= 0) trimmed.substring(colonIdx + 1).trimStart('/') else ""

        return if (volume.equals("primary", ignoreCase = true)) {
            if (relativePath.isEmpty()) {
                primaryRootPath.trimEnd('/')
            } else {
                "${primaryRootPath.trimEnd('/')}/$relativePath"
            }
        } else {
            if (relativePath.isEmpty()) {
                "/storage/$volume"
            } else {
                "/storage/$volume/$relativePath"
            }
        }
    }

    /**
     * Pure parser for Downloads provider raw paths (e.g. "raw:/storage/emulated/0/Download/Sub").
     */
    fun parseDownloadsRawDocId(docId: String): String? {
        val trimmed = docId.trim()
        return when {
            trimmed.startsWith("raw:") -> trimmed.substringAfter("raw:").ifBlank { null }
            trimmed.startsWith("/storage/") -> trimmed
            else -> null
        }
    }

    /**
     * Pure extractor for tree/document IDs embedded in URI paths when DocumentsContract cannot parse them.
     */
    fun extractDocIdFromUriPath(uriPath: String): String? {
        return when {
            uriPath.contains("/tree/") -> uriPath.substringAfter("/tree/").substringBefore("/document/").ifBlank { null }
            uriPath.contains("/document/") -> uriPath.substringAfter("/document/").ifBlank { null }
            else -> null
        }
    }

    /**
     * Resolves a Storage Access Framework tree URI to a local [File] directory.
     */
    fun resolveTreeUriToFile(context: Context, treeUri: Uri): File? {
        try {
            val authority = treeUri.authority ?: ""

            if (treeUri.scheme == "file") {
                treeUri.path?.let { path ->
                    val file = File(path)
                    if (file.exists()) return file
                }
            }

            var docId: String? = null
            if (DocumentsContract.isTreeUri(treeUri)) {
                docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            }
            if (docId == null) {
                docId = runCatching { DocumentsContract.getDocumentId(treeUri) }.getOrNull()
            }
            if (docId == null) {
                val decodedPath = Uri.decode(treeUri.path ?: "")
                docId = extractDocIdFromUriPath(decodedPath)
            }

            val primaryRoot = Environment.getExternalStorageDirectory().path

            if (authority == "com.android.externalstorage.documents" || authority.contains("externalstorage")) {
                if (docId != null) {
                    val resolved = parseExternalStorageDocId(docId, primaryRoot)
                    if (resolved != null) {
                        val candidate = File(resolved)
                        if (candidate.exists()) return candidate

                        val parts = docId.split(":")
                        val volume = parts[0]
                        val rel = if (parts.size > 1) parts[1] else ""
                        if (!volume.equals("primary", ignoreCase = true)) {
                            val alt = File("/mnt/media_rw/$volume/$rel")
                            if (alt.exists()) return alt
                            File("/storage").listFiles()?.firstOrNull {
                                it.name.equals(volume, ignoreCase = true)
                            }?.let { volDir ->
                                return if (rel.isEmpty()) volDir else File(volDir, rel)
                            }
                        }
                        return candidate
                    }
                }
            }

            if (authority == "com.android.providers.downloads.documents" || authority.contains("downloads")) {
                if (docId != null) {
                    parseDownloadsRawDocId(docId)?.let { return File(it) }
                    val downloadId = docId.substringAfterLast(":")
                    downloadId.toLongOrNull()?.let { numericId ->
                        val contentUri = ContentUris.withAppendedId(
                            Uri.parse("content://downloads/public_downloads"),
                            numericId
                        )
                        getDataColumn(context, contentUri)?.let { return File(it) }
                    }
                }
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (downloadDir.exists()) return downloadDir
            }

            if (authority == "com.android.providers.media.documents" || authority.contains("media")) {
                if (docId != null) {
                    val parts = docId.split(":")
                    val type = parts.getOrNull(0)
                    val id = parts.getOrNull(1)?.toLongOrNull()
                    if (id != null) {
                        val contentUri = when (type) {
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> MediaStore.Files.getContentUri("external")
                        }
                        val itemUri = ContentUris.withAppendedId(contentUri, id)
                        getDataColumn(context, itemUri)?.let { path ->
                            val file = File(path)
                            return if (file.isDirectory) file else file.parentFile
                        }
                    }
                }
            }

            getDataColumn(context, treeUri)?.let { path ->
                val file = File(path)
                return if (file.isDirectory) file else file.parentFile
            }

            val decoded = Uri.decode(treeUri.toString())
            if (decoded.contains("/storage/")) {
                val cleaned = decoded
                    .substring(decoded.indexOf("/storage/"))
                    .substringBefore("?")
                    .substringBefore("#")
                    .trim()
                val file = File(cleaned)
                if (file.exists()) return file
            }

            if (docId != null && docId.contains("primary:", ignoreCase = true)) {
                val rel = docId.substringAfter(":")
                return File(Environment.getExternalStorageDirectory(), rel)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve tree URI", e)
        }
        return null
    }

    private fun getDataColumn(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx != -1) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
