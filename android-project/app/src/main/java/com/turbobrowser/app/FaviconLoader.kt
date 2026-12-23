package com.turbobrowser.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object FaviconLoader {

    private val cache = object : LruCache<String, Bitmap>(64) {}
    private val executor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hostOf(url: String): String {
        if (url.isBlank() || url == "about:blank") return ""
        return try {
            Uri.parse(url).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    fun brandColorFor(urlOrName: String): Int {
        val key = urlOrName.lowercase()
        return when {
            key.contains("youtube") || key.contains("youtu.be") -> Color.parseColor("#FF0000")
            key.contains("gmail") || key.contains("mail.google") -> Color.parseColor("#EA4335")
            key.contains("drive.google") -> Color.parseColor("#34A853")
            key.contains("docs.google") -> Color.parseColor("#4285F4")
            key.contains("calendar.google") || key.contains("calendar") -> Color.parseColor("#1A73E8")
            key.contains("maps.google") -> Color.parseColor("#34A853")
            key.contains("google") -> Color.parseColor("#4285F4")
            key.contains("github") -> Color.parseColor("#24292F")
            key.contains("wikipedia") -> Color.parseColor("#334155")
            key.contains("duckduckgo") -> Color.parseColor("#DE5833")
            key.contains("reddit") -> Color.parseColor("#FF4500")
            key.contains("instagram") -> Color.parseColor("#E1306C")
            key.contains("facebook") -> Color.parseColor("#1877F2")
            key.contains("whatsapp") -> Color.parseColor("#25D366")
            key.contains("cricbuzz") -> Color.parseColor("#009270")
            key.contains("amazon") -> Color.parseColor("#FF9900")
            key.contains("flipkart") -> Color.parseColor("#2874F0")
            key.contains("twitter") || key.contains("x.com") -> Color.parseColor("#0F172A")
            key.contains("telegram") -> Color.parseColor("#26A5E4")
            key.contains("discord") -> Color.parseColor("#5865F2")
            key.contains("vercel") -> Color.parseColor("#111827")
            key.contains("render") -> Color.parseColor("#0F172A")
            key.contains("netlify") -> Color.parseColor("#00A89B")
            key.contains("aistudio") -> Color.parseColor("#4285F4")
            key.contains("spotify") -> Color.parseColor("#1DB954")
            key.contains("netflix") -> Color.parseColor("#E50914")
            else -> {
                val palette = listOf(
                    "#3B82F6", "#6366F1", "#10B981", "#F59E0B",
                    "#EF4444", "#0EA5E9", "#8B5CF6", "#EC4899"
                )
                val idx = kotlin.math.abs(key.hashCode()) % palette.size
                Color.parseColor(palette[idx])
            }
        }
    }

    fun putCached(url: String, bitmap: Bitmap?) {
        val host = hostOf(url)
        if (host.isBlank() || bitmap == null || bitmap.isRecycled) return
        cache.put(host, bitmap)
    }

    fun getCached(url: String): Bitmap? {
        val host = hostOf(url)
        if (host.isBlank()) return null
        return cache.get(host)
    }

    fun loadInto(url: String, imageView: ImageView, onLoaded: ((Bitmap) -> Unit)? = null) {
        val host = hostOf(url)
        if (host.isBlank()) return

        imageView.tag = host
        val cached = cache.get(host)
        if (cached != null && !cached.isRecycled) {
            imageView.setImageBitmap(cached)
            onLoaded?.invoke(cached)
            return
        }

        executor.execute {
            val faviconUrl = "https://www.google.com/s2/favicons?sz=128&domain=$host"
            var bitmap: Bitmap? = null
            try {
                val conn = URL(faviconUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 4500
                conn.readTimeout = 4500
                conn.instanceFollowRedirects = true
                conn.connect()
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { input ->
                        bitmap = BitmapFactory.decodeStream(input)
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                bitmap = null
            }

            val finalBmp = bitmap
            if (finalBmp != null && !finalBmp.isRecycled) {
                cache.put(host, finalBmp)
                mainHandler.post {
                    if (imageView.tag == host) {
                        imageView.setImageBitmap(finalBmp)
                        onLoaded?.invoke(finalBmp)
                    }
                }
            }
        }
    }
}
