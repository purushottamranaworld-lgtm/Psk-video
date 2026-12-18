package com.psk.videoplayer.core.subtitles

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.File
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
 * Authorized OpenSubtitles REST API v1 client.
 * Requires the user's own free OpenSubtitles API key configured in Settings.
 * Zero hardcoded credentials, rate-limited, offline-safe.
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

    @Volatile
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
            val encodedLang = URLEncoder.encode(languageCode.ifBlank { "en" }, "UTF-8")
            val url = "https://api.opensubtitles.com/api/v1/subtitles?query=$encodedQuery&languages=$encodedLang"
            val req = Request.Builder()
                .url(url)
                .header("Api-Key", apiKey)
                .header("User-Agent", "PSKVideoPlayer v1.0")
                .header("Accept", "application/json")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext SubtitleSearchOutcome.Error(
                        "Provider returned HTTP ${resp.code}. Verify your OpenSubtitles API key or try again later."
                    )
                }
                val body = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString<OsSearchResponse>(body)
                val items = parsed.data.mapNotNull { item ->
                    val attrs = item.attributes ?: return@mapNotNull null
                    val file = attrs.files.firstOrNull() ?: return@mapNotNull null
                    val format = file.fileName?.substringAfterLast('.', "srt")?.uppercase(Locale.US) ?: "SRT"
                    OnlineSubtitleResult(
                        fileId = file.fileId,
                        title = attrs.featureDetails?.title ?: cleanQuery,
                        language = attrs.language ?: languageCode,
                        releaseName = attrs.release ?: file.fileName ?: "Unknown release",
                        format = format,
                        downloadCount = attrs.downloadCount
                    )
                }
                SubtitleSearchOutcome.Success(items)
            }
        } catch (t: Throwable) {
            SubtitleSearchOutcome.Error(t.localizedMessage ?: "Network error while searching subtitles.")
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
        try {
            val payload = json.encodeToString(OsDownloadRequest.serializer(), OsDownloadRequest(result.fileId))
            val req = Request.Builder()
                .url("https://api.opensubtitles.com/api/v1/download")
                .header("Api-Key", apiKey)
                .header("User-Agent", "PSKVideoPlayer v1.0")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val link = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download authorization HTTP ${resp.code}"))
                }
                val parsed = json.decodeFromString<OsDownloadResponse>(resp.body?.string().orEmpty())
                parsed.link ?: return@withContext Result.failure(IllegalStateException("No download link returned"))
            }

            val subDir = File(context.filesDir, "subtitles").apply { mkdirs() }
            val ext = result.format.lowercase(Locale.US).ifBlank { "srt" }
            val outFile = File(subDir, "os_${result.fileId}_${result.language}.$ext")
            client.newCall(Request.Builder().url(link).get().build()).execute().use { dlResp ->
                if (!dlResp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Subtitle file fetch HTTP ${dlResp.code}"))
                }
                val bytes = dlResp.body?.bytes() ?: ByteArray(0)
                outFile.writeBytes(bytes)
            }
            Result.success(outFile)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun enforceRateLimit() {
        val now = System.currentTimeMillis()
        val elapsed = now - lastRequestAtMs
        if (elapsed < 600L) {
            runCatching { Thread.sleep(600L - elapsed) }
        }
        lastRequestAtMs = System.currentTimeMillis()
    }
}
