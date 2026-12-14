package com.msksys.slatify.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Battery0Bar
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery6Bar
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SlatifyGreen
import com.msksys.slatify.SlatifyController
import com.msksys.slatify.SlatifyState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlatifyScreen(
    state: SlatifyState,
    onTogglePower: () -> Unit,
    onRetryRoot: () -> Unit,
    onOpenSettings: () -> Unit,
    onSlateRangeChange: (Int, Int) -> Unit,
    onSlateRangeCommit: () -> Unit,
    onCapModeToggle: (Boolean) -> Unit,
    onCapLimitChange: (Int) -> Unit,
    onCapLimitCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }
    var showLimitsSheet by remember { mutableStateOf(false) }

    val statusText = remember(
        state.isPlugged,
        state.isActive,
        state.isSlatePaused,
        state.isCapMode,
        state.capLimit,
        state.batteryStatus,
        state.batteryPercent,
    ) {
        SlatifyController.resolveStatusText(context, state)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (appVersion != null) {
                            val versionLabel = stringResource(R.string.app_version_format, appVersion)
                            val versionDesc = stringResource(R.string.app_version_content_desc, appVersion)
                            Text(
                                text = versionLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .semantics { contentDescription = versionDesc }
                                    .testTag("app_version_label"),
                            )
                        }

                        IconButton(
                            onClick = {
                                onOpenSettings()
                                showLimitsSheet = true
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.settings_content_desc),
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }

                // Root Access Banner
                AnimatedVisibility(
                    visible = state.hasRoot == false,
                    enter = fadeIn(tween(220)) + expandVertically(),
                    exit = fadeOut(tween(180)) + shrinkVertically(),
                ) {
                    RootAccessBanner(
                        isChecking = state.isCheckingRoot,
                        onRetry = onRetryRoot,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }

                // Center Power Logo Toggle + Live Status Row
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MinimalPowerToggleButton(
                        isActive = state.isActive,
                        enabled = state.hasRoot == true && !state.isCheckingRoot,
                        onClick = onTogglePower,
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    BatteryStatusRow(
                        state = state,
                        statusText = statusText,
                    )
                }
            }
        }
    }

    if (showLimitsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLimitsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            ThresholdLimitsSheetContent(
                state = state,
                onSlateRangeChange = onSlateRangeChange,
                onSlateRangeCommit = onSlateRangeCommit,
                onCapModeToggle = onCapModeToggle,
                onCapLimitChange = onCapLimitChange,
                onCapLimitCommit = onCapLimitCommit,
                onDismiss = { showLimitsSheet = false },
            )
        }
    }
}

@Composable
private fun RootAccessBanner(
    isChecking: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (isChecking) {
                    stringResource(R.string.root_checking)
                } else {
                    stringResource(R.string.root_banner_message)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onRetry,
                enabled = !isChecking,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("retry_root_button"),
            ) {
                Text(
                    text = stringResource(R.string.root_retry),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun MinimalPowerToggleButton(
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "powerLogoPressScale",
    )

    val contentColor by animateColorAsState(
        targetValue = when {
            isActive -> SlatifyGreen
            enabled -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(220),
        label = "powerLogoColor",
    )

    val toggleCd = stringResource(
        if (isActive) R.string.power_toggle_cd_on else R.string.power_toggle_cd_off,
    )

    Box(
        modifier = modifier
            .size(160.dp)
            .scale(pressScale)
            .clip(CircleShape)
            .semantics { contentDescription = toggleCd }
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = SlatifyGreen),
                onClick = onClick,
            )
            .testTag("power_toggle_button"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(92.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedContent(
                targetState = isActive,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "powerLabelTransition",
            ) { active ->
                Text(
                    text = stringResource(
                        if (active) R.string.power_toggle_on else R.string.power_toggle_off,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                )
            }
        }
    }
}

@Composable
private fun BatteryStatusRow(
    state: SlatifyState,
    statusText: String,
    modifier: Modifier = Modifier,
) {
    val statusType = remember(
        state.isPlugged,
        state.isActive,
        state.isSlatePaused,
        state.isCapMode,
        state.capLimit,
        state.batteryStatus,
        state.batteryPercent,
    ) {
        SlatifyController.resolveStatusType(state)
    }

    val batteryIcon = remember(state.batteryPercent, statusType) {
        adaptiveBatteryIcon(
            percent = state.batteryPercent,
            statusType = statusType,
        )
    }

    val accentTint = when {
        statusType == SlatifyController.SlatifyStatus.FULL -> SlatifyGreen
        statusType == SlatifyController.SlatifyStatus.BYPASS_ACTIVE -> SlatifyGreen
        statusType == SlatifyController.SlatifyStatus.CHARGING -> SlatifyGreen
        state.isActive && (state.isSlatePaused || state.isCapMode) -> SlatifyGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val badgeText = if (state.isCapMode) {
        stringResource(R.string.cap_mode_badge, state.capLimit)
    } else {
        "${state.minLimit}% – ${state.maxLimit}%"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = batteryIcon,
                contentDescription = null,
                tint = accentTint,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = String.format(
                    Locale.getDefault(),
                    "%d%% • %.1f°C",
                    state.batteryPercent,
                    state.batteryTempCelsius,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyLarge,
                color = accentTint,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            )
        }
    }
}

private fun adaptiveBatteryIcon(
    percent: Int,
    statusType: SlatifyController.SlatifyStatus,
): ImageVector {
    if (statusType == SlatifyController.SlatifyStatus.BYPASS_ACTIVE) {
        return Icons.Rounded.BatterySaver
    }
    if (statusType == SlatifyController.SlatifyStatus.CHARGING) {
        return Icons.Rounded.BatteryChargingFull
    }
    return when {
        percent >= 92 -> Icons.Rounded.BatteryFull
        percent >= 65 -> Icons.Rounded.Battery6Bar
        percent >= 40 -> Icons.Rounded.Battery4Bar
        percent >= 15 -> Icons.Rounded.Battery2Bar
        else -> Icons.Rounded.Battery0Bar
    }
}

@Composable
private fun ThresholdLimitsSheetContent(
    state: SlatifyState,
    onSlateRangeChange: (Int, Int) -> Unit,
    onSlateRangeCommit: () -> Unit,
    onCapModeToggle: (Boolean) -> Unit,
    onCapLimitChange: (Int) -> Unit,
    onCapLimitCommit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val slateEnabled = !state.isCapMode
    val capToggleEnabled = state.isCapModeSupported == true
    val capSliderEnabled = state.isCapMode && capToggleEnabled

    val sliderColors = SliderDefaults.colors(
        thumbColor = SlatifyGreen,
        activeTrackColor = SlatifyGreen,
        inactiveTrackColor = MaterialTheme.colorScheme.outline,
        disabledThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        disabledActiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        disabledInactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 28.dp),
    ) {
        Text(
            text = stringResource(R.string.limits_sheet_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.limits_sheet_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(18.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(18.dp))

        // Section 1: Slate Mode 2-Thumb RangeSlider (20% - 99%)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (slateEnabled) 1f else 0.45f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.slate_mode_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = "${state.minLimit}% – ${state.maxLimit}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.slate_mode_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            RangeSlider(
                value = state.minLimit.toFloat()..state.maxLimit.toFloat(),
                onValueChange = { range ->
                    onSlateRangeChange(
                        range.start.roundToInt(),
                        range.endInclusive.roundToInt(),
                    )
                },
                onValueChangeFinished = onSlateRangeCommit,
                valueRange = SlatifyController.SLIDER_LOW.toFloat()..SlatifyController.SLIDER_HIGH.toFloat(),
                enabled = slateEnabled,
                colors = sliderColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("slate_range_slider"),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(16.dp))

        // Section 2: Cap Mode Toggle + 1-Thumb Target Slider (20% - 99%)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (capToggleEnabled) 1f else 0.6f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.cap_mode_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.cap_mode_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = state.isCapMode,
                onCheckedChange = onCapModeToggle,
                enabled = capToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SlatifyGreen,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.background,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                    disabledCheckedThumbColor = Color.White.copy(alpha = 0.7f),
                    disabledCheckedTrackColor = SlatifyGreen.copy(alpha = 0.4f),
                    disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    disabledUncheckedTrackColor = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                    disabledUncheckedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                ),
                modifier = Modifier.testTag("cap_mode_switch"),
            )
        }

        if (state.isCapModeSupported == false) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.cap_mode_unsupported_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.testTag("cap_mode_unsupported_note"),
            )
        } else if (state.hasRoot == false && state.isCapModeSupported == null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.cap_mode_root_required_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (capSliderEnabled) 1f else 0.45f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.cap_limit_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(
                        text = "${state.capLimit}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Slider(
                value = state.capLimit.toFloat(),
                onValueChange = { onCapLimitChange(it.roundToInt()) },
                onValueChangeFinished = onCapLimitCommit,
                valueRange = SlatifyController.SLIDER_LOW.toFloat()..SlatifyController.SLIDER_HIGH.toFloat(),
                enabled = capSliderEnabled,
                colors = sliderColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cap_limit_slider"),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        FilledTonalButton(
            onClick = onDismiss,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.outline,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("limits_done_button"),
        ) {
            Text(
                text = stringResource(R.string.done_button),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
