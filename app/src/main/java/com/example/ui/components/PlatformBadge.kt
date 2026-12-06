package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.MediaKind
import com.example.data.SourcePlatform
import com.example.ui.theme.TealPrimaryDark
import com.example.ui.theme.TealPrimaryLight
import com.example.ui.theme.WarmDarkChip
import com.example.ui.theme.WarmDarkChipText
import com.example.ui.theme.WarmLightChip
import com.example.ui.theme.WarmLightChipText

fun platformAccentColor(platform: SourcePlatform, isLight: Boolean = true): Color = when (platform) {
    SourcePlatform.DIRECT_LINK, SourcePlatform.INSTAGRAM, SourcePlatform.YOUTUBE, SourcePlatform.WEB_MEDIA ->
        if (isLight) TealPrimaryLight else TealPrimaryDark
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
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val containerColor = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        if (isLight) WarmLightChip else WarmDarkChip
    }
    val contentColor = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        if (isLight) WarmLightChipText else WarmDarkChipText
    }
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.outline
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = platformIcon(platform),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = platform.labelFa,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}
