package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class YouTubeMetadata(
    val url: String,
    val title: String,
    val authorName: String,
)

class YouTubeOEmbedService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    fun isValidYouTubeUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim().lowercase()
        return (trimmed.startsWith("https://") || trimmed.startsWith("http://")) &&
            (trimmed.contains("youtube.com/") || trimmed.contains("youtu.be/"))
    }

    suspend fun fetchMetadata(rawUrl: String): YouTubeMetadata = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        require(isValidYouTubeUrl(cleanUrl)) {
            "Tautan harus berupa URL YouTube yang valid (youtube.com atau youtu.be)."
        }
        val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$encoded&format=json")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Gagal mengambil metadata YouTube (HTTP ${response.code}). Pastikan video bersifat publik.")
            }
            val json = JSONObject(bodyStr)
            val title = json.optString("title").ifBlank { "Video YouTube" }
            val author = json.optString("author_name").ifBlank { "Unknown Creator" }
            YouTubeMetadata(url = cleanUrl, title = title, authorName = author)
        }
    }
}
