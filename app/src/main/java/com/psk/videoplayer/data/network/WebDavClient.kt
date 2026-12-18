package com.psk.videoplayer.data.network

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class WebDavEntry(
    val name: String,
    val url: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

@Singleton
class WebDavClient @Inject constructor() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun listDirectory(
        directoryUrl: String,
        username: String,
        password: String
    ): Result<List<WebDavEntry>> = withContext(Dispatchers.IO) {
        try {
            val propfindXml = """
                <?xml version="1.0" encoding="utf-8" ?>
                <D:propfind xmlns:D="DAV:">
                  <D:prop>
                    <D:displayname/>
                    <D:getcontentlength/>
                    <D:resourcetype/>
                  </D:prop>
                </D:propfind>
            """.trimIndent()

            val builder = Request.Builder()
                .url(directoryUrl)
                .header("Depth", "1")
                .method("PROPFIND", propfindXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))

            if (username.isNotBlank()) {
                builder.header("Authorization", Credentials.basic(username, password))
            }

            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 207) {
                    return@withContext Result.failure(
                        IllegalStateException("WebDAV server returned HTTP ${resp.code}")
                    )
                }
                val body = resp.body?.string().orEmpty()
                val entries = parseMultiStatusXml(body, directoryUrl)
                Result.success(entries)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        private val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi", "ts", "m2ts", "flv", "m4v", "3gp")

        fun parseMultiStatusXml(xml: String, requestUrl: String): List<WebDavEntry> {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(StringReader(xml))
            }

            val baseOrigin = runCatching {
                val u = java.net.URL(requestUrl)
                val portPart = if (u.port != -1) ":${u.port}" else ""
                "${u.protocol}://${u.host}$portPart"
            }.getOrDefault("")

            val normalizedReqPath = runCatching { java.net.URL(requestUrl).path.trimEnd('/') }.getOrDefault("")

            val results = mutableListOf<WebDavEntry>()
            var inResponse = false
            var href = ""
            var displayName = ""
            var contentLength = 0L
            var isCollection = false

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.lowercase(Locale.US).orEmpty()
                when (eventType) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "response" -> {
                            inResponse = true
                            href = ""
                            displayName = ""
                            contentLength = 0L
                            isCollection = false
                        }
                        "href" -> if (inResponse) href = parser.nextText().trim()
                        "displayname" -> if (inResponse) displayName = parser.nextText().trim()
                        "getcontentlength" -> if (inResponse) contentLength = parser.nextText().trim().toLongOrNull() ?: 0L
                        "collection" -> if (inResponse) isCollection = true
                    }
                    XmlPullParser.END_TAG -> if (tag == "response" && inResponse) {
                        inResponse = false
                        val fullUrl = when {
                            href.startsWith("http://", true) || href.startsWith("https://", true) -> href
                            href.startsWith("/") -> "$baseOrigin$href"
                            else -> "${requestUrl.trimEnd('/')}/$href"
                        }
                        val entryPath = runCatching { java.net.URL(fullUrl).path.trimEnd('/') }.getOrDefault(href)
                        val isSelf = entryPath == normalizedReqPath
                        val decodedName = displayName.ifBlank {
                            runCatching {
                                URLDecoder.decode(entryPath.substringAfterLast('/'), "UTF-8")
                            }.getOrDefault(entryPath.substringAfterLast('/'))
                        }
                        val ext = decodedName.substringAfterLast('.', "").lowercase(Locale.US)
                        if (!isSelf && decodedName.isNotBlank() && (isCollection || ext in videoExts)) {
                            results.add(
                                WebDavEntry(
                                    name = decodedName,
                                    url = fullUrl,
                                    isDirectory = isCollection,
                                    sizeBytes = contentLength
                                )
                            )
                        }
                    }
                }
                eventType = parser.next()
            }
            return results.sortedWith(compareByDescending<WebDavEntry> { it.isDirectory }.thenBy { it.name })
        }
    }
}
