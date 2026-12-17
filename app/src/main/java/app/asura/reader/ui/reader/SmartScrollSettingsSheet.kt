package app.asura.reader.ui.reader

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.asura.reader.data.reader.EyePacingStrength
import app.asura.reader.data.reader.GazeAttentionController
import app.asura.reader.data.reader.GazeAttentionStatus
import app.asura.reader.data.reader.GazeEngine
import app.asura.reader.data.reader.GazeScanRate
import app.asura.reader.data.reader.ScrollPaceZone
import app.asura.reader.data.reader.SmartScrollConfig
import app.asura.reader.data.reader.SmartTransitionPace
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Dedicated modal sheet for per-state Smart Auto-Scroll tuning:
 * Skip / Art / Light / Read multipliers, Focus Zone top/bottom borders, transition easing,
 * on-device ML Kit Gaze Pause (with dark-room & low-battery guards), Hold-to-pause, and SFX discounting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartScrollSettingsSheet(
    config: SmartScrollConfig,
    gazeStatus: GazeAttentionStatus = GazeAttentionStatus.Off,
    onUpdate: ((SmartScrollConfig) -> SmartScrollConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasFrontCamera = remember(context) { GazeAttentionController.hasFrontCamera(context) }
    var hasCameraPermission by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraDeniedHint by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        cameraDeniedHint = !granted
        if (granted) {
            onUpdate { it.copy(gazePauseEnabled = true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AsuraSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = AsuraAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Smart Scroll States",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Text(
                    text = "Reset",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AsuraAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AsuraSurfaceHigh)
                        .clickable { onUpdate { SmartScrollConfig() } }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Text(
                text = "Multipliers apply on top of your base auto-scroll speed (and scale page dwell time in Paged mode).",
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
            )

            SmartStateSliderRow(
                zone = ScrollPaceZone.Skip,
                subtitle = "Blank & fade gutters (webtoon)",
                tint = AsuraAccent,
                value = config.skipMultiplier,
                range = 1.0f..4.0f,
                onChange = { v -> onUpdate { it.copy(skipMultiplier = snapStep(v)) } },
            )
            SmartStateSliderRow(
                zone = ScrollPaceZone.Art,
                subtitle = "Artwork & action panels",
                tint = Color.White.copy(alpha = 0.9f),
                value = config.artMultiplier,
                range = 0.5f..2.5f,
                onChange = { v -> onUpdate { it.copy(artMultiplier = snapStep(v)) } },
            )
            SmartStateSliderRow(
                zone = ScrollPaceZone.Light,
                subtitle = "Short speech bubbles",
                tint = AsuraAccent,
                value = config.lightMultiplier,
                range = 0.4f..1.5f,
                onChange = { v -> onUpdate { it.copy(lightMultiplier = snapStep(v)) } },
            )
            SmartStateSliderRow(
                zone = ScrollPaceZone.Read,
                subtitle = "Dense dialogue panels",
                tint = AsuraGold,
                value = config.readMultiplier,
                range = 0.15f..1.0f,
                onChange = { v -> onUpdate { it.copy(readMultiplier = snapStep(v)) } },
            )

            HorizontalDivider(color = AsuraOutline)

            // Focus Zone Borders (Webtoon vertical reading window)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val activePct = ((1f - config.focusTopInset - config.focusBottomInset) * 100f)
                    .roundToInt()
                    .coerceIn(20, 100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reading Focus Zone",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Text(
                        text = "$activePct% active",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AsuraAccent,
                    )
                }
                Text(
                    text = "Shrink the top and bottom borders so speed only slows while text is inside your reading zone (Skip & Art share this window so blank space skips cleanly).",
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextSubtle,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FocusZoneMiniPreview(
                        topInset = config.focusTopInset,
                        bottomInset = config.focusBottomInset,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LabeledPercentSlider(
                            label = "Top border",
                            fraction = config.focusTopInset,
                            range = 0f..0.45f,
                            onChange = { nextTop ->
                                val snapped = snapPercent(nextTop)
                                onUpdate { cur ->
                                    val maxBottom = (0.80f - snapped).coerceIn(0f, 0.45f)
                                    cur.copy(
                                        focusTopInset = snapped,
                                        focusBottomInset = cur.focusBottomInset.coerceAtMost(maxBottom),
                                    )
                                }
                            },
                        )
                        LabeledPercentSlider(
                            label = "Bottom border",
                            fraction = config.focusBottomInset,
                            range = 0f..0.45f,
                            onChange = { nextBottom ->
                                val snapped = snapPercent(nextBottom)
                                onUpdate { cur ->
                                    val maxTop = (0.80f - snapped).coerceIn(0f, 0.45f)
                                    cur.copy(
                                        focusBottomInset = snapped,
                                        focusTopInset = cur.focusTopInset.coerceAtMost(maxTop),
                                    )
                                }
                            },
                        )
                    }
                }
                SmartSwitchRow(
                    title = "Show focus zone guide lines",
                    subtitle = "Display subtle top & bottom lines while Smart Scroll runs",
                    checked = config.showFocusGuide,
                    onCheckedChange = { v -> onUpdate { it.copy(showFocusGuide = v) } },
                )
            }

            HorizontalDivider(color = AsuraOutline)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Transition Easing",
                    style = MaterialTheme.typography.labelMedium,
                    color = AsuraTextMuted,
                )
                AsuraSegmentedTabs(
                    options = SmartTransitionPace.entries.map { it to it.label },
                    selected = config.transition,
                    onSelect = { pace -> onUpdate { it.copy(transition = pace) } },
                )
                Text(
                    text = when (config.transition) {
                        SmartTransitionPace.Snappy -> "Brakes rapidly on dialogue and speeds up right after."
                        SmartTransitionPace.Balanced -> "Brakes quickly for dialogue, glides smoothly back up."
                        SmartTransitionPace.Gentle -> "Very gradual speed shifts for minimal visual change."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextSubtle,
                )
            }

            HorizontalDivider(color = AsuraOutline)

            // Gaze / Attention Pause (On-device ML Kit Face Detection)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            tint = AsuraAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Gaze Pause (On-Device)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                    if (config.gazePauseEnabled) {
                        val (chipText, chipColor) = when {
                            !hasFrontCamera -> "No front camera" to AsuraHiatus
                            !hasCameraPermission -> "Camera needed" to AsuraHiatus
                            gazeStatus == GazeAttentionStatus.LowBattery -> "Low battery off" to AsuraHiatus
                            gazeStatus == GazeAttentionStatus.DarkFallback -> "Dark room" to AsuraGold
                            gazeStatus == GazeAttentionStatus.Away -> "Away" to AsuraGold
                            gazeStatus == GazeAttentionStatus.Attentive -> "Active" to AsuraAccent
                            else -> "Ready" to AsuraTextMuted
                        }
                        Text(
                            text = chipText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = chipColor,
                        )
                    }
                }

                SmartSwitchRow(
                    title = "Pause when looking away",
                    subtitle = "Uses front camera offline only while auto-scroll is playing; never saves images",
                    checked = config.gazePauseEnabled && hasCameraPermission && hasFrontCamera,
                    onCheckedChange = { enable ->
                        if (!enable) {
                            cameraDeniedHint = false
                            onUpdate { it.copy(gazePauseEnabled = false) }
                        } else if (!hasFrontCamera) {
                            cameraDeniedHint = true
                        } else if (hasCameraPermission) {
                            onUpdate { it.copy(gazePauseEnabled = true) }
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                )

                if (cameraDeniedHint) {
                    Text(
                        text = if (!hasFrontCamera) {
                            "No front camera was detected on this device."
                        } else {
                            "Camera permission is required for Gaze Pause. Grant it when prompted or in Android app settings."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraHiatus,
                    )
                }

                if (config.gazePauseEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Detection Engine",
                            style = MaterialTheme.typography.labelMedium,
                            color = AsuraTextMuted,
                        )
                        AsuraSegmentedTabs(
                            options = GazeEngine.entries.map { it to it.label },
                            selected = config.gazeEngine,
                            onSelect = { engine -> onUpdate { it.copy(gazeEngine = engine) } },
                        )
                        Text(
                            text = when (config.gazeEngine) {
                                GazeEngine.MlKit -> "Fast & lightest battery — tracks head turn and closed eyes."
                                GazeEngine.MediaPipe -> "478-landmark iris & blendshapes — also detects eyeball glances even if your head stays still."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraTextSubtle,
                        )
                    }
                    if (config.gazeEngine == GazeEngine.MediaPipe) {
                        LabeledValueSlider(
                            label = "Eye gaze tolerance",
                            valueLabel = "${(config.gazeEyeThreshold * 100f).roundToInt()}%",
                            subtitle = "Lower pauses on smaller sideways/upward eye glances; higher allows wider screen scanning",
                            value = config.gazeEyeThreshold,
                            range = 0.35f..0.80f,
                            onChange = { v ->
                                val snapped = snapStep(v).coerceIn(0.35f, 0.80f)
                                onUpdate { it.copy(gazeEyeThreshold = snapped) }
                            },
                        )
                    }
                    LabeledValueSlider(
                        label = "Away pause delay",
                        valueLabel = String.format(Locale.US, "%.1fs", config.gazeAwayDelayMs / 1000f),
                        subtitle = "Wait before pausing so normal blinks don't interrupt scrolling",
                        value = config.gazeAwayDelayMs.toFloat(),
                        range = 400f..2500f,
                        onChange = { v ->
                            val snapped = ((v / 100f).roundToInt() * 100).coerceIn(400, 2500)
                            onUpdate { it.copy(gazeAwayDelayMs = snapped) }
                        },
                    )
                    LabeledValueSlider(
                        label = "Head angle tolerance",
                        valueLabel = "${config.gazeAngleThresholdDeg}°",
                        subtitle = "Higher values allow more head tilt before entering Away state",
                        value = config.gazeAngleThresholdDeg.toFloat(),
                        range = 15f..40f,
                        onChange = { v ->
                            val snapped = v.roundToInt().coerceIn(15, 40)
                            onUpdate { it.copy(gazeAngleThresholdDeg = snapped) }
                        },
                    )
                    SmartSwitchRow(
                        title = "Pause when eyes closed",
                        subtitle = "Also pause if both eyes stay closed longer than the away delay",
                        checked = config.gazePauseEyesClosed,
                        onCheckedChange = { v -> onUpdate { it.copy(gazePauseEyesClosed = v) } },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Camera Scan Rate",
                            style = MaterialTheme.typography.labelMedium,
                            color = AsuraTextMuted,
                        )
                        AsuraSegmentedTabs(
                            options = GazeScanRate.entries.map { it to it.label },
                            selected = config.gazeScanRate,
                            onSelect = { rate -> onUpdate { it.copy(gazeScanRate = rate) } },
                        )
                        Text(
                            text = when (config.gazeScanRate) {
                                GazeScanRate.Fast -> "4 checks/sec — fastest reaction, slightly more battery."
                                GazeScanRate.Balanced -> "2.5 checks/sec — smooth response with modest battery draw."
                                GazeScanRate.Eco -> "1.4 checks/sec — lightest power usage for long sessions."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraTextSubtle,
                        )
                    }
                    SmartSwitchRow(
                        title = "Eye-height paced scroll",
                        subtitle = "Slows when eyes read near the top and speeds up near the bottom (uses MediaPipe)",
                        checked = config.eyeHeightPacingEnabled,
                        onCheckedChange = { enable ->
                            onUpdate { cur ->
                                cur.copy(
                                    eyeHeightPacingEnabled = enable,
                                    gazeEngine = if (enable) GazeEngine.MediaPipe else cur.gazeEngine,
                                )
                            }
                        },
                    )
                    if (config.eyeHeightPacingEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Eye-Pacing Strength",
                                style = MaterialTheme.typography.labelMedium,
                                color = AsuraTextMuted,
                            )
                            AsuraSegmentedTabs(
                                options = EyePacingStrength.entries.map { it to it.label },
                                selected = config.eyePacingStrength,
                                onSelect = { s -> onUpdate { it.copy(eyePacingStrength = s) } },
                            )
                            LabeledValueSlider(
                                label = "Eye-height sensitivity",
                                valueLabel = "${(config.eyePacingSensitivity * 100f).roundToInt()}%",
                                subtitle = "Higher reacts to smaller up/down eye shifts inside the screen; neutral auto-calibrates on resume",
                                value = config.eyePacingSensitivity,
                                range = 0.5f..2.0f,
                                onChange = { v ->
                                    val snapped = ((v * 10f).roundToInt() / 10f).coerceIn(0.5f, 2.0f)
                                    onUpdate { it.copy(eyePacingSensitivity = snapped) }
                                },
                            )
                        }
                    }
                    SmartSwitchRow(
                        title = "Micro-rewind on gaze resume",
                        subtitle = "Gently nudge back ~12% after looking away for 2.5s+ so you keep your place",
                        checked = config.gazeMicroRewindEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(gazeMicroRewindEnabled = v) } },
                    )
                    SmartSwitchRow(
                        title = "Sleep-drift protection",
                        subtitle = "Stops scrolling, drops a rewind bookmark & lets screen sleep if you doze off",
                        checked = config.sleepDriftEnabled,
                        onCheckedChange = { v -> onUpdate { it.copy(sleepDriftEnabled = v) } },
                    )
                    if (config.sleepDriftEnabled) {
                        LabeledValueSlider(
                            label = "Doze-off timeout",
                            valueLabel = "${config.sleepDriftSeconds}s",
                            subtitle = "Eyes closed/away + phone motionless duration before stopping",
                            value = config.sleepDriftSeconds.toFloat(),
                            range = 10f..60f,
                            onChange = { v ->
                                val snapped = ((v / 5f).roundToInt() * 5).coerceIn(10, 60)
                                onUpdate { it.copy(sleepDriftSeconds = snapped) }
                            },
                        )
                    }
                    SmartSwitchRow(
                        title = "Dark room fallback",
                        subtitle = "Keep scrolling when the room is too dark for the front camera to see your face",
                        checked = config.gazeDarkRoomFallback,
                        onCheckedChange = { v -> onUpdate { it.copy(gazeDarkRoomFallback = v) } },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "Low-Battery Camera Shutoff",
                            style = MaterialTheme.typography.labelMedium,
                            color = AsuraTextMuted,
                        )
                        val batteryOptions = listOf(
                            0 to "Off",
                            15 to "15%",
                            20 to "20%",
                            30 to "30%",
                        )
                        val selectedBattery = batteryOptions
                            .minByOrNull { kotlin.math.abs(it.first - config.gazeLowBatteryPercent) }
                            ?.first ?: 20
                        AsuraSegmentedTabs(
                            options = batteryOptions,
                            selected = selectedBattery,
                            onSelect = { pct -> onUpdate { it.copy(gazeLowBatteryPercent = pct) } },
                        )
                        Text(
                            text = if (config.gazeLowBatteryPercent <= 0) {
                                "Gaze camera stays active regardless of battery level."
                            } else {
                                "Automatically turns off the front camera at or below ${config.gazeLowBatteryPercent}% battery while unplugged."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraTextSubtle,
                        )
                    }
                }
            }

            HorizontalDivider(color = AsuraOutline)

            SmartSwitchRow(
                title = "Hold screen to pause",
                subtitle = "Press and hold anywhere on the page to enter Hold state",
                checked = config.holdToPause,
                onCheckedChange = { v -> onUpdate { it.copy(holdToPause = v) } },
            )
            SmartSwitchRow(
                title = "Discount SFX lettering",
                subtitle = "Treat giant/vertical sound effects as artwork instead of dialogue",
                checked = config.discountSfx,
                onCheckedChange = { v -> onUpdate { it.copy(discountSfx = v) } },
            )

            Text(
                text = "Tip: Tap the status chip on the floating bar anytime to switch between Smart and Fixed speed.",
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
            )
        }
    }
}

@Composable
private fun FocusZoneMiniPreview(
    topInset: Float,
    bottomInset: Float,
) {
    val topWeight = topInset.coerceIn(0f, 0.45f)
    val bottomWeight = bottomInset.coerceIn(0f, 0.45f)
    val activeWeight = (1f - topWeight - bottomWeight).coerceAtLeast(0.15f)
    val frameShape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .width(54.dp)
            .height(94.dp)
            .clip(frameShape)
            .background(AsuraSurfaceHigh)
            .border(1.dp, AsuraOutline, frameShape),
    ) {
        if (topWeight > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(topWeight)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(activeWeight)
                .background(AsuraPurple.copy(alpha = 0.28f))
                .border(1.dp, AsuraAccent.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Zone",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = AsuraAccent,
            )
        }
        if (bottomWeight > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(bottomWeight)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
        }
    }
}

@Composable
private fun LabeledPercentSlider(
    label: String,
    fraction: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AsuraTextMuted)
            Text(
                text = "${(fraction * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = AsuraAccent,
            )
        }
        Slider(
            value = fraction.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = AsuraPurple,
                activeTrackColor = AsuraPurple,
                inactiveTrackColor = AsuraOutline,
            ),
        )
    }
}

@Composable
private fun LabeledValueSlider(
    label: String,
    valueLabel: String,
    subtitle: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = AsuraAccent,
            )
        }
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AsuraTextSubtle)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(32.dp),
            colors = SliderDefaults.colors(
                thumbColor = AsuraPurple,
                activeTrackColor = AsuraPurple,
                inactiveTrackColor = AsuraOutline,
            ),
        )
    }
}

@Composable
private fun SmartStateSliderRow(
    zone: ScrollPaceZone,
    subtitle: String,
    tint: Color,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val pillShape = RoundedCornerShape(12.dp)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(AsuraPurple.copy(alpha = 0.22f))
                        .border(1.dp, tint.copy(alpha = 0.55f), pillShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = zone.label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextMuted,
                    maxLines = 1,
                )
            }
            Text(
                text = formatMultiplier(value),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(34.dp),
            colors = SliderDefaults.colors(
                thumbColor = AsuraPurple,
                activeTrackColor = AsuraPurple,
                inactiveTrackColor = AsuraOutline,
            ),
        )
    }
}

@Composable
private fun SmartSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AsuraTextSubtle)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AsuraPurple,
            ),
        )
    }
}

private fun snapStep(value: Float): Float = (value * 20f).roundToInt() / 20f

private fun snapPercent(value: Float): Float = (value * 100f).roundToInt() / 100f

internal fun formatMultiplier(value: Float): String {
    val formatted = String.format(Locale.US, "%.2f", value)
        .trimEnd('0')
        .trimEnd('.')
    return "${formatted}x"
}
