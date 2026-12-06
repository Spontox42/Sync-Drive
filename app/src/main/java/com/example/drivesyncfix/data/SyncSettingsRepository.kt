package com.example.drivesyncfix.data

import android.content.Context
import android.content.SharedPreferences
import com.example.drivesyncfix.FileScanner
import com.example.drivesyncfix.domain.SyncMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode")
}

data class SyncSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultSyncMode: SyncMode = SyncMode.TWO_WAY,
    val pauseOnTwoWayConflict: Boolean = true,
    val periodicEnabled: Boolean = false,
    val periodicIntervalHours: Int = 24,
    val periodicWifiOnly: Boolean = false,
    val periodicRequiresCharging: Boolean = false,
    val periodicRequiresBatteryNotLow: Boolean = false,
    val parallelUploads: Int = DEFAULT_PARALLEL_UPLOADS,
    val customExcludedDirs: Set<String> = emptySet(),
    val customExcludedExtensions: Set<String> = emptySet()
) {
    companion object {
        const val MIN_PARALLEL_UPLOADS = 1
        const val MAX_PARALLEL_UPLOADS = 6
        const val DEFAULT_PARALLEL_UPLOADS = 4
    }
}

/**
 * Persists and observes all SyncDrive user preferences (theme, periodic sync constraints,
 * concurrency level, conflict handling, and custom FileScanner exclusion rules).
 */
class SyncSettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val legacyPeriodicPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(LEGACY_PERIODIC_PREFS, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<SyncSettings> = _settings.asStateFlow()

    fun currentSettings(): SyncSettings = loadSettings().also { _settings.value = it }

    fun effectiveExcludedDirs(current: SyncSettings = _settings.value): Set<String> =
        FileScanner.DEFAULT_EXCLUDED_DIRS + current.customExcludedDirs

    fun effectiveExcludedExtensions(current: SyncSettings = _settings.value): Set<String> =
        FileScanner.DEFAULT_EXCLUDED_EXTENSIONS + current.customExcludedExtensions

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        updateState { it.copy(themeMode = mode) }
    }

    fun setDefaultSyncMode(mode: SyncMode) {
        prefs.edit().putString(KEY_DEFAULT_SYNC_MODE, mode.name).apply()
        updateState { it.copy(defaultSyncMode = mode) }
    }

    fun setPauseOnTwoWayConflict(pause: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_ON_CONFLICT, pause).apply()
        updateState { it.copy(pauseOnTwoWayConflict = pause) }
    }

    fun setPeriodicEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PERIODIC_ENABLED, enabled).apply()
        updateState { it.copy(periodicEnabled = enabled) }
    }

    fun setPeriodicIntervalHours(hours: Int) {
        val safeHours = hours.coerceIn(1, 24)
        prefs.edit().putInt(KEY_PERIODIC_INTERVAL, safeHours).apply()
        updateState { it.copy(periodicIntervalHours = safeHours) }
    }

    fun setPeriodicWifiOnly(wifiOnly: Boolean) {
        prefs.edit().putBoolean(KEY_PERIODIC_WIFI_ONLY, wifiOnly).apply()
        updateState { it.copy(periodicWifiOnly = wifiOnly) }
    }

    fun setPeriodicRequiresCharging(requiresCharging: Boolean) {
        prefs.edit().putBoolean(KEY_PERIODIC_CHARGING, requiresCharging).apply()
        updateState { it.copy(periodicRequiresCharging = requiresCharging) }
    }

    fun setPeriodicRequiresBatteryNotLow(requiresBatteryNotLow: Boolean) {
        prefs.edit().putBoolean(KEY_PERIODIC_BATTERY_NOT_LOW, requiresBatteryNotLow).apply()
        updateState { it.copy(periodicRequiresBatteryNotLow = requiresBatteryNotLow) }
    }

    fun setParallelUploads(count: Int) {
        val clamped = count.coerceIn(
            SyncSettings.MIN_PARALLEL_UPLOADS,
            SyncSettings.MAX_PARALLEL_UPLOADS
        )
        prefs.edit().putInt(KEY_PARALLEL_UPLOADS, clamped).apply()
        updateState { it.copy(parallelUploads = clamped) }
    }

    fun addCustomExcludedDir(rawDir: String): Boolean {
        val normalized = normalizeExcludedDir(rawDir) ?: return false
        val updated = (_settings.value.customExcludedDirs + normalized).toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_EXCLUDED_DIRS, updated).apply()
        updateState { it.copy(customExcludedDirs = updated) }
        return true
    }

    fun removeCustomExcludedDir(dir: String) {
        val updated = (_settings.value.customExcludedDirs - dir).toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_EXCLUDED_DIRS, updated).apply()
        updateState { it.copy(customExcludedDirs = updated) }
    }

    fun addCustomExcludedExtension(rawExt: String): Boolean {
        val normalized = normalizeExcludedExtension(rawExt) ?: return false
        val updated = (_settings.value.customExcludedExtensions + normalized).toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_EXCLUDED_EXTS, updated).apply()
        updateState { it.copy(customExcludedExtensions = updated) }
        return true
    }

    fun removeCustomExcludedExtension(ext: String) {
        val updated = (_settings.value.customExcludedExtensions - ext).toSet()
        prefs.edit().putStringSet(KEY_CUSTOM_EXCLUDED_EXTS, updated).apply()
        updateState { it.copy(customExcludedExtensions = updated) }
    }

    fun resetCustomExclusions() {
        prefs.edit()
            .remove(KEY_CUSTOM_EXCLUDED_DIRS)
            .remove(KEY_CUSTOM_EXCLUDED_EXTS)
            .apply()
        updateState {
            it.copy(
                customExcludedDirs = emptySet(),
                customExcludedExtensions = emptySet()
            )
        }
    }

    private fun updateState(transform: (SyncSettings) -> SyncSettings) {
        _settings.value = transform(_settings.value)
    }

    private fun loadSettings(): SyncSettings {
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM

        val defaultModeName = prefs.getString(KEY_DEFAULT_SYNC_MODE, SyncMode.TWO_WAY.name)
        val defaultSyncMode = SyncMode.entries.firstOrNull { it.name == defaultModeName } ?: SyncMode.TWO_WAY

        val pauseOnConflict = prefs.getBoolean(KEY_PAUSE_ON_CONFLICT, true)

        val periodicEnabled = if (prefs.contains(KEY_PERIODIC_ENABLED)) {
            prefs.getBoolean(KEY_PERIODIC_ENABLED, false)
        } else {
            legacyPeriodicPrefs.getBoolean("periodic_enabled", false)
        }
        val periodicInterval = if (prefs.contains(KEY_PERIODIC_INTERVAL)) {
            prefs.getInt(KEY_PERIODIC_INTERVAL, 24)
        } else {
            legacyPeriodicPrefs.getInt("periodic_interval_hours", 24)
        }
        val periodicWifiOnly = if (prefs.contains(KEY_PERIODIC_WIFI_ONLY)) {
            prefs.getBoolean(KEY_PERIODIC_WIFI_ONLY, false)
        } else {
            legacyPeriodicPrefs.getBoolean("periodic_wifi_only", false)
        }

        val parallelUploads = prefs.getInt(
            KEY_PARALLEL_UPLOADS,
            SyncSettings.DEFAULT_PARALLEL_UPLOADS
        ).coerceIn(SyncSettings.MIN_PARALLEL_UPLOADS, SyncSettings.MAX_PARALLEL_UPLOADS)

        val customDirs = prefs.getStringSet(KEY_CUSTOM_EXCLUDED_DIRS, emptySet())
            ?.toSet()
            ?: emptySet()
        val customExts = prefs.getStringSet(KEY_CUSTOM_EXCLUDED_EXTS, emptySet())
            ?.toSet()
            ?: emptySet()

        return SyncSettings(
            themeMode = themeMode,
            defaultSyncMode = defaultSyncMode,
            pauseOnTwoWayConflict = pauseOnConflict,
            periodicEnabled = periodicEnabled,
            periodicIntervalHours = periodicInterval,
            periodicWifiOnly = periodicWifiOnly,
            periodicRequiresCharging = prefs.getBoolean(KEY_PERIODIC_CHARGING, false),
            periodicRequiresBatteryNotLow = prefs.getBoolean(KEY_PERIODIC_BATTERY_NOT_LOW, false),
            parallelUploads = parallelUploads,
            customExcludedDirs = customDirs,
            customExcludedExtensions = customExts
        )
    }

    companion object {
        private const val PREFS_NAME = "syncdrive_settings_prefs"
        private const val LEGACY_PERIODIC_PREFS = "syncdrive_periodic_prefs"

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DEFAULT_SYNC_MODE = "default_sync_mode"
        private const val KEY_PAUSE_ON_CONFLICT = "pause_on_two_way_conflict"
        private const val KEY_PERIODIC_ENABLED = "periodic_enabled"
        private const val KEY_PERIODIC_INTERVAL = "periodic_interval_hours"
        private const val KEY_PERIODIC_WIFI_ONLY = "periodic_wifi_only"
        private const val KEY_PERIODIC_CHARGING = "periodic_requires_charging"
        private const val KEY_PERIODIC_BATTERY_NOT_LOW = "periodic_requires_battery_not_low"
        private const val KEY_PARALLEL_UPLOADS = "parallel_uploads"
        private const val KEY_CUSTOM_EXCLUDED_DIRS = "custom_excluded_dirs"
        private const val KEY_CUSTOM_EXCLUDED_EXTS = "custom_excluded_extensions"

        fun normalizeExcludedDir(raw: String): String? {
            val cleaned = raw.trim().trim('/').trim('\\').trim()
            return cleaned.ifEmpty { null }
        }

        fun normalizeExcludedExtension(raw: String): String? {
            val cleaned = raw.trim().trimStart('.').lowercase()
            return cleaned.ifEmpty { null }
        }
    }
}
