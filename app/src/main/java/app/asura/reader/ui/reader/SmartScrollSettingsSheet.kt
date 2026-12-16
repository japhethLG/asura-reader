package app.asura.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.reader.ScrollPaceZone
import app.asura.reader.data.reader.SmartScrollConfig
import app.asura.reader.data.reader.SmartTransitionPace
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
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
 * Skip / Art / Light / Read speed multipliers, transition easing, Hold-to-pause, and SFX discounting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartScrollSettingsSheet(
    config: SmartScrollConfig,
    onUpdate: ((SmartScrollConfig) -> SmartScrollConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

internal fun formatMultiplier(value: Float): String {
    val formatted = String.format(Locale.US, "%.2f", value)
        .trimEnd('0')
        .trimEnd('.')
    return "${formatted}x"
}
