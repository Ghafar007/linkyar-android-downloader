package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val originalUrl: String,
    val resolvedUrl: String,
    val platform: String,
    val mediaKind: String,
    val mimeType: String,
    val fileName: String,
    val localFilePath: String? = null,
    val contentUri: String? = null,
    val thumbnailUrl: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val statusEnum: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

    val platformEnum: SourcePlatform
        get() = runCatching { SourcePlatform.valueOf(platform) }.getOrDefault(SourcePlatform.DIRECT_LINK)

    val mediaKindEnum: MediaKind
        get() = runCatching { MediaKind.valueOf(mediaKind) }.getOrDefault(MediaKind.OTHER)

    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}
