package app.asura.reader.ui.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.reader.AmbilightIntensity
import app.asura.reader.data.reader.PanelAmbilightMath
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle

/**
 * Modular, non-interactive OLED edge-glow overlay for Panel Ambilight.
 * Smoothly crossfades to the dominant accent color of the panel currently in view.
 */
@Composable
fun PanelAmbilightOverlay(
    targetArgb: Int,
    intensity: AmbilightIntensity,
) {
    if (intensity == AmbilightIntensity.Off) return
    val targetColor = if (targetArgb == PanelAmbilightMath.NEUTRAL_DARK_ARGB) {
        Color.Transparent
    } else {
        Color(targetArgb).copy(alpha = intensity.edgeAlpha)
    }
    val animatedEdge by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 650),
        label = "panel-ambilight",
    )
    if (animatedEdge.alpha <= 0.004f) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val sideEdge = animatedEdge.copy(alpha = animatedEdge.alpha * 0.85f)
        val topBand = h * 0.14f
        val bottomBand = h * 0.14f
        val sideBand = w * 0.10f

        // Soft top ambient glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(animatedEdge, Color.Transparent),
                startY = 0f,
                endY = topBand,
            ),
            topLeft = Offset.Zero,
            size = Size(w, topBand),
        )
        // Soft bottom ambient glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, animatedEdge),
                startY = h - bottomBand,
                endY = h,
            ),
            topLeft = Offset(0f, h - bottomBand),
            size = Size(w, bottomBand),
        )
        // Soft left edge glow
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(sideEdge, Color.Transparent),
                startX = 0f,
                endX = sideBand,
            ),
            topLeft = Offset.Zero,
            size = Size(sideBand, h),
        )
        // Soft right edge glow
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, sideEdge),
                startX = w - sideBand,
                endX = w,
            ),
            topLeft = Offset(w - sideBand, 0f),
            size = Size(sideBand, h),
        )
    }
}

/**
 * Modular banner displayed when Sleep-Drift Protection paused scrolling because you dozed off,
 * offering one-tap rewind back to the last attentive scroll position.
 */
@Composable
fun SleepDriftBanner(
    onRewind: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AsuraSurface.copy(alpha = 0.96f))
            .border(1.dp, AsuraPurple.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Bedtime,
                contentDescription = null,
                tint = AsuraAccent,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Paused — looks like you dozed off",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "Auto-scroll stopped & screen wake lock released to save battery.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextMuted,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDismiss) {
                Text("Stay here", fontSize = 12.sp, color = AsuraTextSubtle)
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onRewind,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Rewind to last spot", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
