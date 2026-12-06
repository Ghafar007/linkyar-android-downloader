package com.example.data

import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class LinkResolver(
    private val client: OkHttpClient = defaultOkHttpClient()
) {
    companion object {
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        fun extractFirstUrl(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null

            val urlPattern = Pattern.compile(
                "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
                Pattern.CASE_INSENSITIVE
            )
            val matcher = urlPattern.matcher(trimmed)
            if (matcher.find()) {
                return matcher.group(1)?.trimEnd('.', ',', ')', ']', '"', '\'')
            }

            if (!trimmed.contains(" ") && trimmed.contains(".")) {
                val candidate = "https://$trimmed"
                if (candidate.toHttpUrlOrNull() != null) return candidate
            }
            return null
        }

        fun detectPlatform(url: String): SourcePlatform {
            val host = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
            return when {
                host.contains("youtube.com") || host == "youtu.be" || host.endsWith(".youtu.be") ->
                    SourcePlatform.YOUTUBE
                host.contains("instagram.com") || host == "instagr.am" ->
                    SourcePlatform.INSTAGRAM
                else -> SourcePlatform.DIRECT_LINK
            }
        }
    }

    suspend fun inspect(rawInput: String): Result<LinkInspectionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = extractFirstUrl(rawInput)
                ?: throw IllegalArgumentException("لینک وارد شده معتبر نیست. لطفاً یک نشانی http یا https وارد کنید.")

            val parsedUrl = normalizedUrl.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("فرمت آدرس اینترنتی صحیح نیست.")

            when (detectPlatform(normalizedUrl)) {
                SourcePlatform.YOUTUBE -> inspectYouTube(parsedUrl)
                SourcePlatform.INSTAGRAM -> inspectInstagram(parsedUrl)
                else -> inspectGeneralUrl(parsedUrl)
            }
        }
    }

    private fun inspectYouTube(url: HttpUrl): LinkInspectionResult {
        val videoId = extractYouTubeId(url)
        val canonicalUrl = if (videoId != null) {
            "https://www.youtube.com/watch?v=$videoId"
        } else {
            url.toString()
        }

        var title = "ویدیوی یوتیوب"
        var author = "YouTube"
        var thumbnailUrl: String? = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

        val oembedUrl = "https://www.youtube.com/oembed?url=${java.net.URLEncoder.encode(canonicalUrl, "UTF-8")}&format=json"
        runCatching {
            val req = Request.Builder()
                .url(oembedUrl)
                .header("User-Agent", MOBILE_USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        title = json.optString("title").takeIf { it.isNotBlank() } ?: title
                        author = json.optString("author_name").takeIf { it.isNotBlank() } ?: author
                        thumbnailUrl = json.optString("thumbnail_url").takeIf { it.isNotBlank() } ?: thumbnailUrl
                    }
                }
            }
        }

        val options = mutableListOf<MediaOption>()
        if (!thumbnailUrl.isNullOrBlank()) {
            val thumbMeta = probeMediaHeaders(thumbnailUrl!!)
            val thumbSize = thumbMeta?.second ?: -1L
            options += MediaOption(
                label = "تصویر کاور ویدیو (JPG)",
                url = thumbnailUrl!!,
                mimeType = "image/jpeg",
                mediaKind = MediaKind.IMAGE,
                fileName = sanitizeFileName("${title}_cover.jpg"),
                contentLengthBytes = thumbSize
            )
        }

        return LinkInspectionResult(
            originalUrl = url.toString(),
            resolvedDownloadUrl = options.firstOrNull()?.url,
            platform = SourcePlatform.YOUTUBE,
            mediaKind = MediaKind.VIDEO,
            title = title,
            authorOrDomain = author,
            thumbnailUrl = thumbnailUrl,
            fileName = options.firstOrNull()?.fileName ?: sanitizeFileName("$title.jpg"),
            mimeType = options.firstOrNull()?.mimeType ?: "video/mp4",
            contentLengthBytes = options.firstOrNull()?.contentLengthBytes ?: -1L,
            isDownloadable = options.isNotEmpty(),
            unavailableReason = "جریان‌های ویدیو و صوت یوتیوب به دلیل رمزنگاری و قوانین سرویس یوتیوب مستقیماً قابل دریافت نیستند؛ در صورت نیاز می‌توانید کاور باکیفیت ویدیو را دانلود یا صفحه را در مرورگر باز کنید.",
            mediaOptions = options
        )
    }

    private fun inspectInstagram(url: HttpUrl): LinkInspectionResult {
        val shortcode = extractInstagramShortcode(url)
        val candidatesToFetch = buildList {
            if (shortcode != null) {
                add("https://www.instagram.com/reel/$shortcode/embed/captioned/")
                add("https://www.instagram.com/p/$shortcode/embed/captioned/")
            }
            add(url.toString())
        }

        var title = "پست یا ریلز اینستاگرام"
        var thumbnailUrl: String? = null
        val foundVideos = linkedSetOf<String>()
        val foundImages = linkedSetOf<String>()

        for (target in candidatesToFetch) {
            val html = fetchHtmlSnippet(target) ?: continue
            extractMetaTag(html, "og:title")?.let { if (it.isNotBlank()) title = decodeHtmlEntities(it) }
            extractTitleTag(html)?.let {
                if (title == "پست یا ریلز اینستاگرام" && !it.contains("Login", ignoreCase = true)) {
                    title = decodeHtmlEntities(it)
                }
            }
            extractMetaTag(html, "og:image")?.let { cleanMediaUrl(it)?.let(foundImages::add) }
            extractMetaTag(html, "og:video:secure_url")?.let { cleanMediaUrl(it)?.let(foundVideos::add) }
            extractMetaTag(html, "og:video")?.let { cleanMediaUrl(it)?.let(foundVideos::add) }

            extractJsonFieldUrls(html, "video_url").forEach { foundVideos.add(it) }
            extractJsonFieldUrls(html, "display_url").forEach { foundImages.add(it) }
            extractHtmlMediaTags(html, target.toHttpUrlOrNull() ?: url).forEach { (isVideo, mediaUrl) ->
                if (isVideo) foundVideos.add(mediaUrl) else foundImages.add(mediaUrl)
            }

            if (thumbnailUrl == null) {
                thumbnailUrl = foundImages.firstOrNull()
            }
            if (foundVideos.isNotEmpty()) break
        }

        val mediaOptions = mutableListOf<MediaOption>()
        foundVideos.forEachIndexed { idx, videoUrl ->
            val probe = probeMediaHeaders(videoUrl)
            val mime = probe?.first ?: "video/mp4"
            val size = probe?.second ?: -1L
            val label = if (idx == 0) "ویدیو / ریلز (MP4)" else "ویدیو جایگزین ${idx + 1}"
            mediaOptions += MediaOption(
                label = label,
                url = videoUrl,
                mimeType = mime,
                mediaKind = MediaKind.VIDEO,
                fileName = sanitizeFileName("${title}_${idx + 1}.mp4"),
                contentLengthBytes = size
            )
        }
        foundImages.take(2).forEachIndexed { idx, imageUrl ->
            val probe = probeMediaHeaders(imageUrl)
            val mime = probe?.first ?: "image/jpeg"
            val size = probe?.second ?: -1L
            val ext = extensionForMime(mime, "jpg")
            mediaOptions += MediaOption(
                label = if (idx == 0) "تصویر / کاور پست" else "تصویر ${idx + 1}",
                url = imageUrl,
                mimeType = mime,
                mediaKind = MediaKind.IMAGE,
                fileName = sanitizeFileName("${title}_img_${idx + 1}.$ext"),
                contentLengthBytes = size
            )
        }

        val primary = mediaOptions.firstOrNull()
        val isDownloadable = primary != null
        val reason = if (!isDownloadable) {
            "این پست خصوصی است یا اینستاگرام دسترسی مستقیم بدون ورود به حساب را مسدود کرده است. می‌توانید صفحه را در مرورگر باز کنید."
        } else null

        return LinkInspectionResult(
            originalUrl = url.toString(),
            resolvedDownloadUrl = primary?.url,
            platform = SourcePlatform.INSTAGRAM,
            mediaKind = primary?.mediaKind ?: MediaKind.VIDEO,
            title = title,
            authorOrDomain = "Instagram",
            thumbnailUrl = thumbnailUrl ?: foundImages.firstOrNull(),
            fileName = primary?.fileName ?: sanitizeFileName("instagram_media.mp4"),
            mimeType = primary?.mimeType ?: "video/mp4",
            contentLengthBytes = primary?.contentLengthBytes ?: -1L,
            isDownloadable = isDownloadable,
            unavailableReason = reason,
            mediaOptions = mediaOptions
        )
    }

    private fun inspectGeneralUrl(url: HttpUrl): LinkInspectionResult {
        val headRequest = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", MOBILE_USER_AGENT)
            .build()

        var response: Response? = null
        try {
            response = client.newCall(headRequest).execute()
            if (response.code in listOf(403, 405, 501)) {
                response.close()
                response = client.newCall(
                    Request.Builder()
                        .url(url)
                        .get()
                        .header("User-Agent", MOBILE_USER_AGENT)
                        .build()
                ).execute()
            }
        } catch (_: Exception) {
            response?.close()
            response = client.newCall(
                Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", MOBILE_USER_AGENT)
                    .build()
            ).execute()
        }

        response.use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("سرور خطای HTTP ${resp.code} برگرداند.")
            }

            val finalUrl = resp.request.url
            val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val contentDisposition = resp.header("Content-Disposition").orEmpty()
            val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L

            val isHtml = contentType.contains("text/html") || contentType.contains("application/xhtml")
            val isAttachment = contentDisposition.contains("attachment", ignoreCase = true)

            if (!isHtml || isAttachment) {
                val resolvedMime = contentType.ifBlank { guessMimeFromUrl(finalUrl.toString()) }
                val kind = mediaKindFromMime(resolvedMime, finalUrl.toString())
                val fileName = deriveFileName(finalUrl, contentDisposition, resolvedMime)
                val option = MediaOption(
                    label = "${kind.labelFa} (${extensionForMime(resolvedMime, "bin").uppercase()})",
                    url = finalUrl.toString(),
                    mimeType = resolvedMime,
                    mediaKind = kind,
                    fileName = fileName,
                    contentLengthBytes = contentLength
                )
                return LinkInspectionResult(
                    originalUrl = url.toString(),
                    resolvedDownloadUrl = finalUrl.toString(),
                    platform = SourcePlatform.DIRECT_LINK,
                    mediaKind = kind,
                    title = fileName,
                    authorOrDomain = finalUrl.host,
                    thumbnailUrl = if (kind == MediaKind.IMAGE) finalUrl.toString() else null,
                    fileName = fileName,
                    mimeType = resolvedMime,
                    contentLengthBytes = contentLength,
                    isDownloadable = true,
                    mediaOptions = listOf(option)
                )
            }

            // HTML webpage: inspect embedded video/audio/image tags
            val html = if (resp.request.method == "GET") {
                readLimitedBody(resp)
            } else {
                fetchHtmlSnippet(finalUrl.toString()).orEmpty()
            }

            val pageTitle = extractMetaTag(html, "og:title")
                ?: extractTitleTag(html)
                ?: finalUrl.host
            val cleanTitle = decodeHtmlEntities(pageTitle).ifBlank { finalUrl.host }
            val thumb = extractMetaTag(html, "og:image")?.let { resolveAgainst(finalUrl, cleanMediaUrl(it)) }

            val videoCandidates = linkedSetOf<String>()
            val audioCandidates = linkedSetOf<String>()
            val imageCandidates = linkedSetOf<String>()

            extractMetaTag(html, "og:video:secure_url")?.let { resolveAgainst(finalUrl, cleanMediaUrl(it))?.let(videoCandidates::add) }
            extractMetaTag(html, "og:video")?.let { resolveAgainst(finalUrl, cleanMediaUrl(it))?.let(videoCandidates::add) }
            extractMetaTag(html, "twitter:player:stream")?.let { resolveAgainst(finalUrl, cleanMediaUrl(it))?.let(videoCandidates::add) }
            extractMetaTag(html, "og:audio")?.let { resolveAgainst(finalUrl, cleanMediaUrl(it))?.let(audioCandidates::add) }
            extractJsonFieldUrls(html, "contentUrl").forEach { resolved ->
                resolveAgainst(finalUrl, resolved)?.let {
                    if (it.contains(".mp3", true) || it.contains(".m4a", true)) audioCandidates.add(it)
                    else videoCandidates.add(it)
                }
            }
            extractHtmlMediaTags(html, finalUrl).forEach { (isVideo, mediaUrl) ->
                if (isVideo) videoCandidates.add(mediaUrl) else imageCandidates.add(mediaUrl)
            }
            if (thumb != null) imageCandidates.add(thumb)

            val options = mutableListOf<MediaOption>()
            videoCandidates.take(4).forEachIndexed { idx, vUrl ->
                val probe = probeMediaHeaders(vUrl)
                val mime = probe?.first?.takeIf { !it.contains("html") } ?: "video/mp4"
                val size = probe?.second ?: -1L
                val ext = extensionForMime(mime, "mp4")
                options += MediaOption(
                    label = if (idx == 0) "ویدیوی صفحه (${ext.uppercase()})" else "ویدیو ${idx + 1}",
                    url = vUrl,
                    mimeType = mime,
                    mediaKind = MediaKind.VIDEO,
                    fileName = sanitizeFileName("${cleanTitle}_${idx + 1}.$ext"),
                    contentLengthBytes = size
                )
            }
            audioCandidates.take(2).forEachIndexed { idx, aUrl ->
                val probe = probeMediaHeaders(aUrl)
                val mime = probe?.first?.takeIf { !it.contains("html") } ?: "audio/mpeg"
                val size = probe?.second ?: -1L
                val ext = extensionForMime(mime, "mp3")
                options += MediaOption(
                    label = "فایل صوتی (${ext.uppercase()})",
                    url = aUrl,
                    mimeType = mime,
                    mediaKind = MediaKind.AUDIO,
                    fileName = sanitizeFileName("${cleanTitle}_audio_${idx + 1}.$ext"),
                    contentLengthBytes = size
                )
            }
            imageCandidates.take(2).forEachIndexed { idx, iUrl ->
                val probe = probeMediaHeaders(iUrl)
                val mime = probe?.first?.takeIf { !it.contains("html") } ?: "image/jpeg"
                val size = probe?.second ?: -1L
                val ext = extensionForMime(mime, "jpg")
                options += MediaOption(
                    label = if (idx == 0) "تصویر کاور صفحه" else "تصویر ${idx + 1}",
                    url = iUrl,
                    mimeType = mime,
                    mediaKind = MediaKind.IMAGE,
                    fileName = sanitizeFileName("${cleanTitle}_image_${idx + 1}.$ext"),
                    contentLengthBytes = size
                )
            }

            val primary = options.firstOrNull()
            return LinkInspectionResult(
                originalUrl = url.toString(),
                resolvedDownloadUrl = primary?.url,
                platform = SourcePlatform.WEB_MEDIA,
                mediaKind = primary?.mediaKind ?: MediaKind.OTHER,
                title = cleanTitle,
                authorOrDomain = finalUrl.host,
                thumbnailUrl = thumb ?: imageCandidates.firstOrNull(),
                fileName = primary?.fileName ?: sanitizeFileName("$cleanTitle.mp4"),
                mimeType = primary?.mimeType ?: "application/octet-stream",
                contentLengthBytes = primary?.contentLengthBytes ?: -1L,
                isDownloadable = primary != null,
                unavailableReason = if (primary == null) {
                    "در این صفحه وب فایل ویدیو یا رسانه مستقیمی برای دانلود یافت نشد. لینک مستقیم فایل (مانند mp4 یا pdf) را وارد کنید."
                } else null,
                mediaOptions = options
            )
        }
    }

    private fun fetchHtmlSnippet(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9,fa;q=0.8")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            readLimitedBody(resp)
        }
    }.getOrNull()

    private fun readLimitedBody(resp: Response, maxBytes: Long = 450_000L): String {
        val source = resp.body?.source() ?: return ""
        source.request(maxBytes)
        val bytesToRead = minOf(source.buffer.size, maxBytes)
        return source.buffer.clone().readByteString(bytesToRead).utf8()
    }

    private fun probeMediaHeaders(url: String): Pair<String, Long>? = runCatching {
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", MOBILE_USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            mime to len
        }
    }.getOrNull()

    private fun extractYouTubeId(url: HttpUrl): String? {
        val host = url.host.lowercase()
        if (host == "youtu.be" || host.endsWith(".youtu.be")) {
            return url.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        }
        url.queryParameter("v")?.takeIf { it.isNotBlank() }?.let { return it }
        val segments = url.pathSegments
        for (marker in listOf("shorts", "embed", "live", "v")) {
            val idx = segments.indexOf(marker)
            if (idx >= 0 && idx + 1 < segments.size) {
                return segments[idx + 1].takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun extractInstagramShortcode(url: HttpUrl): String? {
        val segments = url.pathSegments.filter { it.isNotBlank() }
        for (i in segments.indices) {
            if (segments[i] in listOf("reel", "reels", "p", "tv") && i + 1 < segments.size) {
                return segments[i + 1]
            }
        }
        return null
    }

    private fun extractMetaTag(html: String, propertyOrName: String): String? {
        val escaped = Regex.escape(propertyOrName)
        val p1 = Regex(
            """<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        p1.find(html)?.groupValues?.getOrNull(1)?.let { return it }

        val p2 = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""",
            RegexOption.IGNORE_CASE
        )
        return p2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractTitleTag(html: String): String? {
        val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractJsonFieldUrls(html: String, field: String): List<String> {
        val escaped = Regex.escape(field)
        val regex = Regex(""""$escaped"\s*:\s*"(https?:[^"]+)"""")
        return regex.findAll(html)
            .mapNotNull { cleanMediaUrl(it.groupValues[1]) }
            .distinct()
            .toList()
    }

    private fun extractHtmlMediaTags(html: String, baseUrl: HttpUrl): List<Pair<Boolean, String>> {
        val results = mutableListOf<Pair<Boolean, String>>()
        val videoRegex = Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        videoRegex.findAll(html).forEach { match ->
            val raw = cleanMediaUrl(match.groupValues[1])
            val resolved = resolveAgainst(baseUrl, raw)
            if (resolved != null && !resolved.startsWith("blob:", true)) {
                results += (true to resolved)
            }
        }
        return results
    }

    private fun cleanMediaUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val unescaped = decodeHtmlEntities(raw)
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
            .replace("\\/", "/")
            .trim()
        return unescaped.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("/") }
    }

    private fun resolveAgainst(baseUrl: HttpUrl, candidate: String?): String? {
        if (candidate.isNullOrBlank()) return null
        return baseUrl.resolve(candidate)?.toString()
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x2F;", "/")
            .trim()
    }

    private fun deriveFileName(url: HttpUrl, contentDisposition: String, mimeType: String): String {
        val utf8Name = Regex("""filename\*=UTF-8''([^;]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.getOrNull(1)
        if (!utf8Name.isNullOrBlank()) {
            return sanitizeFileName(runCatching { URLDecoder.decode(utf8Name, "UTF-8") }.getOrDefault(utf8Name))
        }

        val stdName = Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.getOrNull(1)
        if (!stdName.isNullOrBlank()) {
            return sanitizeFileName(stdName)
        }

        val lastSegment = url.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() && it != "/" }
        val base = lastSegment ?: "download_${System.currentTimeMillis()}"
        val ext = extensionForMime(mimeType, "")
        return if (base.contains('.') || ext.isBlank()) {
            sanitizeFileName(base)
        } else {
            sanitizeFileName("$base.$ext")
        }
    }

    private fun guessMimeFromUrl(url: String): String {
        val ext = MimeTypeMap.getFileExtensionFromUrl(url).lowercase()
        if (ext.isNotBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    private fun extensionForMime(mimeType: String, fallback: String): String {
        val clean = mimeType.substringBefore(';').trim().lowercase()
        return when (clean) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(clean) ?: fallback
        }
    }

    private fun mediaKindFromMime(mimeType: String, url: String): MediaKind {
        val lower = mimeType.lowercase()
        return when {
            lower.startsWith("video/") -> MediaKind.VIDEO
            lower.startsWith("audio/") -> MediaKind.AUDIO
            lower.startsWith("image/") -> MediaKind.IMAGE
            lower.contains("pdf") || lower.contains("word") || lower.contains("text/") -> MediaKind.DOCUMENT
            url.endsWith(".mp4", true) || url.endsWith(".mkv", true) || url.endsWith(".mov", true) -> MediaKind.VIDEO
            url.endsWith(".mp3", true) || url.endsWith(".m4a", true) || url.endsWith(".wav", true) -> MediaKind.AUDIO
            url.endsWith(".jpg", true) || url.endsWith(".jpeg", true) || url.endsWith(".png", true) -> MediaKind.IMAGE
            else -> MediaKind.OTHER
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim()
        return if (cleaned.length > 100) {
            val ext = cleaned.substringAfterLast('.', "")
            if (ext.isNotBlank() && ext.length <= 6) {
                cleaned.take(90) + "." + ext
            } else {
                cleaned.take(96)
            }
        } else {
            cleaned.ifBlank { "file_${System.currentTimeMillis()}" }
        }
    }
}
