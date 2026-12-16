package app.asura.reader.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.ui.theme.statusBadgeColor
import app.asura.reader.util.formatRelativeTime

@Composable
fun SeriesCard(
    summary: SeriesSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, AsuraOutline.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
        ) {
            Cover(
                url = summary.cover,
                modifier = Modifier.fillMaxSize(),
                contentDescription = summary.title,
            )

            // Subtle bottom gradient for readability of overlaid pills
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                        ),
                    ),
            )

            // Top-left: rank badge (if trending) or content type badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (rank != null) {
                    Text(
                        text = "#$rank",
                        modifier = Modifier
                            .background(AsuraPurple, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                } else {
                    TypeBadge(summary.type)
                }
            }

            // Top-right: gold star rating pill
            if (summary.rating > 0.0) {
                RatingPill(
                    rating = summary.rating,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }

            // Bottom-left: status dot + chapter count pill
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (summary.status.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(statusBadgeColor(summary.status), CircleShape),
                    )
                }
                if (summary.chapterCount > 0) {
                    Text(
                        text = "${summary.chapterCount} ch.",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = summary.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val updated = formatRelativeTime(summary.lastChapterAt)
        val subline = when {
            updated.isNotBlank() && summary.status.isNotBlank() ->
                "${summary.status.replaceFirstChar { it.uppercase() }} · $updated"
            updated.isNotBlank() -> updated
            summary.status.isNotBlank() -> summary.status.replaceFirstChar { it.uppercase() }
            else -> ""
        }
        if (subline.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subline,
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
