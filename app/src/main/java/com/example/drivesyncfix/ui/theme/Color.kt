package com.example.drivesyncfix.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light palette — Crisp Telemetry M3
val LightPrimary = Color(0xFF1A73E8)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE8F0FE)
val LightOnPrimaryContainer = Color(0xFF174EA6)

val LightSecondary = Color(0xFF0F9D58)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFE6F4EA)
val LightOnSecondaryContainer = Color(0xFF0D652D)

val LightTertiary = Color(0xFFE65100)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFFFF3E0)
val LightOnTertiaryContainer = Color(0xFF7A2A00)

val LightError = Color(0xFFC62828)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFDECEA)
val LightOnErrorContainer = Color(0xFF8C1D18)

val LightBackground = Color(0xFFF6F8FB)
val LightOnBackground = Color(0xFF1B2230)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF1B2230)
val LightSurfaceVariant = Color(0xFFEEF2F7)
val LightOnSurfaceVariant = Color(0xFF576375)
val LightOutline = Color(0xFFDCE3EC)
val LightOutlineVariant = Color(0xFFE6ECF3)

// Dark palette — High-Legibility Telemetry M3
val DarkPrimary = Color(0xFF8AB4F8)
val DarkOnPrimary = Color(0xFF0B1A33)
val DarkPrimaryContainer = Color(0xFF174EA6)
val DarkOnPrimaryContainer = Color(0xFFD2E3FC)

val DarkSecondary = Color(0xFF81C995)
val DarkOnSecondary = Color(0xFF072613)
val DarkSecondaryContainer = Color(0xFF0D652D)
val DarkOnSecondaryContainer = Color(0xFFCEEAD6)

val DarkTertiary = Color(0xFFFFB74D)
val DarkOnTertiary = Color(0xFF3E2100)
val DarkTertiaryContainer = Color(0xFF4A2B00)
val DarkOnTertiaryContainer = Color(0xFFFFE0B2)

val DarkError = Color(0xFFF28B82)
val DarkOnError = Color(0xFF490B0B)
val DarkErrorContainer = Color(0xFF5C1919)
val DarkOnErrorContainer = Color(0xFFFAD2CF)

val DarkBackground = Color(0xFF0E1117)
val DarkOnBackground = Color(0xFFE8EAED)
val DarkSurface = Color(0xFF161B22)
val DarkOnSurface = Color(0xFFE8EAED)
val DarkSurfaceVariant = Color(0xFF21262D)
val DarkOnSurfaceVariant = Color(0xFF9AA4B2)
val DarkOutline = Color(0xFF30363D)
val DarkOutlineVariant = Color(0xFF262C36)

@Immutable
data class SyncTelemetryColors(
    val uploaded: Color,
    val uploadedContainer: Color,
    val skipped: Color,
    val skippedContainer: Color,
    val failed: Color,
    val failedContainer: Color,
    val syncing: Color,
    val syncingContainer: Color,
    val warningBorder: Color
)

val LightTelemetryColors = SyncTelemetryColors(
    uploaded = Color(0xFF2E7D32),
    uploadedContainer = Color(0xFFE8F5E9),
    skipped = Color(0xFFE65100),
    skippedContainer = Color(0xFFFFF3E0),
    failed = Color(0xFFC62828),
    failedContainer = Color(0xFFFDECEA),
    syncing = Color(0xFF1A73E8),
    syncingContainer = Color(0xFFE8F0FE),
    warningBorder = Color(0xFFFFB74D)
)

val DarkTelemetryColors = SyncTelemetryColors(
    uploaded = Color(0xFF81C995),
    uploadedContainer = Color(0xFF12321E),
    skipped = Color(0xFFFFB74D),
    skippedContainer = Color(0xFF3A2408),
    failed = Color(0xFFF28B82),
    failedContainer = Color(0xFF3D1717),
    syncing = Color(0xFF8AB4F8),
    syncingContainer = Color(0xFF15294A),
    warningBorder = Color(0xFFFFB74D)
)

val LocalTelemetryColors = staticCompositionLocalOf { LightTelemetryColors }
