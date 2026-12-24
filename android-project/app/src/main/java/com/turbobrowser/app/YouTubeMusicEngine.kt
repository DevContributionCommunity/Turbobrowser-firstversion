package com.turbobrowser.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class TurboBuiltInApp(
    val id: String,
    val name: String,
    val shortName: String,
    val subtitle: String,
    val appUri: String,
    val iconRes: Int,
    val badgeText: String,
    val accentHex: String
)

object TurboAppCatalog {
    val allApps: List<TurboBuiltInApp> = listOf(
        TurboBuiltInApp(
            id = "app-youtube-music",
            name = "YouTube Music",
            shortName = "YT Music",
            subtitle = "Spotify-style ad-free music · Real YouTube search & feed",
            appUri = BrowserStore.APP_URI_YT_MUSIC,
            iconRes = R.drawable.ic_youtube_music,
            badgeText = "MUSIC",
            accentHex = "#FF0033"
        ),
        TurboBuiltInApp(
            id = "app-turbo-saver",
            name = "Turbo Saver",
            shortName = "Saver",
            subtitle = "Download Reels, YouTube, X, Pinterest, Audio & Images HD",
            appUri = BrowserStore.APP_URI_TURBO_SAVER,
            iconRes = R.drawable.ic_turbo_saver,
            badgeText = "SAVER",
            accentHex = "#0EA5E9"
        ),
        TurboBuiltInApp(
            id = "app-exam-studio",
            name = "Exam Studio",
            shortName = "Exam Studio",
            subtitle = "Govt exam Photo, Signature, KB/MB compressor & JPG/PNG/WEBP",
            appUri = BrowserStore.APP_URI_EXAM_STUDIO,
            iconRes = R.drawable.ic_exam_studio,
            badgeText = "GOVT EXAM",
            accentHex = "#10B981"
        )
    )
}

object YouTubeMusicEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()
    private val thumbCache = object : LruCache<String, Bitmap>(64) {}

    val feedMoods: List<Pair<String, String>> = listOf(
        "Trending" to "trending hindi english songs official audio",
        "Bollywood" to "latest bollywood romantic songs audio",
        "Lo-Fi" to "hindi lofi chill songs slow reverb",
        "Punjabi" to "latest punjabi hit songs audio",
        "English" to "top english pop hit songs official audio",
        "Phonk" to "best phonk music bass boosted",
        "Chill" to "chill vibe relaxing songs audio"
    )

    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    fun searchTracks(
        rawQuery: String,
        limit: Int = 25,
        onResult: (List<MusicTrack>, String?) -> Unit
    ) {
        val cleanQuery = rawQuery.trim()
        if (cleanQuery.isEmpty()) {
            onResult(emptyList(), null)
            return
        }
        executor.execute {
            try {
                // Keep search music-focused while respecting specific song/artist searches
                val musicQuery = if (
                    cleanQuery.lowercase().contains("song") ||
                    cleanQuery.lowercase().contains("music") ||
                    cleanQuery.lowercase().contains("audio") ||
                    cleanQuery.lowercase().contains("lofi") ||
                    cleanQuery.lowercase().contains("phonk")
                ) {
                    cleanQuery
                } else {
                    "$cleanQuery song audio"
                }

                var tracks = fetchViaInnerTube(musicQuery, limit)
                if (tracks.isEmpty()) {
                    tracks = fetchViaResultsHtml(musicQuery, limit)
                }
                if (tracks.isEmpty() && musicQuery != cleanQuery) {
                    tracks = fetchViaInnerTube(cleanQuery, limit)
                }
                if (tracks.isEmpty() && musicQuery != cleanQuery) {
                    tracks = fetchViaResultsHtml(cleanQuery, limit)
                }

                mainHandler.post { onResult(tracks, if (tracks.isEmpty()) "No songs found" else null) }
            } catch (e: Exception) {
                mainHandler.post { onResult(emptyList(), "Check internet connection") }
            }
        }
    }

    fun loadFeed(
        moodLabel: String,
        limit: Int = 24,
        onResult: (List<MusicTrack>, String?) -> Unit
    ) {
        val query = feedMoods.firstOrNull { it.first == moodLabel }?.second
            ?: "trending music songs official audio"
        searchTracks(query, limit, onResult)
    }

    private fun fetchViaInnerTube(query: String, limit: Int): List<MusicTrack> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 11000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Origin", "https://www.youtube.com")
                setRequestProperty("Referer", "https://www.youtube.com/")
            }

            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB")
                            .put("clientVersion", "2.20241120.00.00")
                            .put("hl", "en")
                            .put("gl", "IN")
                    )
                )
                put("query", query)
                // Video filter only (skip channels/playlists so every row is directly playable music)
                put("params", "EgIQAQ%3D%3D")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) return emptyList()
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(body)
            extractTracksFromSearchJson(json, limit)
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchViaResultsHtml(query: String, limit: Int): List<MusicTrack> {
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%253D%253D")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 11000
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val html = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val markers = listOf("var ytInitialData = ", "window[\"ytInitialData\"] = ")
            var jsonStr: String? = null
            for (marker in markers) {
                val start = html.indexOf(marker)
                if (start >= 0) {
                    val jsonStart = start + marker.length
                    val end = html.indexOf(";</script>", jsonStart)
                    if (end > jsonStart) {
                        jsonStr = html.substring(jsonStart, end)
                        break
                    }
                }
            }
            if (jsonStr.isNullOrBlank()) return emptyList()
            extractTracksFromSearchJson(JSONObject(jsonStr), limit)
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractTracksFromSearchJson(root: JSONObject, limit: Int): List<MusicTrack> {
        val out = mutableListOf<MusicTrack>()
        val seenIds = HashSet<String>()

        fun walk(node: Any?) {
            if (out.size >= limit || node == null) return
            when (node) {
                is JSONObject -> {
                    if (node.has("videoRenderer")) {
                        parseVideoRenderer(node.optJSONObject("videoRenderer"))?.let { track ->
                            if (seenIds.add(track.videoId)) {
                                out.add(track)
                            }
                        }
                        if (out.size >= limit) return
                    }
                    val keys = node.keys()
                    while (keys.hasNext() && out.size < limit) {
                        val key = keys.next()
                        if (key != "videoRenderer") {
                            walk(node.opt(key))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (out.size >= limit) return
                        walk(node.opt(i))
                    }
                }
            }
        }

        walk(root)
        return out
    }

    private fun parseVideoRenderer(vr: JSONObject?): MusicTrack? {
        if (vr == null) return null
        val videoId = vr.optString("videoId", "").trim()
        if (videoId.length < 6) return null

        val title = readTextObject(vr.optJSONObject("title")).trim()
        if (title.isBlank()) return null

        val artist = readTextObject(vr.optJSONObject("ownerText"))
            .ifBlank { readTextObject(vr.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube Music" }
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*VEVO$", RegexOption.IGNORE_CASE), "")
            .trim()

        val duration = vr.optJSONObject("lengthText")?.optString("simpleText", "").orEmpty().trim()
        // Filter out live streams (no duration) and ultra-long multi-hour compilations (>25 min)
        if (duration.isBlank()) return null
        val seconds = parseDurationSeconds(duration)
        if (seconds in 1..25 || seconds > 25 * 60) return null

        val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        var thumbUrl = ""
        if (thumbs != null && thumbs.length() > 0) {
            thumbUrl = thumbs.optJSONObject(thumbs.length() - 1)?.optString("url", "").orEmpty()
        }
        if (thumbUrl.isBlank()) {
            thumbUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        return MusicTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            duration = duration,
            thumbnailUrl = thumbUrl
        )
    }

    private fun readTextObject(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText", "")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "").orEmpty())
        }
        return sb.toString()
    }

    fun parseDurationSeconds(duration: String): Int {
        val parts = duration.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    fun formatTime(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return String.format("%d:%02d", mins, secs)
    }

    fun loadThumbnail(url: String, imageView: ImageView, fallbackRes: Int = R.drawable.ic_youtube_music) {
        imageView.tag = url
        if (url.isBlank()) {
            imageView.setImageResource(fallbackRes)
            return
        }
        val cached = thumbCache.get(url)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            return
        }
        imageView.setImageResource(fallbackRes)
        executor.execute {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 7000
                    setRequestProperty("User-Agent", DESKTOP_UA)
                }
                if (conn.responseCode in 200..299) {
                    val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) {
                        thumbCache.put(url, bmp)
                        mainHandler.post {
                            if (imageView.tag == url) {
                                imageView.setImageBitmap(bmp)
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }
    }
}
