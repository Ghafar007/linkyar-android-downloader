package com.example.data

enum class SourcePlatform(val labelFa: String) {
    YOUTUBE("یوتیوب"),
    INSTAGRAM("اینستاگرام"),
    WEB_MEDIA("رسانه وب"),
    DIRECT_LINK("لینک مستقیم")
}

enum class MediaKind(val labelFa: String) {
    VIDEO("ویدیو"),
    AUDIO("صوت"),
    IMAGE("تصویر"),
    DOCUMENT("سند"),
    OTHER("فایل")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class MediaOption(
    val label: String,
    val url: String,
    val mimeType: String,
    val mediaKind: MediaKind,
    val fileName: String,
    val contentLengthBytes: Long = -1L
)

data class LinkInspectionResult(
    val originalUrl: String,
    val resolvedDownloadUrl: String?,
    val platform: SourcePlatform,
    val mediaKind: MediaKind,
    val title: String,
    val authorOrDomain: String,
    val thumbnailUrl: String?,
    val fileName: String,
    val mimeType: String,
    val contentLengthBytes: Long,
    val isDownloadable: Boolean,
    val unavailableReason: String? = null,
    val mediaOptions: List<MediaOption> = emptyList()
)
