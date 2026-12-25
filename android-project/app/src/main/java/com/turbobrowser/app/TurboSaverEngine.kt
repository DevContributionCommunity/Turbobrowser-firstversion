package com.turbobrowser.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.regex.Pattern

data class SaverMediaOption(
    val label: String,
    val url: String,
    val extension: String,
    val mimeType: String,
    val isAudio: Boolean = false,
    val isThumbnail: Boolean = false,
    val headers: Map<String, String> = emptyMap()
)

data class SaverResolveResult(
    val sourceUrl: String,
    val platform: String,
    val title: String,
    val thumbnailUrl: String,
    val options: List<SaverMediaOption>,
    val fallbackMessage: String? = null,
    val needsBrowserExtraction: Boolean = false,
    val preferredSniffUrl: String = ""
)

object TurboSaverEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newCachedThreadPool()

    const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val YT_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    private const val YT_ANDROID_UA =
        "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
    private const val YT_IOS_UA =
        "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"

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

    fun extractFirstUrl(text: String): String {
        val matcher = Pattern.compile("(https?://[^\\s]+)").matcher(text)
        return if (matcher.find()) matcher.group(1).orEmpty().trimEnd('.', ',', ')') else text.trim()
    }

    /**
     * Strips streaming byte-range parameters from YouTube googlevideo and Instagram/Facebook CDN URLs
     * so DownloadManager saves the FULL video/audio file from byte 0 to completion.
     */
    fun cleanStreamUrl(rawUrl: String): String {
        return try {
            val lower = rawUrl.lowercase()
            val shouldStrip = lower.contains("googlevideo.com/videoplayback") ||
                lower.contains("cdninstagram.com") ||
                lower.contains("fbcdn.net")
            if (!shouldStrip) return rawUrl

            val uri = Uri.parse(rawUrl)
            val queryNames = uri.queryParameterNames
            if (queryNames.isEmpty()) return rawUrl

            val stripKeys = setOf("range", "rn", "rbuf", "bytestart", "byteend", "ump", "srfvp")
            if (queryNames.none { it.lowercase() in stripKeys }) return rawUrl

            val builder = uri.buildUpon().clearQuery()
            for (name in queryNames) {
                if (name.lowercase() in stripKeys) continue
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
            builder.build().toString()
        } catch (_: Exception) {
            rawUrl
        }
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
                    platform == "Instagram" -> resolveInstagram(url)
                    else -> resolveWebOgMedia(url, platform)
                }
            } catch (_: Exception) {
                SaverResolveResult(
                    sourceUrl = url,
                    platform = platform,
                    title = "$platform Media",
                    thumbnailUrl = "",
                    options = emptyList(),
                    needsBrowserExtraction = platform in setOf("YouTube", "Instagram", "Facebook", "X / Twitter", "Reddit", "TikTok", "Pinterest"),
                    preferredSniffUrl = url
                )
            }
            mainHandler.post { onDone(result) }
        }
    }

    private fun resolveDirectMedia(url: String, platform: String): SaverResolveResult {
        val cleaned = cleanStreamUrl(url)
        val cleanPath = cleaned.substringBefore("?").substringBefore("#")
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
            thumbnailUrl = if (mime.startsWith("image/")) cleaned else "",
            options = listOf(SaverMediaOption(label, cleaned, ext, mime, isAudio = mime.startsWith("audio/")))
        )
    }

    fun extractYouTubeVideoId(url: String): String {
        val patterns = listOf(
            "youtu\\.be/([A-Za-z0-9_-]{6,})",
            "youtube\\.com/watch\\?.*v=([A-Za-z0-9_-]{6,})",
            "youtube\\.com/shorts/([A-Za-z0-9_-]{6,})",
            "youtube\\.com/embed/([A-Za-z0-9_-]{6,})",
            "youtube\\.com/live/([A-Za-z0-9_-]{6,})"
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(url)
            if (m.find()) return m.group(1).orEmpty()
        }
        return ""
    }

    fun extractInstagramShortcode(url: String): String {
        val patterns = listOf(
            "instagram\\.com/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)",
            "instagr\\.am/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)"
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(url)
            if (m.find()) return m.group(1).orEmpty()
        }
        return ""
    }

    private fun fetchYouTubeOEmbedTitle(videoId: String): String {
        var conn: HttpURLConnection? = null
        return try {
            val watchUrl = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
            conn = (URL("https://www.youtube.com/oembed?url=$watchUrl&format=json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", DESKTOP_UA)
            }
            if (conn.responseCode in 200..299) {
                val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                JSONObject(txt).optString("title", "").trim()
            } else ""
        } catch (_: Exception) {
            ""
        } finally {
            conn?.disconnect()
        }
    }

    private data class YtClientSpec(
        val name: String,
        val version: String,
        val clientId: String,
        val userAgent: String,
        val extraClientJson: JSONObject.() -> Unit = {}
    )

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
        var bestTitle = fetchYouTubeOEmbedTitle(videoId).ifBlank { "YouTube Video" }
        val options = mutableListOf<SaverMediaOption>()
        val seenUrls = HashSet<String>()

        // Layer 1: Updated YouTube InnerTube clients (ANDROID_VR & TV_EMBEDDED return plain unencrypted URLs)
        val clients = listOf(
            YtClientSpec("ANDROID_VR", "1.60.19", "28", YT_VR_UA) {
                put("androidSdkVersion", 32)
                put("deviceMake", "Oculus")
                put("deviceModel", "Quest 3")
                put("osName", "Android")
                put("osVersion", "12L")
            },
            YtClientSpec("IOS", "20.10.4", "5", YT_IOS_UA) {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.1.0.22B83")
            },
            YtClientSpec("ANDROID", "20.10.38", "3", YT_ANDROID_UA) {
                put("androidSdkVersion", 34)
                put("osName", "Android")
                put("osVersion", "14")
            },
            YtClientSpec("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "85", DESKTOP_UA)
        )

        for (spec in clients) {
            val hasMuxed = options.any { !it.isAudio && !it.isThumbnail && it.label.contains("MP4 + Audio") }
            val hasAudio = options.any { it.isAudio }
            if (hasMuxed && hasAudio) break

            var conn: HttpURLConnection? = null
            try {
                val apiUrl = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                conn = (apiUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 7000
                    readTimeout = 9000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("User-Agent", spec.userAgent)
                    setRequestProperty("X-YouTube-Client-Name", spec.clientId)
                    setRequestProperty("X-YouTube-Client-Version", spec.version)
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    val cookie = getSafeCookie("https://www.youtube.com")
                    if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
                }

                val clientObj = JSONObject()
                    .put("clientName", spec.name)
                    .put("clientVersion", spec.version)
                    .put("hl", "en")
                    .put("gl", "IN")
                    .apply(spec.extraClientJson)

                val body = JSONObject()
                    .put("videoId", videoId)
                    .put("contentCheckOk", true)
                    .put("racyCheckOk", true)
                    .put("context", JSONObject().put("client", clientObj))

                if (spec.name == "TVHTML5_SIMPLY_EMBEDDED_PLAYER") {
                    body.put("thirdParty", JSONObject().put("embedUrl", "https://www.youtube.com/"))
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
                    val t = details.optString("title", "").trim()
                    if (t.isNotBlank()) bestTitle = t
                }
                val streaming = root.optJSONObject("streamingData") ?: continue
                val streamHeaders = mapOf(
                    "User-Agent" to spec.userAgent,
                    "Referer" to "https://www.youtube.com/"
                )

                // Muxed video+audio formats (best single-file MP4 downloads)
                val formats = streaming.optJSONArray("formats")
                if (formats != null) {
                    val muxedList = mutableListOf<Pair<Int, SaverMediaOption>>()
                    for (i in 0 until formats.length()) {
                        val f = formats.optJSONObject(i) ?: continue
                        val rawUrl = f.optString("url", "")
                        if (rawUrl.isBlank()) continue
                        val cleanUrl = cleanStreamUrl(rawUrl)
                        if (!seenUrls.add(cleanUrl)) continue
                        val mime = f.optString("mimeType", "video/mp4").substringBefore(";")
                        if (!mime.contains("mp4")) continue
                        val height = f.optInt("height", 0)
                        val quality = f.optString("qualityLabel", "").ifBlank { if (height > 0) "${height}p" else "MP4" }
                        val sizeMb = approxSizeLabel(f.optLong("contentLength", 0L))
                        val label = "Full Video $quality (MP4 + Audio$sizeMb)"
                        muxedList.add(
                            height to SaverMediaOption(
                                label = label,
                                url = cleanUrl,
                                extension = "mp4",
                                mimeType = "video/mp4",
                                headers = streamHeaders
                            )
                        )
                    }
                    muxedList.sortedByDescending { it.first }.forEach { options.add(it.second) }
                }

                // Adaptive audio-only (M4A preferred, WebM fallback) + high-res video if needed
                val adaptive = streaming.optJSONArray("adaptiveFormats")
                if (adaptive != null) {
                    if (options.none { it.isAudio }) {
                        var bestM4a: Pair<Int, SaverMediaOption>? = null
                        var bestWebm: Pair<Int, SaverMediaOption>? = null
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val rawUrl = f.optString("url", "")
                            if (rawUrl.isBlank()) continue
                            val mime = f.optString("mimeType", "").substringBefore(";").lowercase()
                            val bitrate = f.optInt("bitrate", 0)
                            val sizeMb = approxSizeLabel(f.optLong("contentLength", 0L))
                            val kbps = if (bitrate > 0) " · ${bitrate / 1000} kbps" else ""
                            val cleanUrl = cleanStreamUrl(rawUrl)
                            if (mime == "audio/mp4") {
                                if (bestM4a == null || bitrate > bestM4a.first) {
                                    bestM4a = bitrate to SaverMediaOption(
                                        label = "Full Audio (M4A$kbps$sizeMb)",
                                        url = cleanUrl,
                                        extension = "m4a",
                                        mimeType = "audio/mp4",
                                        isAudio = true,
                                        headers = streamHeaders
                                    )
                                }
                            } else if (mime == "audio/webm") {
                                if (bestWebm == null || bitrate > bestWebm.first) {
                                    bestWebm = bitrate to SaverMediaOption(
                                        label = "Full Audio (WEBM$kbps$sizeMb)",
                                        url = cleanUrl,
                                        extension = "webm",
                                        mimeType = "audio/webm",
                                        isAudio = true,
                                        headers = streamHeaders
                                    )
                                }
                            }
                        }
                        val chosenAudio = bestM4a?.second ?: bestWebm?.second
                        if (chosenAudio != null && seenUrls.add(chosenAudio.url)) {
                            options.add(chosenAudio)
                        }
                    }

                    // If no muxed MP4 found yet, grab adaptive MP4 video streams too
                    if (options.none { !it.isAudio && !it.isThumbnail }) {
                        val addedHeights = HashSet<Int>()
                        val videoCandidates = mutableListOf<Pair<Int, SaverMediaOption>>()
                        for (i in 0 until adaptive.length()) {
                            val f = adaptive.optJSONObject(i) ?: continue
                            val rawUrl = f.optString("url", "")
                            if (rawUrl.isBlank()) continue
                            val mime = f.optString("mimeType", "").substringBefore(";").lowercase()
                            if (mime != "video/mp4") continue
                            val h = f.optInt("height", 0)
                            if (h !in listOf(1080, 720, 480, 360) || !addedHeights.add(h)) continue
                            val cleanUrl = cleanStreamUrl(rawUrl)
                            val sizeMb = approxSizeLabel(f.optLong("contentLength", 0L))
                            videoCandidates.add(
                                h to SaverMediaOption(
                                    label = "Video ${h}p HD (MP4 Video Only$sizeMb)",
                                    url = cleanUrl,
                                    extension = "mp4",
                                    mimeType = "video/mp4",
                                    headers = streamHeaders
                                )
                            )
                        }
                        videoCandidates.sortedByDescending { it.first }.take(2).forEach {
                            if (seenUrls.add(it.second.url)) options.add(it.second)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }

        // Layer 2: Fast public Piped / Invidious JSON API fallback if InnerTube gave no real streams
        if (options.none { !it.isThumbnail }) {
            val apiResult = resolveYouTubeViaPublicApis(videoId, bestTitle)
            if (apiResult.first.isNotBlank()) bestTitle = apiResult.first
            apiResult.second.forEach { opt ->
                if (seenUrls.add(opt.url)) options.add(opt)
            }
        }

        val hasFullMedia = options.any { !it.isThumbnail }
        if (hasFullMedia) {
            options.add(
                SaverMediaOption(
                    label = "Save Thumbnail (JPG)",
                    url = thumb,
                    extension = "jpg",
                    mimeType = "image/jpeg",
                    isThumbnail = true
                )
            )
            return SaverResolveResult(
                sourceUrl = url,
                platform = "YouTube",
                title = bestTitle,
                thumbnailUrl = thumb,
                options = options
            )
        }

        // Layer 3: Trigger headless on-device Chromium WebView sniffer to grab live signed MP4/Audio streams!
        return SaverResolveResult(
            sourceUrl = url,
            platform = "YouTube",
            title = bestTitle,
            thumbnailUrl = thumb,
            options = listOf(
                SaverMediaOption(
                    label = "Save Thumbnail (JPG)",
                    url = thumb,
                    extension = "jpg",
                    mimeType = "image/jpeg",
                    isThumbnail = true
                )
            ),
            needsBrowserExtraction = true,
            preferredSniffUrl = "https://m.youtube.com/watch?v=$videoId"
        )
    }

    private fun resolveYouTubeViaPublicApis(videoId: String, currentTitle: String): Pair<String, List<SaverMediaOption>> {
        var title = currentTitle
        val out = mutableListOf<SaverMediaOption>()

        val pipedBases = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.tokhmi.xyz",
            "https://pipedapi.syncpundit.io"
        )
        for (base in pipedBases) {
            if (out.isNotEmpty()) break
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$base/streams/$videoId").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 5500
                    setRequestProperty("User-Agent", DESKTOP_UA)
                    setRequestProperty("Accept", "application/json")
                }
                if (conn.responseCode !in 200..299) continue
                val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val root = JSONObject(txt)
                val t = root.optString("title", "").trim()
                if (t.isNotBlank()) title = t
                val vStreams = root.optJSONArray("videoStreams") ?: JSONArray()
                for (i in 0 until vStreams.length()) {
                    val v = vStreams.optJSONObject(i) ?: continue
                    val u = v.optString("url", "")
                    val videoOnly = v.optBoolean("videoOnly", true)
                    val format = v.optString("format", "").uppercase()
                    val q = v.optString("quality", "")
                    if (u.startsWith("http") && !videoOnly && format.contains("MP4")) {
                        out.add(
                            SaverMediaOption(
                                label = "Full Video $q (MP4 + Audio)",
                                url = cleanStreamUrl(u),
                                extension = "mp4",
                                mimeType = "video/mp4",
                                headers = mapOf("User-Agent" to DESKTOP_UA)
                            )
                        )
                    }
                }
                val aStreams = root.optJSONArray("audioStreams") ?: JSONArray()
                var bestBitrate = -1
                var bestAudio: SaverMediaOption? = null
                for (i in 0 until aStreams.length()) {
                    val a = aStreams.optJSONObject(i) ?: continue
                    val u = a.optString("url", "")
                    val mime = a.optString("mimeType", "").lowercase()
                    val bitrate = a.optInt("bitrate", 0)
                    if (u.startsWith("http") && mime.contains("audio/mp4") && bitrate > bestBitrate) {
                        bestBitrate = bitrate
                        bestAudio = SaverMediaOption(
                            label = "Full Audio (M4A · ${bitrate / 1000} kbps)",
                            url = cleanStreamUrl(u),
                            extension = "m4a",
                            mimeType = "audio/mp4",
                            isAudio = true,
                            headers = mapOf("User-Agent" to DESKTOP_UA)
                        )
                    }
                }
                if (bestAudio != null) out.add(bestAudio)
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }

        if (out.isEmpty()) {
            val invidiousBases = listOf(
                "https://inv.nadeko.net",
                "https://invidious.nerdvpn.de"
            )
            for (base in invidiousBases) {
                if (out.isNotEmpty()) break
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("$base/api/v1/videos/$videoId").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4500
                        readTimeout = 5500
                        setRequestProperty("User-Agent", DESKTOP_UA)
                        setRequestProperty("Accept", "application/json")
                    }
                    if (conn.responseCode !in 200..299) continue
                    val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    val root = JSONObject(txt)
                    val t = root.optString("title", "").trim()
                    if (t.isNotBlank()) title = t
                    val fStreams = root.optJSONArray("formatStreams") ?: JSONArray()
                    for (i in 0 until fStreams.length()) {
                        val f = fStreams.optJSONObject(i) ?: continue
                        val u = f.optString("url", "")
                        val type = f.optString("type", "").lowercase()
                        val q = f.optString("qualityLabel", "MP4")
                        if (u.startsWith("http") && type.contains("video/mp4")) {
                            out.add(
                                SaverMediaOption(
                                    label = "Full Video $q (MP4 + Audio)",
                                    url = cleanStreamUrl(u),
                                    extension = "mp4",
                                    mimeType = "video/mp4",
                                    headers = mapOf("User-Agent" to DESKTOP_UA)
                                )
                            )
                        }
                    }
                    val aStreams = root.optJSONArray("adaptiveFormats") ?: JSONArray()
                    for (i in 0 until aStreams.length()) {
                        val f = aStreams.optJSONObject(i) ?: continue
                        val u = f.optString("url", "")
                        val type = f.optString("type", "").lowercase()
                        if (u.startsWith("http") && type.startsWith("audio/mp4")) {
                            out.add(
                                SaverMediaOption(
                                    label = "Full Audio (M4A)",
                                    url = cleanStreamUrl(u),
                                    extension = "m4a",
                                    mimeType = "audio/mp4",
                                    isAudio = true,
                                    headers = mapOf("User-Agent" to DESKTOP_UA)
                                )
                            )
                            break
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    conn?.disconnect()
                }
            }
        }
        return title to out
    }

    /**
     * Resolves Instagram Reels, Posts & TV videos via Embed HTML + Cookies + JSON API first,
     * and flags needsBrowserExtraction=true so the silent Chromium WebView sniffer extracts the real MP4!
     */
    private fun resolveInstagram(url: String): SaverResolveResult {
        val code = extractInstagramShortcode(url)
        val igCookie = getSafeCookie("https://www.instagram.com")
        val headers = buildMap {
            put("User-Agent", DESKTOP_UA)
            put("Referer", "https://www.instagram.com/")
            if (igCookie.isNotBlank()) put("Cookie", igCookie)
        }

        val candidates = mutableListOf<String>()
        if (code.isNotBlank()) {
            candidates.add("https://www.instagram.com/reel/$code/embed/captioned/")
            candidates.add("https://www.instagram.com/p/$code/embed/captioned/")
            candidates.add("https://www.instagram.com/p/$code/embed/")
        }
        candidates.add(url)

        var bestTitle = "Instagram Reel / Post"
        var bestThumb = ""
        val videos = LinkedHashSet<String>()
        val images = LinkedHashSet<String>()

        for (candidate in candidates) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(candidate).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 7000
                    readTimeout = 9000
                    setRequestProperty("User-Agent", DESKTOP_UA)
                    setRequestProperty("Referer", "https://www.instagram.com/")
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                    if (igCookie.isNotBlank()) setRequestProperty("Cookie", igCookie)
                }
                if (conn.responseCode !in 200..299) continue
                val html = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }

                val t = decodeHtmlEntities(
                    extractMeta(html, "og:title")
                        .ifBlank { extractTitleTag(html) }
                ).trim()
                if (t.isNotBlank() && !t.equals("Instagram", ignoreCase = true)) {
                    bestTitle = t.take(110)
                }

                // Extract video URLs from embed JSON / HTML
                extractAllVideoUrls(html).forEach { v ->
                    val cleaned = cleanStreamUrl(unescapeMediaUrl(v))
                    if (cleaned.startsWith("http") && !cleaned.endsWith(".jpg", true) && !cleaned.endsWith(".webp", true)) {
                        videos.add(cleaned)
                    }
                }

                // Extract cover / photo URLs
                val ogImg = unescapeMediaUrl(
                    extractMeta(html, "og:image:secure_url")
                        .ifBlank { extractMeta(html, "og:image") }
                )
                if (ogImg.startsWith("http")) {
                    if (bestThumb.isBlank()) bestThumb = ogImg
                    images.add(ogImg)
                }
                extractEmbeddedImageUrl(html).forEach { img ->
                    val c = unescapeMediaUrl(img)
                    if (c.startsWith("http") && c.contains("cdninstagram.com") && !c.contains("s150x150") && !c.contains("s320x320")) {
                        if (bestThumb.isBlank()) bestThumb = c
                        images.add(c)
                    }
                }

                if (videos.isNotEmpty()) break
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }

        // Also try Instagram ?__a=1&__d=dis JSON if user has cookies and no video yet
        if (videos.isEmpty() && code.isNotBlank()) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://www.instagram.com/p/$code/?__a=1&__d=dis").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", MOBILE_UA)
                    setRequestProperty("X-IG-App-ID", "936619743392459")
                    setRequestProperty("Referer", "https://www.instagram.com/")
                    if (igCookie.isNotBlank()) setRequestProperty("Cookie", igCookie)
                }
                if (conn.responseCode in 200..299) {
                    val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    extractAllVideoUrls(txt).forEach { v ->
                        val cleaned = cleanStreamUrl(unescapeMediaUrl(v))
                        if (cleaned.startsWith("http")) videos.add(cleaned)
                    }
                }
            } catch (_: Exception) {
            } finally {
                conn?.disconnect()
            }
        }

        val options = mutableListOf<SaverMediaOption>()
        videos.take(3).forEachIndexed { idx, vUrl ->
            options.add(
                SaverMediaOption(
                    label = if (idx == 0) "Download Full Video (MP4 HD)" else "Download Video Option ${idx + 1} (MP4)",
                    url = vUrl,
                    extension = "mp4",
                    mimeType = "video/mp4",
                    headers = headers
                )
            )
        }
        val firstImage = images.firstOrNull().orEmpty()
        if (firstImage.isNotBlank()) {
            options.add(
                SaverMediaOption(
                    label = if (videos.isNotEmpty()) "Save Cover Image (JPG)" else "Download Image (JPG HD)",
                    url = firstImage,
                    extension = "jpg",
                    mimeType = "image/jpeg",
                    isThumbnail = videos.isNotEmpty(),
                    headers = headers
                )
            )
        }

        val sniffUrl = if (code.isNotBlank()) "https://www.instagram.com/reel/$code/embed/captioned/" else url
        val needsSniff = videos.isEmpty()

        return SaverResolveResult(
            sourceUrl = url,
            platform = "Instagram",
            title = bestTitle,
            thumbnailUrl = bestThumb,
            options = options,
            needsBrowserExtraction = needsSniff,
            preferredSniffUrl = sniffUrl
        )
    }

    private fun resolveWebOgMedia(url: String, platform: String): SaverResolveResult {
        var conn: HttpURLConnection? = null
        return try {
            val cookie = getSafeCookie(url)
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("User-Agent", MOBILE_UA)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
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
                    needsBrowserExtraction = true,
                    preferredSniffUrl = url
                )
            }

            val html = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val title = decodeHtmlEntities(
                extractMeta(html, "og:title")
                    .ifBlank { extractTitleTag(html) }
                    .ifBlank { "$platform Media" }
            ).take(120)

            val headers = buildMap {
                put("User-Agent", MOBILE_UA)
                put("Referer", url)
                if (cookie.isNotBlank()) put("Cookie", cookie)
            }

            val videoUrls = LinkedHashSet<String>()
            listOf(
                extractMeta(html, "og:video:secure_url"),
                extractMeta(html, "og:video"),
                extractMeta(html, "twitter:player:stream")
            ).forEach {
                val u = cleanStreamUrl(unescapeMediaUrl(it))
                if (u.startsWith("http")) videoUrls.add(u)
            }
            extractAllVideoUrls(html).forEach {
                val u = cleanStreamUrl(unescapeMediaUrl(it))
                if (u.startsWith("http")) videoUrls.add(u)
            }

            val ogImage = unescapeMediaUrl(
                extractMeta(html, "og:image:secure_url")
                    .ifBlank { extractMeta(html, "og:image") }
                    .ifBlank { extractMeta(html, "twitter:image") }
            )

            val options = mutableListOf<SaverMediaOption>()
            videoUrls.take(3).forEachIndexed { idx, vUrl ->
                options.add(
                    SaverMediaOption(
                        label = if (idx == 0) "Download Full Video (MP4 HD)" else "Download Video ${idx + 1} (MP4)",
                        url = vUrl,
                        extension = "mp4",
                        mimeType = "video/mp4",
                        headers = headers
                    )
                )
            }
            if (ogImage.startsWith("http")) {
                options.add(
                    SaverMediaOption(
                        label = if (options.isEmpty()) "Download Image (JPG HD)" else "Save Cover Image (JPG)",
                        url = ogImage,
                        extension = "jpg",
                        mimeType = "image/jpeg",
                        isThumbnail = videoUrls.isNotEmpty(),
                        headers = headers
                    )
                )
            }

            val needsSniff = videoUrls.isEmpty() && platform in setOf("Facebook", "X / Twitter", "Reddit", "TikTok", "Pinterest")
            SaverResolveResult(
                sourceUrl = url,
                platform = platform,
                title = title,
                thumbnailUrl = ogImage,
                options = options,
                needsBrowserExtraction = needsSniff,
                preferredSniffUrl = url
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

    private fun extractAllVideoUrls(html: String): List<String> {
        val found = LinkedHashSet<String>()
        val patterns = listOf(
            "\"video_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"playable_url_quality_hd\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"playable_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"browser_native_hd_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"browser_native_sd_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "\"contentUrl\"\\s*:\\s*\"(https:[^\"]+\\.mp4[^\"]*)\"",
            "<video[^>]+src=[\"'](https://[^\"']+)[\"']",
            "<source[^>]+src=[\"'](https://[^\"']+)[\"']",
            "(https://[^\"'\\s<>\\\\]+\\.mp4[^\"'\\s<>\\\\]*)"
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(html)
            while (m.find() && found.size < 6) {
                val raw = m.group(1).orEmpty()
                if (raw.startsWith("http") && !raw.contains("static.cdninstagram") && !raw.contains(".mp4.jpg")) {
                    found.add(raw)
                }
            }
        }
        return found.toList()
    }

    private fun extractEmbeddedImageUrl(html: String): List<String> {
        val found = LinkedHashSet<String>()
        val patterns = listOf(
            "\"display_url\"\\s*:\\s*\"(https:[^\"]+)\"",
            "class=\"EmbeddedMediaImage\"[^>]+src=\"(https://[^\"]+)\""
        )
        for (p in patterns) {
            val m = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(html)
            while (m.find() && found.size < 3) {
                val u = m.group(1).orEmpty()
                if (u.startsWith("http")) found.add(u)
            }
        }
        return found.toList()
    }

    private fun unescapeMediaUrl(raw: String): String {
        var s = decodeHtmlEntities(raw)
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
            .replace("\\u002f", "/")
            .replace("\\/", "/")
            .replace("\\u003d", "=")
            .replace("\\u003D", "=")
            .replace("\\\\u0026", "&")
            .trim()
        if (s.contains("%25")) {
            try {
                s = URLDecoder.decode(s, "UTF-8")
            } catch (_: Exception) {
            }
        }
        return s
    }

    private fun decodeHtmlEntities(s: String): String =
        s.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#x27;", "'")
            .replace("&#x2F;", "/")
            .replace("&#064;", "@")

    private fun approxSizeLabel(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(" · %.1f MB", mb) else String.format(" · %d KB", (bytes / 1024L).coerceAtLeast(1L))
    }

    fun getSafeCookie(url: String): String = try {
        CookieManager.getInstance().getCookie(url).orEmpty()
    } catch (_: Exception) {
        ""
    }

    fun enqueueDownload(
        context: Context,
        title: String,
        platform: String,
        option: SaverMediaOption
    ): String? {
        return try {
            val finalUrl = cleanStreamUrl(option.url)
            val safeName = title
                .replace(Regex("[^A-Za-z0-9._ -]"), "")
                .trim()
                .replace(Regex("\\s+"), "_")
                .take(42)
                .ifBlank { "TurboSaver_${System.currentTimeMillis()}" }
            val fileName = "${safeName}_${System.currentTimeMillis() % 10000}.${option.extension}"

            val request = DownloadManager.Request(Uri.parse(finalUrl)).apply {
                setTitle(title.take(64))
                setDescription("Saving $platform file via Turbo Saver")
                setMimeType(option.mimeType)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TurboSaver/$fileName")

                var hasUa = false
                var hasCookie = false
                option.headers.forEach { (k, v) ->
                    if (v.isNotBlank()) {
                        addRequestHeader(k, v)
                        if (k.equals("User-Agent", true)) hasUa = true
                        if (k.equals("Cookie", true)) hasCookie = true
                    }
                }
                if (!hasUa) {
                    addRequestHeader("User-Agent", DESKTOP_UA)
                }
                if (!hasCookie) {
                    val cookie = getSafeCookie(finalUrl)
                    if (cookie.isNotBlank()) addRequestHeader("Cookie", cookie)
                }
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            fileName
        } catch (_: Exception) {
            null
        }
    }
}
