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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.statusBadgeColor

/**
 * Series grid card matching BrowseFilters on asurascans.com:
 * 3:4 cover with top-left type badge & top-right rating pill, crisp title, and a pill row
 * showing `Ch. N` (`bg-white/10`) + colored status pill.
 */
@Composable
fun SeriesCard(
    summary: SeriesSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, AsuraOutline.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
        ) {
            Cover(
                url = summary.cover,
                modifier = Modifier.fillMaxSize(),
                contentDescription = summary.title,
            )

            if (summary.type.isNotBlank()) {
                TypeBadge(
                    type = summary.type,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }

            if (summary.rating > 0.0) {
                RatingPill(
                    rating = summary.rating,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = summary.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(5.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (summary.chapterCount > 0) {
                Text(
                    text = "Ch. ${summary.chapterCount}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    maxLines = 1,
                )
            }
            if (summary.status.isNotBlank()) {
                val color = statusBadgeColor(summary.status)
                Text(
                    text = summary.status.replaceFirstChar { it.uppercase() },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    modifier = Modifier
                        .background(color.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Horizontal trending card matching TrendingSection on asurascans.com:
 * 2:3 poster cover, bold title, and 5-star gold rating row underneath.
 */
@Composable
fun TrendingSeriesCard(
    summary: SeriesSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            Cover(
                url = summary.cover,
                modifier = Modifier.fillMaxSize(),
                contentDescription = summary.title,
            )
            if (summary.type.isNotBlank()) {
                TypeBadge(
                    type = summary.type,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp),
                )
            }
            if (summary.rating > 0.0) {
                RatingPill(
                    rating = summary.rating,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = summary.title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        if (summary.rating > 0.0) {
            Spacer(Modifier.height(3.dp))
            RatingStars(summary.rating)
        }
    }
}
