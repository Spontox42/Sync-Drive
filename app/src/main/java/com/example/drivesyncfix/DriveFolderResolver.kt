package com.example.drivesyncfix

import android.content.Context
import android.util.Log
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File as DriveFile
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class RemoteDriveFile(
    val id: String,
    val name: String,
    val relativePath: String,
    val parentFolderId: String,
    val size: Long,
    val modifiedTimeMs: Long
)

/**
 * Resolves local folder paths to Drive folder IDs, creating folders as needed,
 * and supports recursive Drive folder listing for bidirectional and download/move sync modes.
 *
 * Thread-safe for parallel operations.
 */
class DriveFolderResolver(
    private val context: Context,
    private val rootFolderId: String
) {
    companion object {
        private const val TAG = "DriveFolderResolver"
        private const val PAGE_SIZE = 1000
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val GOOGLE_APPS_MIME_PREFIX = "application/vnd.google-apps."
    }

    // Thread-safe caches: relative folder path ("" for root, "/" separator) -> Drive folder ID
    private val folderCache = ConcurrentHashMap<String, String>().apply {
        put("", rootFolderId)
    }

    // folderId -> Map<"name|size" -> driveFileId>
    private val folderContentsCache = ConcurrentHashMap<String, Map<String, String>>()

    // Reuse a single Drive service instance with backoff and retry
    private val driveService: Drive by lazy {
        val transport = NetHttpTransport()
        val jsonFactory = GsonFactory.getDefaultInstance()
        Drive.Builder(transport, jsonFactory) { request ->
            request.headers.authorization = "Bearer ${AuthManager.getFreshAccessToken(context)}"
            request.numberOfRetries = 5

            val backOff = com.google.api.client.util.ExponentialBackOff.Builder()
                .setInitialIntervalMillis(1000)
                .setMultiplier(2.0)
                .setMaxIntervalMillis(15000)
                .setMaxElapsedTimeMillis(60000)
                .build()

            val backOffHandler = com.google.api.client.http.HttpBackOffUnsuccessfulResponseHandler(backOff).apply {
                setBackOffRequired { response ->
                    val code = response.statusCode
                    code == 403 || code == 429 || code in 500..599
                }
            }

            request.unsuccessfulResponseHandler = com.google.api.client.http.HttpUnsuccessfulResponseHandler { req, res, supportsRetry ->
                if (res.statusCode == 401) {
                    val freshToken = AuthManager.refreshAccessToken(context)
                    req.headers.authorization = "Bearer $freshToken"
                    true
                } else {
                    backOffHandler.handleResponse(req, res, supportsRetry)
                }
            }

            request.ioExceptionHandler = com.google.api.client.http.HttpBackOffIOExceptionHandler(backOff)
        }
            .setApplicationName("SyncDrive")
            .build()
    }

    fun resolveFolderFor(relativeFilePath: String): String {
        val normalized = relativeFilePath.replace('\\', '/')
        val parentPath = File(normalized).parent?.replace('\\', '/') ?: return rootFolderId
        return resolvePath(parentPath)
    }

    @Synchronized
    fun resolvePath(path: String): String {
        val normalized = path.replace('\\', '/').trim('/')
        if (normalized.isEmpty()) return rootFolderId
        folderCache[normalized]?.let { return it }

        val parentPath = File(normalized).parent?.replace('\\', '/') ?: ""
        val parentId = if (parentPath.isEmpty()) rootFolderId else resolvePath(parentPath)
        val folderName = File(normalized).name

        val existingId = findChildFolder(parentId, folderName)
        val folderId = existingId ?: createFolder(parentId, folderName)

        folderCache[normalized] = folderId
        return folderId
    }

    /**
     * Checks if a file with this name and size exists on Drive.
     */
    fun findExistingFile(folderId: String, fileName: String, fileSize: Long): String? {
        val contents = getFolderContents(folderId)
        return contents["$fileName|$fileSize"]
    }

    /**
     * Batch-fetch ALL files in a Drive folder using the client library.
     * Returns a map of "name|size" -> driveFileId.
     */
    @Synchronized
    fun getFolderContents(folderId: String): Map<String, String> {
        folderContentsCache[folderId]?.let { return it }

        val drive = driveService
        val fileMap = mutableMapOf<String, String>()
        var pageToken: String? = null
        var totalFetched = 0

        try {
            do {
                val result = drive.files().list()
                    .setQ("'$folderId' in parents and trashed = false and mimeType != '$FOLDER_MIME_TYPE'")
                    .setFields("nextPageToken, files(id, name, size)")
                    .setPageSize(PAGE_SIZE)
                    .apply { if (pageToken != null) this.pageToken = pageToken }
                    .execute()

                for (file in result.files ?: emptyList()) {
                    val size = file.getSize()
                    if (size != null) {
                        fileMap["${file.name}|$size"] = file.id
                    }
                    totalFetched++
                }

                pageToken = result.nextPageToken
            } while (pageToken != null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list folder $folderId: ${e.message}", e)
        }

        Log.d(TAG, "Cached $totalFetched files from Drive folder $folderId")
        folderContentsCache[folderId] = fileMap
        return fileMap
    }

    /**
     * Lists all binary files and child folders inside [folderId] with size and modifiedTime metadata.
     * Native Google Docs/Sheets/Slides items (which lack binary size) are skipped safely.
     */
    fun listFolderEntriesDetailed(
        folderId: String,
        relativePrefix: String = ""
    ): Pair<List<RemoteDriveFile>, List<Pair<String, String>>> {
        val drive = driveService
        val files = mutableListOf<RemoteDriveFile>()
        val childFolders = mutableListOf<Pair<String, String>>()
        val cacheEntries = mutableMapOf<String, String>()
        var pageToken: String? = null

        do {
            val result = drive.files().list()
                .setQ("'$folderId' in parents and trashed = false")
                .setFields("nextPageToken, files(id, name, size, modifiedTime, mimeType)")
                .setPageSize(PAGE_SIZE)
                .apply { if (pageToken != null) this.pageToken = pageToken }
                .execute()

            for (entry in result.files ?: emptyList()) {
                val id = entry.id ?: continue
                val name = entry.name ?: continue
                val mime = entry.mimeType ?: ""

                if (mime == FOLDER_MIME_TYPE) {
                    childFolders.add(id to name)
                } else if (!mime.startsWith(GOOGLE_APPS_MIME_PREFIX)) {
                    val size = entry.getSize() ?: continue
                    val modMs = entry.modifiedTime?.value ?: 0L
                    val relPath = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"
                    files.add(
                        RemoteDriveFile(
                            id = id,
                            name = name,
                            relativePath = relPath,
                            parentFolderId = folderId,
                            size = size,
                            modifiedTimeMs = modMs
                        )
                    )
                    cacheEntries["$name|$size"] = id
                }
            }

            pageToken = result.nextPageToken
        } while (pageToken != null)

        folderContentsCache[folderId] = cacheEntries
        return files to childFolders
    }

    /**
     * Recursively enumerates all downloadable binary files under [folderId],
     * respecting exclusion rules and populating [folderCache] as it traverses.
     */
    fun listAllFilesRecursively(
        folderId: String = rootFolderId,
        relativePrefix: String = "",
        excludedDirNames: Set<String> = emptySet(),
        excludedExtensions: Set<String> = emptySet(),
        visitedFolderIds: MutableSet<String> = mutableSetOf()
    ): List<RemoteDriveFile> {
        if (!visitedFolderIds.add(folderId)) return emptyList()
        if (relativePrefix.isNotEmpty()) {
            folderCache[relativePrefix] = folderId
        }

        val normalizedExcludedDirs = excludedDirNames.map { it.lowercase() }.toSet()
        val normalizedExcludedExts = excludedExtensions.map { it.lowercase().trimStart('.') }.toSet()

        val result = mutableListOf<RemoteDriveFile>()
        val (directFiles, subFolders) = listFolderEntriesDetailed(folderId, relativePrefix)

        for (file in directFiles) {
            if (file.name.startsWith(".")) continue
            val ext = file.name.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty() && ext in normalizedExcludedExts) continue
            result.add(file)
        }

        for ((childId, childName) in subFolders) {
            if (childName.startsWith(".")) continue
            if (childName.lowercase() in normalizedExcludedDirs) continue
            val childPrefix = if (relativePrefix.isEmpty()) childName else "$relativePrefix/$childName"
            result.addAll(
                listAllFilesRecursively(
                    folderId = childId,
                    relativePrefix = childPrefix,
                    excludedDirNames = excludedDirNames,
                    excludedExtensions = excludedExtensions,
                    visitedFolderIds = visitedFolderIds
                )
            )
        }

        return result
    }

    @Synchronized
    fun addToCache(folderId: String, fileName: String, fileSize: Long, fileId: String) {
        val contents = (folderContentsCache[folderId] ?: emptyMap()).toMutableMap()
        contents["$fileName|$fileSize"] = fileId
        folderContentsCache[folderId] = contents
    }

    /**
     * Lists direct child folders under [parentId] ("root" for My Drive) sorted alphabetically
     * for the interactive destination folder picker.
     */
    fun listChildFolders(parentId: String = "root"): List<DriveFolderItem> {
        val drive = driveService
        val folders = mutableListOf<DriveFolderItem>()
        var pageToken: String? = null

        do {
            val result = drive.files().list()
                .setQ("'$parentId' in parents and mimeType = '$FOLDER_MIME_TYPE' and trashed = false")
                .setFields("nextPageToken, files(id, name)")
                .setOrderBy("name")
                .setPageSize(PAGE_SIZE)
                .apply { if (pageToken != null) this.pageToken = pageToken }
                .execute()

            for (folder in result.files ?: emptyList()) {
                val id = folder.id ?: continue
                val name = folder.name ?: continue
                folders.add(DriveFolderItem(id = id, name = name))
            }
            pageToken = result.nextPageToken
        } while (pageToken != null)

        return folders.sortedBy { it.name.lowercase() }
    }

    /**
     * Creates a subfolder inside [parentId] on Google Drive and returns its metadata.
     */
    fun createChildFolder(parentId: String, name: String): DriveFolderItem {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Folder name cannot be blank" }
        val existingId = findChildFolder(parentId, trimmed)
        val folderId = existingId ?: createFolder(parentId, trimmed)
        return DriveFolderItem(id = folderId, name = trimmed)
    }

    /**
     * Fetches a human-readable Drive folder name for display (returns "My Drive" for "root").
     */
    fun getFolderDisplayName(folderId: String): String {
        if (folderId == "root") return "My Drive"
        return runCatching {
            driveService.files().get(folderId)
                .setFields("id, name")
                .execute()
                .name
                ?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: folderId
    }

    private fun findChildFolder(parentId: String, name: String): String? {
        val drive = driveService
        val safeName = name.replace("'", "\\'")
        val result = drive.files().list()
            .setQ("'$parentId' in parents and name = '$safeName' and mimeType = '$FOLDER_MIME_TYPE' and trashed = false")
            .setFields("files(id)")
            .setPageSize(1)
            .execute()

        return result.files?.firstOrNull()?.id
    }

    private fun createFolder(parentId: String, name: String): String {
        val drive = driveService
        val folderMetadata = DriveFile().apply {
            this.name = name
            this.mimeType = FOLDER_MIME_TYPE
            this.parents = listOf(parentId)
        }
        val folder = drive.files().create(folderMetadata)
            .setFields("id")
            .execute()

        Log.d(TAG, "Created Drive folder '$name' -> ${folder.id}")
        return folder.id
    }
}

data class DriveFolderItem(
    val id: String,
    val name: String
)
