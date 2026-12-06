package com.example.drivesyncfix.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drivesyncfix.domain.DriveQuotaState
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.domain.StorageUsageMetrics
import com.example.drivesyncfix.domain.StorageUsageSeverity
import com.example.drivesyncfix.ui.theme.JetBrainsMonoFontFamily
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle

@Composable
fun StorageUsageDonutCard(
    deviceStorage: StorageUsageMetrics,
    driveQuota: DriveQuotaState,
    onRefreshClick: () -> Unit,
    onSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalTelemetryColors.current
    val deviceRingColor = when (deviceStorage.severity) {
        StorageUsageSeverity.CRITICAL -> telemetry.failed
        StorageUsageSeverity.WARNING -> telemetry.skipped
        StorageUsageSeverity.NORMAL -> MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_donut_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DonutLarge,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Storage Usage",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Device internal storage vs. Google Drive quota",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.testTag("refresh_storage_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh storage metrics",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Device storage donut
                StorageDonutColumn(
                    title = "Device",
                    icon = Icons.Rounded.PhoneAndroid,
                    usedFraction = deviceStorage.usedFraction,
                    centerText = if (deviceStorage.safeTotalBytes > 0L) {
                        "${deviceStorage.usedPercent}%"
                    } else {
                        "—"
                    },
                    ringColor = deviceRingColor,
                    primaryStat = if (deviceStorage.safeTotalBytes > 0L) {
                        "${FormatUtils.formatFileSize(deviceStorage.safeUsedBytes)} / ${FormatUtils.formatFileSize(deviceStorage.safeTotalBytes)}"
                    } else {
                        "Unavailable"
                    },
                    secondaryStat = if (deviceStorage.safeTotalBytes > 0L) {
                        "${FormatUtils.formatFileSize(deviceStorage.freeBytes)} free"
                    } else {
                        "Storage stats blocked"
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("device_storage_donut")
                )

                // Google Drive quota donut
                when (driveQuota) {
                    is DriveQuotaState.Loaded -> {
                        val metrics = driveQuota.metrics
                        val driveColor = if (driveQuota.isUnlimited) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            when (metrics.severity) {
                                StorageUsageSeverity.CRITICAL -> telemetry.failed
                                StorageUsageSeverity.WARNING -> telemetry.skipped
                                StorageUsageSeverity.NORMAL -> MaterialTheme.colorScheme.secondary
                            }
                        }
                        StorageDonutColumn(
                            title = "Google Drive",
                            icon = Icons.Rounded.Cloud,
                            usedFraction = if (driveQuota.isUnlimited) 0.18f else metrics.usedFraction,
                            centerText = if (driveQuota.isUnlimited) "∞" else "${metrics.usedPercent}%",
                            ringColor = driveColor,
                            primaryStat = if (driveQuota.isUnlimited) {
                                "${FormatUtils.formatFileSize(metrics.safeUsedBytes)} used"
                            } else {
                                "${FormatUtils.formatFileSize(metrics.safeUsedBytes)} / ${FormatUtils.formatFileSize(metrics.safeTotalBytes)}"
                            },
                            secondaryStat = if (driveQuota.isUnlimited) {
                                "Unlimited quota"
                            } else {
                                "${FormatUtils.formatFileSize(metrics.freeBytes)} free"
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drive_storage_donut")
                        )
                    }

                    DriveQuotaState.Loading -> {
                        StorageDonutStatusColumn(
                            title = "Google Drive",
                            icon = Icons.Rounded.Cloud,
                            statusLabel = "Fetching quota…",
                            isLoading = true,
                            actionLabel = null,
                            onActionClick = null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drive_storage_loading")
                        )
                    }

                    DriveQuotaState.SignedOut -> {
                        StorageDonutStatusColumn(
                            title = "Google Drive",
                            icon = Icons.Rounded.Cloud,
                            statusLabel = "Sign in to read quota",
                            isLoading = false,
                            actionLabel = "Sign In",
                            onActionClick = onSignInClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drive_storage_signed_out")
                        )
                    }

                    is DriveQuotaState.Error -> {
                        StorageDonutStatusColumn(
                            title = "Google Drive",
                            icon = Icons.Rounded.Cloud,
                            statusLabel = driveQuota.message,
                            isLoading = false,
                            actionLabel = "Retry",
                            onActionClick = onRefreshClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("drive_storage_error")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageDonutColumn(
    title: String,
    icon: ImageVector,
    usedFraction: Float,
    centerText: String,
    ringColor: Color,
    primaryStat: String,
    secondaryStat: String,
    modifier: Modifier = Modifier
) {
    val animatedFraction by animateFloatAsState(
        targetValue = usedFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donut_sweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier.size(100.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    val diameter = size.minDimension - strokePx
                    val topLeft = Offset(
                        x = (size.width - diameter) / 2f,
                        y = (size.height - diameter) / 2f
                    )
                    val arcSize = Size(diameter, diameter)

                    // Background track ring
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Active usage arc
                    val sweep = (animatedFraction * 360f).coerceIn(0f, 360f)
                    if (sweep > 0.5f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = centerText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = primaryStat,
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryStat,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StorageDonutStatusColumn(
    title: String,
    icon: ImageVector,
    statusLabel: String,
    isLoading: Boolean,
    actionLabel: String?,
    onActionClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier.size(100.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    val diameter = size.minDimension - strokePx
                    val topLeft = Offset(
                        x = (size.width - diameter) / 2f,
                        y = (size.height - diameter) / 2f
                    )
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp
                    )
                } else {
                    Text(
                        text = "—",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (actionLabel != null && onActionClick != null) {
                TextButton(
                    onClick = onActionClick,
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("drive_storage_action_button")
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
