package com.psk.videoplayer.core.subtitles

import android.content.Context
import android.net.Uri
import com.psk.videoplayer.core.network.OriginAuthMatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class LibreTranslateRequest(
    val q: String,
    val source: String = "auto",
    val target: String,
    val format: String = "text",
    val api_key: String = ""
)

@Serializable
private data class LibreTranslateResponse(
    val translatedText: String? = null
)

/**
 * Optional, explicit-opt-in subtitle translation helper using a user-configured
 * LibreTranslate-compatible endpoint. Never uploads files silently and always
 * preserves the original subtitle file untouched.
 */
@Singleton
class SubtitleExporterAndTranslator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun translateSrtSubtitle(
        sourceUri: Uri,
        targetLanguageCode: String,
        endpointUrl: String,
        apiKey: String
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanEndpoint = endpointUrl.trim()
        if (cleanEndpoint.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure a LibreTranslate-compatible URL in Settings > Subtitles first.")
            )
        }
        if (!OriginAuthMatcher.isValidHttpUrl(cleanEndpoint)) {
            return@withContext Result.failure(
                IllegalArgumentException("Translation endpoint must be a valid http:// or https:// URL.")
            )
        }
        val safeLang = SubtitleFileSanitizer.sanitizeLanguage(targetLanguageCode)
        try {
            val rawText = context.contentResolver.openInputStream(sourceUri)?.bufferedReader()?.use { reader ->
                val buf = CharArray(MAX_INPUT_CHARS + 1)
                val read = reader.read(buf)
                if (read > MAX_INPUT_CHARS) throw IOException("Subtitle file is too large for online translation.")
                if (read <= 0) "" else String(buf, 0, read)
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read subtitle file."))

            val blocks = rawText.trim().split(Regex("\\r?\\n\\r?\\n"))
            val translatedBlocks = mutableListOf<String>()

            for (block in blocks.take(400)) {
                ensureActive()
                val lines = block.lines()
                if (lines.size < 3) {
                    translatedBlocks.add(block)
                    continue
                }
                val indexLine = lines[0]
                val timingLine = lines[1]
                val bodyText = lines.drop(2).joinToString("\n")
                val translated = translateChunk(bodyText, safeLang, cleanEndpoint, apiKey.trim())
                    .getOrElse { bodyText }
                translatedBlocks.add("$indexLine\n$timingLine\n$translated")
            }

            val outDir = File(context.filesDir, "subtitles_translated").apply { mkdirs() }
            val outFile = File(outDir, "translated_${safeLang}_${System.currentTimeMillis()}.srt")
            outFile.writeText(translatedBlocks.joinToString("\n\n"))
            Result.success(outFile)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun translateChunk(
        text: String,
        targetLang: String,
        endpointUrl: String,
        apiKey: String
    ): Result<String> {
        val payload = json.encodeToString(
            LibreTranslateRequest.serializer(),
            LibreTranslateRequest(q = text, target = targetLang, api_key = apiKey)
        )
        val normalizedUrl = if (endpointUrl.endsWith("/translate")) endpointUrl else "${endpointUrl.trimEnd('/')}/translate"
        val req = Request.Builder()
            .url(normalizedUrl)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                Result.failure(IllegalStateException("Translation HTTP ${resp.code}"))
            } else {
                val body = resp.body?.string().orEmpty()
                if (body.length > MAX_RESPONSE_CHARS) {
                    return@use Result.failure(IOException("Translation response exceeded size limit."))
                }
                val parsed = json.decodeFromString<LibreTranslateResponse>(body)
                Result.success(parsed.translatedText ?: text)
            }
        }
    }

    companion object {
        private const val MAX_INPUT_CHARS = 512 * 1024
        private const val MAX_RESPONSE_CHARS = 128 * 1024
    }
}
