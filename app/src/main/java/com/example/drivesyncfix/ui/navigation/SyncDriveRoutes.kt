package com.example.drivesyncfix.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object StatusRoute

@Serializable
data object FoldersRoute

@Serializable
data object SyncLogsRoute

@Serializable
data class FolderDetailRoute(
    val pairId: Long,
    val localPath: String,
    val driveFolderId: String
)

@Serializable
data object SettingsRoute
