package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.MediaKind
import com.example.data.SourcePlatform
import com.example.ui.theme.DirectEmerald
import com.example.ui.theme.InstagramMagenta
import com.example.ui.theme.WebMediaGold
import com.example.ui.theme.YouTubeRed

fun platformAccentColor(platform: SourcePlatform): Color = when (platform) {
    SourcePlatform.YOUTUBE -> YouTubeRed
    SourcePlatform.INSTAGRAM -> InstagramMagenta
    SourcePlatform.WEB_MEDIA -> WebMediaGold
    SourcePlatform.DIRECT_LINK -> DirectEmerald
}

fun platformIcon(platform: SourcePlatform): ImageVector = when (platform) {
    SourcePlatform.YOUTUBE -> Icons.Rounded.PlayCircle
    SourcePlatform.INSTAGRAM -> Icons.Rounded.VideoLibrary
    SourcePlatform.WEB_MEDIA -> Icons.Rounded.Language
    SourcePlatform.DIRECT_LINK -> Icons.Rounded.Link
}

fun mediaKindIcon(kind: MediaKind): ImageVector = when (kind) {
    MediaKind.VIDEO -> Icons.Rounded.Movie
    MediaKind.AUDIO -> Icons.Rounded.AudioFile
    MediaKind.IMAGE -> Icons.Rounded.Image
    MediaKind.DOCUMENT -> Icons.Rounded.Description
    MediaKind.OTHER -> Icons.Rounded.InsertDriveFile
}

@Composable
fun PlatformBadge(
    platform: SourcePlatform,
    modifier: Modifier = Modifier
) {
    val accent = platformAccentColor(platform)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = platformIcon(platform),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = platform.labelFa,
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
    }
}
