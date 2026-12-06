package com.example.drivesyncfix

import android.app.Application
import com.example.drivesyncfix.data.SyncRepository
import com.example.drivesyncfix.data.SyncSettingsRepository

class SyncDriveApp : Application() {

    val database: SyncDatabase by lazy { SyncDatabase.getInstance(this) }
    val syncRepository: SyncRepository by lazy { SyncRepository(database) }
    val settingsRepository: SyncSettingsRepository by lazy { SyncSettingsRepository(this) }
}
