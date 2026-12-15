package app.asura.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AsuraPurple = Color(0xFF913FE2)
val AsuraPurpleLight = Color(0xFFB27BF0)
val AsuraBg = Color(0xFF0E0C13)
val AsuraSurface = Color(0xFF171420)
val AsuraSurfaceHigh = Color(0xFF221D2E)
val AsuraOutline = Color(0xFF3B3448)

private val DarkColors = darkColorScheme(
    primary = AsuraPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1B5C),
    onPrimaryContainer = Color(0xFFE9D8FF),
    secondary = AsuraPurpleLight,
    onSecondary = Color(0xFF1A1024),
    secondaryContainer = Color(0xFF2C2140),
    onSecondaryContainer = Color(0xFFDCC9F5),
    background = AsuraBg,
    onBackground = Color(0xFFEDE9F2),
    surface = AsuraSurface,
    onSurface = Color(0xFFEDE9F2),
    surfaceVariant = AsuraSurfaceHigh,
    onSurfaceVariant = Color(0xFFB9B2C6),
    outline = AsuraOutline,
    outlineVariant = Color(0xFF2A2436),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0A0A),
)

@Composable
fun AsuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
