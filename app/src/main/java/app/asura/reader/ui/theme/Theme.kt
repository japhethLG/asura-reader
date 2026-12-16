package app.asura.reader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Exact palette from asurascans.com global.css & Astro components
val AsuraPurple = Color(0xFF913FE2)       // --asura-primary
val AsuraPurpleLight = Color(0xFFA855F7)  // --asura-primary-light
val AsuraPurpleDark = Color(0xFF7C3AED)   // --asura-primary-dark
val AsuraAccent = Color(0xFFC4B5FD)       // --asura-accent
val AsuraBg = Color(0xFF13111A)           // --asura-bg
val AsuraSection = Color(0xFF1D1B22)      // TrendingSection / LatestUpdates / PopularSidebar
val AsuraSurface = Color(0xFF1C1924)      // ChapterList / Series cards / Reader panels
val AsuraCard = Color(0xFF22202B)         // --asura-container elevated
val AsuraSurfaceHigh = Color(0xFF2B2738)  // inputs / chips / pressed
val AsuraOutline = Color(0xFF312F40)      // --asura-container-border
val AsuraBrowseGradStart = Color(0xFF1A0E28)
val AsuraBrowseGradEnd = Color(0xFF2A1046)
val AsuraText = Color(0xFFFFFFFF)         // --asura-text
val AsuraTextMuted = Color(0xFFCCCCCC)    // --asura-text-muted
val AsuraTextSubtle = Color(0xFF999999)   // --asura-text-subtle

// Exact Series stats text gradients from asurascans.com
val StatGoldStart = Color(0xFFFFDA6E)
val StatGoldEnd = Color(0xFFFFC414)
val StatGreenStart = Color(0xFF48C855)
val StatGreenEnd = Color(0xFFC6FFAB)
val StatBlueStart = Color(0xFF4857FF)
val StatBlueEnd = Color(0xFF707CFE)

// Content type pills
val AsuraManhwa = Color(0xFFA12E24)
val AsuraManhua = Color(0xFF009688)
val AsuraManga = Color(0xFF1565C0)

// Status & semantic badges
val AsuraOngoing = Color(0xFF1976D2)
val AsuraCompleted = Color(0xFF4CAF50)
val AsuraHiatus = Color(0xFFFF9800)
val AsuraDropped = Color(0xFFF44336)
val AsuraGold = Color(0xFFFACC15)

fun typeBadgeColor(type: String): Color = when (type.lowercase()) {
    "manhwa" -> AsuraManhwa
    "manhua" -> AsuraManhua
    "manga", "mangatoon" -> AsuraManga
    else -> AsuraPurpleDark
}

fun statusBadgeColor(status: String): Color = when (status.lowercase()) {
    "ongoing" -> AsuraOngoing
    "completed" -> AsuraCompleted
    "hiatus" -> AsuraHiatus
    "dropped", "axed" -> AsuraDropped
    else -> AsuraTextSubtle
}

private val DarkColors = darkColorScheme(
    primary = AsuraPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1B5C),
    onPrimaryContainer = Color(0xFFE9D8FF),
    secondary = AsuraPurpleLight,
    onSecondary = Color(0xFF1A1024),
    secondaryContainer = Color(0xFF2C2140),
    onSecondaryContainer = AsuraAccent,
    background = AsuraBg,
    onBackground = AsuraText,
    surface = AsuraSurface,
    onSurface = AsuraText,
    surfaceVariant = AsuraSurfaceHigh,
    onSurfaceVariant = AsuraTextMuted,
    outline = AsuraOutline,
    outlineVariant = Color(0xFF272434),
    error = AsuraDropped,
    onError = Color.White,
)

@Composable
fun AsuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
