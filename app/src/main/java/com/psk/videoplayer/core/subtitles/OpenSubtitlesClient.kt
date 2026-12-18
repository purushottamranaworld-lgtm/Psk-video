package com.psk.videoplayer.core.subtitles

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class OnlineSubtitleResult(
    val fileId: Long,
    val title: String,
    val language: String,
    val releaseName: String,
    val format: String,
    val downloadCount: Int
)

sealed interface SubtitleSearchOutcome {
    data class Success(val results: List<OnlineSubtitleResult>) : SubtitleSearchOutcome
    data object MissingApiKey : SubtitleSearchOutcome
    data class Error(val message: String) : SubtitleSearchOutcome
}

@Serializable
private data class OsSearchResponse(val data: List<OsSubtitleItem> = emptyList())

@Serializable
private data class OsSubtitleItem(val attributes: OsAttributes? = null)

@Serializable
private data class OsAttributes(
    val language: String? = null,
    val release: String? = null,
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("feature_details") val featureDetails: OsFeatureDetails? = null,
    val files: List<OsFileEntry> = emptyList()
)

@Serializable
private data class OsFeatureDetails(val title: String? = null)

@Serializable
private data class OsFileEntry(
    @SerialName("file_id") val fileId: Long = 0L,
    @SerialName("file_name") val fileName: String? = null
)

@Serializable
private data class OsDownloadRequest(@SerialName("file_id") val fileId: Long)

@Serializable
private data class OsDownloadResponse(val link: String? = null)

/**
 * Pure sanitization helpers for optional online subtitle downloads.
 */
object SubtitleFileSanitizer {
    private val allowedExtensions = setOf("srt", "vtt", "ass", "ssa", "sub")
    const val MAX_JSON_BYTES = 2 * 1024 * 1024 // 2 MiB
    const val MAX_SUBTITLE_BYTES = 5 * 1024 * 1024 // 5 MiB

    fun sanitizeExtension(rawFormat: String): String {
        val cleaned = rawFormat.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        return if (cleaned in allowedExtensions) cleaned else "srt"
    }

    fun sanitizeLanguage(rawLang: String): String =
        rawLang.trim().lowercase(Locale.ROOT).replace(Regex("[^a-z0-9-]"), "").take(12).ifBlank { "en" }

    fun safeFileName(fileId: Long, rawLang: String, rawFormat: String): String {
        val lang = sanitizeLanguage(rawLang)
        val ext = sanitizeExtension(rawFormat)
        return "os_${fileId.coerceAtLeast(0L)}_$lang.$ext"
    }

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
    }
}

/**
 * Authorized OpenSubtitles REST API v1 client.
 * Requires the user's own free OpenSubtitles API key configured in Settings.
 * Zero hardcoded credentials, coroutine-safe rate limiting, bounded responses,
 * sanitized filenames, and full cancellation support.
 */
@Singleton
class OpenSubtitlesClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val rateLimitMutex = Mutex()
    private var lastRequestAtMs = 0L

    suspend fun search(
        query: String,
        languageCode: String,
        apiKey: String
    ): SubtitleSearchOutcome = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext SubtitleSearchOutcome.MissingApiKey
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext SubtitleSearchOutcome.Error("Enter a title to search.")

        enforceRateLimit()
        try {
            val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
            val encodedLang = URLEncoder.encode(SubtitleFileSanitizer.sanitizeLanguage(languageCode), "UTF-8")
            val url = "https://api.opensubtitles.com/api/v1/subtitles?query=$encodedQuery&languages=$encodedLang"
            val req = Request.Builder()
                .url(url)
                .header("Api-Key", apiKey)
                .header("User-Agent", "PSKVideoPlayer v1.1")
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SubtitleSearchOutcome.Error(
                        "Provider returned HTTP ${resp.code}. Verify your OpenSubtitles API key or try again later."
                    )
                }
                val body = readBoundedUtf8(resp, SubtitleFileSanitizer.MAX_JSON_BYTES)
                val parsed = json.decodeFromString<OsSearchResponse>(body)
                val items = parsed.data.mapNotNull { item ->
                    val attrs = item.attributes ?: return@mapNotNull null
                    val file = attrs.files.firstOrNull() ?: return@mapNotNull null
                    val format = SubtitleFileSanitizer.sanitizeExtension(
                        file.fileName?.substringAfterLast('.', "srt") ?: "srt"
                    ).uppercase(Locale.ROOT)
                    OnlineSubtitleResult(
                        fileId = file.fileId,
                        title = attrs.featureDetails?.title ?: cleanQuery,
                        language = SubtitleFileSanitizer.sanitizeLanguage(attrs.language ?: languageCode),
                        releaseName = attrs.release ?: file.fileName ?: "Unknown release",
                        format = format,
                        downloadCount = attrs.downloadCount
                    )
                }
                SubtitleSearchOutcome.Success(items)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            SubtitleSearchOutcome.Error(e.localizedMessage ?: "Network error while searching subtitles.")
        }
    }

    suspend fun downloadSubtitle(
        result: OnlineSubtitleResult,
        apiKey: String
    ): Result<File> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("OpenSubtitles API key is required."))
        }
        enforceRateLimit()
        var outFile: File? = null
        try {
            val payload = json.encodeToString(OsDownloadRequest.serializer(), OsDownloadRequest(result.fileId))
            val req = Request.Builder()
                .url("https://api.opensubtitles.com/api/v1/download")
                .header("Api-Key", apiKey)
                .header("User-Agent", "PSKVideoPlayer v1.1")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val link = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download authorization HTTP ${resp.code}"))
                }
                val body = readBoundedUtf8(resp, SubtitleFileSanitizer.MAX_JSON_BYTES)
                val parsed = json.decodeFromString<OsDownloadResponse>(body)
                parsed.link ?: return@withContext Result.failure(IllegalStateException("No download link returned"))
            }

            if (!SubtitleFileSanitizer.isSafeHttpsUrl(link)) {
                return@withContext Result.failure(SecurityException("Subtitle provider returned a non-HTTPS or invalid download URL."))
            }

            val subDir = File(context.filesDir, "subtitles").apply { mkdirs() }
            val safeName = SubtitleFileSanitizer.safeFileName(result.fileId, result.language, result.format)
            val target = File(subDir, safeName)
            val baseCanonical = subDir.canonicalPath + File.separator
            if (!target.canonicalPath.startsWith(baseCanonical)) {
                return@withContext Result.failure(SecurityException("Rejected unsafe subtitle filename."))
            }
            outFile = target

            client.newCall(Request.Builder().url(link).get().build()).execute().use { dlResp ->
                if (!dlResp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Subtitle file fetch HTTP ${dlResp.code}"))
                }
                val bytes = readBoundedBytes(dlResp, SubtitleFileSanitizer.MAX_SUBTITLE_BYTES)
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IOException("Downloaded subtitle file was empty."))
                }
                target.writeBytes(bytes)
            }
            Result.success(target)
        } catch (ce: CancellationException) {
            outFile?.delete()
            throw ce
        } catch (e: Exception) {
            outFile?.delete()
            Result.failure(e)
        }
    }

    private suspend fun enforceRateLimit() {
        rateLimitMutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastRequestAtMs
            if (elapsed < 600L) {
                delay(600L - elapsed)
            }
            lastRequestAtMs = System.currentTimeMillis()
        }
    }

    private fun readBoundedBytes(resp: okhttp3.Response, maxBytes: Int): ByteArray {
        val body = resp.body ?: return ByteArray(0)
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            throw IOException("Provider response exceeded size limit ($contentLength bytes).")
        }
        return body.byteStream().use { inp ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = inp.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Provider response exceeded size limit ($maxBytes bytes).")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun readBoundedUtf8(resp: okhttp3.Response, maxBytes: Int): String =
        String(readBoundedBytes(resp, maxBytes), Charsets.UTF_8)
}
