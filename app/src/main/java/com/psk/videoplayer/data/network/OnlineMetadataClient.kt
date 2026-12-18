package com.psk.videoplayer.data.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class OnlineMetadataMatch(
    val title: String,
    val year: Int?,
    val genre: String?,
    val plot: String?,
    val runtime: String?,
    val posterUrl: String?,
    val actors: String?
)

@Serializable
private data class OmdbResponse(
    @SerialName("Response") val response: String = "False",
    @SerialName("Title") val title: String? = null,
    @SerialName("Year") val year: String? = null,
    @SerialName("Genre") val genre: String? = null,
    @SerialName("Plot") val plot: String? = null,
    @SerialName("Runtime") val runtime: String? = null,
    @SerialName("Poster") val poster: String? = null,
    @SerialName("Actors") val actors: String? = null,
    @SerialName("Error") val error: String? = null
)

/**
 * Optional metadata lookup using the user's own free OMDb API key.
 * Never fabricates descriptions or posters, never uploads local videos,
 * and never triggers automatically without user opt-in.
 */
@Singleton
class OnlineMetadataClient @Inject constructor() {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun lookupByTitle(title: String, apiKey: String): Result<OnlineMetadataMatch> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Configure your free OMDb API key in Settings > Network to look up metadata.")
                )
            }
            val clean = title.trim()
            if (clean.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Title cannot be empty."))
            }
            try {
                val url = "https://www.omdbapi.com/?t=${URLEncoder.encode(clean, "UTF-8")}&apikey=${URLEncoder.encode(apiKey.trim(), "UTF-8")}"
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Metadata service HTTP ${resp.code}"))
                    }
                    val rawBody = resp.body?.string().orEmpty()
                    if (rawBody.length > 1024 * 1024) {
                        throw IOException("Metadata service response exceeded size limit.")
                    }
                    val parsed = json.decodeFromString<OmdbResponse>(rawBody)
                    if (parsed.response != "True" || parsed.title.isNullOrBlank()) {
                        return@withContext Result.failure(
                            IllegalStateException(parsed.error ?: "No matching metadata found.")
                        )
                    }
                    Result.success(
                        OnlineMetadataMatch(
                            title = parsed.title,
                            year = parsed.year?.take(4)?.toIntOrNull(),
                            genre = parsed.genre?.takeIf { it != "N/A" },
                            plot = parsed.plot?.takeIf { it != "N/A" },
                            runtime = parsed.runtime?.takeIf { it != "N/A" },
                            posterUrl = parsed.poster?.takeIf { it != "N/A" },
                            actors = parsed.actors?.takeIf { it != "N/A" }
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
