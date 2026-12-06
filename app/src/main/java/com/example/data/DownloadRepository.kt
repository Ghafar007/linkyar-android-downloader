package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
    private val linkResolver: LinkResolver = LinkResolver()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val downloadClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val allDownloads: Flow<List<DownloadEntity>> = dao.observeAllDownloads()

    suspend fun inspectLink(rawInput: String): Result<LinkInspectionResult> =
        linkResolver.inspect(rawInput)

    suspend fun enqueueDownload(
        inspection: LinkInspectionResult,
        selectedOption: MediaOption
    ): Long {
        val entity = DownloadEntity(
            title = inspection.title.ifBlank { selectedOption.fileName },
            originalUrl = inspection.originalUrl,
            resolvedUrl = selectedOption.url,
            platform = inspection.platform.name,
            mediaKind = selectedOption.mediaKind.name,
            mimeType = selectedOption.mimeType,
            fileName = uniqueFileName(selectedOption.fileName),
            thumbnailUrl = inspection.thumbnailUrl,
            totalBytes = selectedOption.contentLengthBytes,
            status = DownloadStatus.QUEUED.name
        )
        val id = dao.insert(entity)
        launchDownloadJob(id)
        return id
    }

    suspend fun retryDownload(id: Long) {
        val existing = dao.getById(id) ?: return
        activeJobs[id]?.cancel()
        dao.updateProgress(
            id = id,
            downloadedBytes = 0L,
            totalBytes = existing.totalBytes,
            speedBytesPerSec = 0L,
            status = DownloadStatus.QUEUED.name
        )
        launchDownloadJob(id)
    }

    fun cancelDownload(id: Long) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            dao.markEndedWithError(
                id = id,
                status = DownloadStatus.CANCELLED.name,
                errorMessage = "دانلود توسط کاربر لغو شد"
            )
        }
    }

    suspend fun deleteDownload(entity: DownloadEntity) {
        activeJobs.remove(entity.id)?.cancel()
        entity.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteById(entity.id)
    }

    suspend fun clearFinished() {
        dao.clearFinished()
    }

    private fun launchDownloadJob(id: Long) {
        val job = scope.launch {
            val item = dao.getById(id) ?: return@launch
            val tempDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "LinkYar").apply {
                if (!exists()) mkdirs()
            }
            val targetFile = File(tempDir, item.fileName)

            try {
                dao.updateProgress(
                    id = id,
                    downloadedBytes = 0L,
                    totalBytes = item.totalBytes,
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.DOWNLOADING.name
                )

                val request = Request.Builder()
                    .url(item.resolvedUrl)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    )
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("خطای سرور هنگام دریافت فایل (HTTP ${response.code})")
                    }

                    val body = response.body
                        ?: throw IllegalStateException("پاسخ سرور خالی است.")

                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: item.totalBytes
                    var downloadedBytes = 0L
                    var lastReportTime = System.currentTimeMillis()
                    var bytesSinceLastReport = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read
                                bytesSinceLastReport += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastReportTime
                                if (elapsed >= 250L) {
                                    val speed = (bytesSinceLastReport * 1000L) / elapsed.coerceAtLeast(1L)
                                    dao.updateProgress(
                                        id = id,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = speed,
                                        status = DownloadStatus.DOWNLOADING.name
                                    )
                                    lastReportTime = now
                                    bytesSinceLastReport = 0L
                                }
                            }
                        }
                    }

                    if (!isActive) {
                        targetFile.delete()
                        throw CancellationException("Cancelled")
                    }

                    val exportedUri = exportToSharedStorage(
                        sourceFile = targetFile,
                        fileName = item.fileName,
                        mimeType = item.mimeType,
                        mediaKind = item.mediaKindEnum
                    )

                    val finalTotal = if (totalBytes > 0L) totalBytes else downloadedBytes
                    dao.markCompleted(
                        id = id,
                        status = DownloadStatus.COMPLETED.name,
                        localFilePath = targetFile.absolutePath,
                        contentUri = exportedUri?.toString(),
                        downloadedBytes = downloadedBytes,
                        totalBytes = finalTotal,
                        completedAt = System.currentTimeMillis()
                    )
                }
            } catch (_: CancellationException) {
                targetFile.delete()
                dao.markEndedWithError(
                    id = id,
                    status = DownloadStatus.CANCELLED.name,
                    errorMessage = "دانلود لغو شد"
                )
            } catch (e: Exception) {
                targetFile.delete()
                dao.markEndedWithError(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    errorMessage = e.message ?: "خطا در دانلود فایل"
                )
            } finally {
                activeJobs.remove(id)
            }
        }
        activeJobs[id] = job
    }

    private fun exportToSharedStorage(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        mediaKind: MediaKind
    ): Uri? {
        if (!sourceFile.exists()) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val (collection, relativePath) = when (mediaKind) {
                    MediaKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/LinkYar"
                    MediaKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/LinkYar"
                    MediaKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/LinkYar"
                    else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/LinkYar"
                }

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(collection, values) ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val publicDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "LinkYar"
                ).apply { if (!exists()) mkdirs() }
                val destFile = File(publicDir, fileName)
                sourceFile.inputStream().use { input ->
                    FileOutputStream(destFile).use { out -> input.copyTo(out) }
                }
                MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sourceFile)
            }
        }.getOrNull()
    }

    fun getOpenableUri(entity: DownloadEntity): Uri? {
        entity.contentUri?.let { uriStr ->
            runCatching { return Uri.parse(uriStr) }
        }
        val path = entity.localFilePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun createViewIntent(entity: DownloadEntity): Intent? {
        val uri = getOpenableUri(entity) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, entity.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareIntent(entity: DownloadEntity): Intent? {
        val uri = getOpenableUri(entity) ?: return null
        val share = Intent(Intent.ACTION_SEND).apply {
            type = entity.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(share, entity.title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun uniqueFileName(baseName: String): String {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "LinkYar")
        if (!File(dir, baseName).exists()) return baseName
        val dotIdx = baseName.lastIndexOf('.')
        val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
        val ext = if (dotIdx > 0) baseName.substring(dotIdx) else ""
        return "${stem}_${System.currentTimeMillis() % 10000}$ext"
    }
}
