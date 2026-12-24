package com.turbobrowser.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.regex.Pattern

data class SaverMediaOption(
    val label: String,
    val url: String,
    val extension: String,
    val mimeType: String,
    val isAudio: Boolean = false
)

data class SaverResolveResult(
    val sourceUrl: String,
    val platform: String,
    val title: String,
    val thumbnailUrl: String,
    val options: List<SaverMediaOption>,
    val fallbackMessage: String? = null
)

object TurboSaverEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()

    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    fun detectPlatform(rawUrl: String): String {
        val u = rawUrl.lowercase()
        return when {
            u.contains("youtube.com") || u.contains("youtu.be") -> "YouTube"
            u.contains("instagram.com") || u.contains("instagr.am") -> "Instagram"
            u.contains("facebook.com") || u.contains("fb.watch") || u.contains("fb.com") -> "Facebook"
            u.contains("twitter.com") || u.contains("x.com") -> "X / Twitter"
            u.contains("pinterest.") || u.contains("pin.it") -> "Pinterest"
            u.contains("reddit.com") || u.contains("redd.it") -> "Reddit"
            u.contains("tiktok.com") -> "TikTok"
            isDirectMediaUrl(u) -> "Direct Media"
            else -> "Web Media"
        }
    }

    fun isDirectMediaUrl(url: String): Boolean {
        val clean = url.lowercase().substringBefore("?").substringBefore("#")
        return listOf(".mp4", ".mov", ".mkv", ".webm", ".mp3", ".m4a", ".wav", ".jpg", ".jpeg", ".png", ".webp", ".gif", ".pdf")
            .any { clean.endsWith(it) }
    }

    fun resolveLink(rawInput: String, onDone: (SaverResolveResult) -> Unit) {
        val trimmed = rawInput.trim()
        val url = extractFirstUrl(trimmed)
        if (url.isBlank() || (!url.startsWith("http://", true) && !url.startsWith("https://", true))) {
            onDone(
                SaverResolveResult(
                    sourceUrl = trimmed,
                    platform = "Link",
                    title = "Invalid Link",
                    thumbnailUrl = "",
                    options = emptyList(),
                    fallbackMessage = "Please paste a valid https:// link from YouTube, Instagram, X, Pinterest, Facebook, or direct media."
                )
            )
            return
        }

        val platform = detectPlatform(url)
        executor.execute {
            val result = try {
                when {
                    isDirectMediaUrl(url) -> resolveDirectMedia(url, platform)
                    platform == "YouTube" -> resolveYouTube(url)
                    else -> resolveWebOgMedia(url, platform)
                }
            } catch (_: Exception) {
                SaverResolveResult(
                    sourceUrl = url,
                    platform = platform,
                    title = "$platform Media",
                    thumbnailUrl = "",
                    options = emptyList(),
                    fallbackMessage = "Could not extract direct file automatically. Try opening the link in TurboBrowser to save it."
                )
            }
            mainHandler.post { onDone(result) }
        }
    }

    private fun extractFirstUrl(text: String): String {
        val matcher = Pattern.compile("(https?://[^\\s]+)").matcher(text)
        return if (matcher.find()) matcher.group(1).orEmpty().trimEnd('.', ',', ')') else text
    }

    private fun resolveDirectMedia(url: String, platform: String): SaverResolveResult {
        val cleanPath = url.substringBefore("?").substringBefore("#")
        val fileName = cleanPath.substringAfterLast("/").ifBlank { "media_file" }
        val ext = cleanPath.substringAfterLast(".", "bin").lowercase()
        val mime = when (ext) {
            "mp4", "mov", "mkv", "webm" -> "video/$ext"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
        val label = when {
            mime.startsWith("video/") -> "Download Video (${ext.uppercase()})"
            mime.startsWith("audio/") -> "Download Audio (${ext.uppercase()})"
            mime.startsWith("image/") -> "Download Image (${ext.uppercase()})"
            else -> "Download File (${ext.uppercase()})"
        }
        return SaverResolveResult(
            sourceUrl = url,
            platform = platform,
            title = fileName,
            thumbnailUrl = if (mime.startsWith("image/")) url else "",
            options = listOf(SaverMediaOption(label, url, ext, mime, isAudio = mime.startsWith("audio/")))
        )
    }

    private fun extractYouTubeVideoId(url: String): String {
        val patterns = listOf(
            "youtu\\.be/([A-Za-z0-9_-]{6,})",
            "youtube\\.com/watch\\?.*v=([A-Za-z0-9_-]{6,})",
            "youtube\\.com/shorts/([A-Za-z0-9_-]{6,})",
            "youtube\\.com/embed/([A-Za-z0-9_-]{6,})"
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(url)
            if (m.find()) return m.group(1).orEmpty()
        }
        return ""
    }

    private fun resolveYouTube(url: String): SaverResolveResult {
        val videoId = extractYouTubeVideoId(url)
        if (videoId.isBlank()) {
            return SaverResolveResult(
                sourceUrl = url,
                platform = "YouTube",
                title = "YouTube Link",
                thumbnailUrl = "",
                options = emptyList(),
                fallbackMessage = "Could not find a YouTube video ID in this link."
            )
        }

        val thumb = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val clients = listOf(
            Triple("ANDROID", "19.29.37", "com.google.android.youtube/19.29.37 (Linux; U; Android 13) gzip"),
            Triple("IOS", "19.29.1", "com.google.ios.youtube/19.29.1 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X;)"),
            Triple("WEB", "2.20241120.00.00", DESKTOP_UA)
        )

        var bestTitle = "YouTube Video"
        val options = mutableListOf<SaverMediaOption>()
        val seenUrls = HashSet<String>()

        for ((clientName, clientVersion, ua) in clients) {
            if (options.size >= 3) break
            var conn: HttpURLConnection? = null
            try {
                val apiUrl = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 9000
                    readTimeout = 11000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                }
                val body = JSONObject().apply {
                    put("videoId", videoId)
                    put(
                        "context",
                        JSONObject().put(
                            "client",
                            JSONObject()
                                .put("clientName", clientName)
                                .put("clientVersion", clientVersion)
                                .put("hl", "en")
                                .put("gl", "IN")
                        )
                    )
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body.toString())
                    it.flush()
                }
                if (conn.responseCode !in 200..299) continue
                val respText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val root = JSONObject(respText)
                val details = root.optJSONObject("videoDetails")
                if (details != null) {
                    val t = details.optString("title", "")
                    if (t.isNotBlank()) bestTitle = t
                }
                val streaming = root.optJSONObject("streamingData") ?: continue

                // Direct muxed video+audio formats
                val formats = streaming.optJSONArray("formats")
                if (formats != null) {
                    for (i in formats.length() - 1 downTo 0) {
                        val f = formats.optJSONObject(i) ?: continue
                        val directUrl = f.optString("url", "")
                        if (directUrl.isBlank() || !seenUrls.add(directUrl)) continue
                        val quality = f.optString("qualityLabel", "").ifBlank { "MP4" }
                        val mime = f.optString("mimeType", "video/mp4").substringBefore(";")
                        if (mime.contains("mp4")) {
                            options.add(
                                SaverMediaOption(
                                    label = "Video $quality (MP4 + Audio)",
                                    url = directUrl,
                                    extension = "mp4",
                                    mimeType = "video/mp4"
                                )
                            )
                        }
                    }
                }

                // Direct audio-only format (M4A)
                val adaptive = streaming.optJSONArray("adaptiveFormats")
                if (adaptive != null && options.none { it.isAudio }) {
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.optJSONObject(i) ?: continue
                        val directUrl = f.optString("url", "")
                        val mime = f.optString("mimeType", "")
                        if (directUrl.isNotBlank() && mime.startsWith("audio/mp4") && seenUrls.add(directUrl)) {
                            options.add(
                                SaverMediaOption(
                                    label = "Audio Only (M4A High Quality)",
                                    url = directUrl,
                                    extension = "m4a",
                                    mimeType = "audio/mp4",
                                    isAudio = true
                                )
                            )
                            break
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }

        // Always offer HD Thumbnail save as bonus option
        options.add(
            SaverMediaOption(
                label = "Save Thumbnail (JPG)",
                url = thumb,
                extension = "jpg",
                mimeType = "image/jpeg"
            )
        )

        val fallbackMsg = if (options.none { it.extension == "mp4" || it.extension == "m4a" }) {
            "YouTube blocked direct video stream for this link. You can still save the HD thumbnail above or open it in TurboBrowser."
        } else null

        return SaverResolveResult(
            sourceUrl = url,
            platform = "YouTube",
            title = bestTitle,
            thumbnailUrl = thumb,
            options = options,
            fallbackMessage = fallbackMsg
        )
    }

    private fun resolveWebOgMedia(url: String, platform: String): SaverResolveResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 9000
                readTimeout = 11000
                setRequestProperty("User-Agent", MOBILE_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            }
            val code = conn.responseCode
            val contentType = conn.contentType.orEmpty().lowercase()
            if (contentType.startsWith("video/") || contentType.startsWith("image/") || contentType.startsWith("audio/")) {
                return resolveDirectMedia(conn.url.toString(), platform)
            }
            if (code !in 200..299) {
                return SaverResolveResult(
                    sourceUrl = url,
                    platform = platform,
                    title = "$platform Post",
                    thumbnailUrl = "",
                    options = emptyList(),
                    fallbackMessage = "$platform returned status $code. Open this link in TurboBrowser (logged in) to access private/protected posts."
                )
            }

            val html = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val title = decodeHtmlEntities(
                extractMeta(html, "og:title")
                    .ifBlank { extractTitleTag(html) }
                    .ifBlank { "$platform Media" }
            ).take(120)

            val ogVideo = unescapeMediaUrl(
                extractMeta(html, "og:video:secure_url")
                    .ifBlank { extractMeta(html, "og:video") }
                    .ifBlank { extractMeta(html, "twitter:player:stream") }
                    .ifBlank { extractEmbeddedVideoUrl(html) }
            )
            val ogImage = unescapeMediaUrl(
                extractMeta(html, "og:image:secure_url")
                    .ifBlank { extractMeta(html, "og:image") }
                    .ifBlank { extractMeta(html, "twitter:image") }
            )

            val options = mutableListOf<SaverMediaOption>()
            if (ogVideo.startsWith("http")) {
                options.add(
                    SaverMediaOption(
                        label = "Download Video (MP4 HD)",
                        url = ogVideo,
                        extension = "mp4",
                        mimeType = "video/mp4"
                    )
                )
            }
            if (ogImage.startsWith("http")) {
                options.add(
                    SaverMediaOption(
                        label = if (options.isEmpty()) "Download Image (JPG HD)" else "Save Cover Image (JPG)",
                        url = ogImage,
                        extension = "jpg",
                        mimeType = "image/jpeg"
                    )
                )
            }

            val msg = if (options.isEmpty()) {
                "$platform hid the direct video link (private or login-required). Tap 'Open in Browser' below to view & grab it."
            } else null

            SaverResolveResult(
                sourceUrl = url,
                platform = platform,
                title = title,
                thumbnailUrl = ogImage,
                options = options,
                fallbackMessage = msg
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractMeta(html: String, prop: String): String {
        val escaped = Pattern.quote(prop)
        val p1 = Pattern.compile("<meta[^>]+(?:property|name)=[\"']$escaped[\"'][^>]+content=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
        val m1 = p1.matcher(html)
        if (m1.find()) return m1.group(1).orEmpty()
        val p2 = Pattern.compile("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$escaped[\"']", Pattern.CASE_INSENSITIVE)
        val m2 = p2.matcher(html)
        return if (m2.find()) m2.group(1).orEmpty() else ""
    }

    private fun extractTitleTag(html: String): String {
        val m = Pattern.compile("<title[^>]*>([^<]+)</title>", Pattern.CASE_INSENSITIVE).matcher(html)
        return if (m.find()) m.group(1).orEmpty().trim() else ""
    }

    private fun extractEmbeddedVideoUrl(html: String): String {
        val patterns = listOf(
            "\"video_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"contentUrl\"\\s*:\\s*\"(https:[^\"]+\\.mp4[^\"]*)\"",
            "\"playable_url_quality_hd\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"playable_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "(https://[^\"'\\s<>]+\\.mp4[^\"'\\s<>]*)"
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(html)
            if (m.find()) {
                val found = m.group(1).orEmpty()
                if (found.startsWith("http")) return found
            }
        }
        return ""
    }

    private fun unescapeMediaUrl(raw: String): String =
        decodeHtmlEntities(raw)
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .replace("\\u003d", "=")
            .trim()

    private fun decodeHtmlEntities(s: String): String =
        s.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x27;", "'")
            .replace("&#x2F;", "/")

    fun enqueueDownload(
        context: Context,
        title: String,
        platform: String,
        option: SaverMediaOption
    ): String? {
        return try {
            val safeName = title
                .replace(Regex("[^A-Za-z0-9._ -]"), "")
                .trim()
                .replace(Regex("\\s+"), "_")
                .take(42)
                .ifBlank { "TurboSaver_${System.currentTimeMillis()}" }
            val fileName = "${safeName}_${System.currentTimeMillis() % 10000}.${option.extension}"

            val request = DownloadManager.Request(Uri.parse(option.url)).apply {
                setTitle(title.take(64))
                setDescription("Saving $platform file via Turbo Saver")
                setMimeType(option.mimeType)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TurboSaver/$fileName")
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            fileName
        } catch (_: Exception) {
            null
        }
    }
}
