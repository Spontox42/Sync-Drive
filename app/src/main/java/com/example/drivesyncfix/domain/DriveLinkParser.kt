package com.example.drivesyncfix.domain

/**
 * Pure parser for extracting Google Drive folder IDs from full Drive URLs,
 * share links, query-parameter links, or raw folder IDs.
 */
object DriveLinkParser {

    private val FOLDER_PATH_REGEX = Regex(".*/folders/([a-zA-Z0-9_-]+).*")
    private val QUERY_ID_REGEX = Regex(".*[?&]id=([a-zA-Z0-9_-]+).*")
    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_-]+$")

    fun extractDriveFolderId(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""

        FOLDER_PATH_REGEX.find(trimmed)?.let { match ->
            return match.groupValues[1]
        }

        QUERY_ID_REGEX.find(trimmed)?.let { match ->
            return match.groupValues[1]
        }

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val withoutQuery = trimmed
                .substringBefore("?")
                .substringBefore("#")
                .trimEnd('/')
            val lastSegment = withoutQuery.substringAfterLast("/")
            if (lastSegment.isNotEmpty() &&
                !lastSegment.equals("folders", ignoreCase = true) &&
                !lastSegment.equals("drive", ignoreCase = true) &&
                !lastSegment.contains(".")
            ) {
                return lastSegment
            }
            return ""
        }

        return trimmed
            .substringBefore("?")
            .substringBefore("#")
            .trim()
    }

    fun isValidDriveFolderId(folderId: String): Boolean {
        val candidate = folderId.trim()
        return candidate.isNotEmpty() && VALID_ID_REGEX.matches(candidate)
    }
}
