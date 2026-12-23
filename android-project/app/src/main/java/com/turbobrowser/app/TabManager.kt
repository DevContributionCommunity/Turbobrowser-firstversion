package com.turbobrowser.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "New Tab",
    var url: String = "",
    var showingHome: Boolean = true,
    val isIncognito: Boolean = false,
    val profileId: String = "default",
    val profileLabel: String = "",
    var isDesktopMode: Boolean = false,
    val webView: WebView,
    var previewBitmap: Bitmap? = null,
    var faviconBitmap: Bitmap? = null
)

class TabManager(
    private val context: Context,
    private val container: FrameLayout,
    private val webViewFactory: (isIncognito: Boolean, profileId: String) -> WebView
) {
    val tabs = mutableListOf<BrowserTab>()
    var activeIndex: Int = -1
        private set

    val activeTab: BrowserTab?
        get() = tabs.getOrNull(activeIndex)

    fun createTab(
        initialUrl: String = "",
        isIncognito: Boolean = false,
        switchToTab: Boolean = true,
        profileId: String = "default",
        profileLabel: String = "",
        initialDesktopMode: Boolean = false
    ): BrowserTab {
        captureActiveSnapshot()
        val hasRealUrl = initialUrl.isNotBlank() && initialUrl != "about:blank"
        val webView = webViewFactory(isIncognito, profileId)
        webView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        webView.visibility = View.GONE
        container.addView(webView)

        val tab = BrowserTab(
            title = if (hasRealUrl) FaviconLoader.hostOf(initialUrl).ifBlank { "Loading..." } else if (isIncognito) "Private Tab" else "New Tab",
            url = if (hasRealUrl) initialUrl else "",
            showingHome = !hasRealUrl,
            isIncognito = isIncognito,
            profileId = profileId.ifBlank { "default" },
            profileLabel = profileLabel,
            isDesktopMode = initialDesktopMode,
            webView = webView
        )
        tabs.add(tab)
        if (switchToTab || activeIndex == -1) {
            switchTo(tabs.lastIndex)
        }
        if (hasRealUrl) {
            webView.loadUrl(initialUrl)
        }
        return tab
    }

    fun switchTo(index: Int) {
        if (index !in tabs.indices) return
        if (activeIndex != index) {
            captureActiveSnapshot()
        }
        activeIndex = index
        tabs.forEachIndexed { idx, tab ->
            tab.webView.visibility = if (idx == activeIndex) View.VISIBLE else View.GONE
        }
    }

    fun closeTab(index: Int): Boolean {
        if (index !in tabs.indices) return false
        val removed = tabs.removeAt(index)
        removed.previewBitmap?.recycle()
        removed.previewBitmap = null
        removed.faviconBitmap = null
        container.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()

        if (tabs.isEmpty()) {
            activeIndex = -1
            createTab(initialUrl = "", isIncognito = false, switchToTab = true)
            return true
        }
        activeIndex = when {
            activeIndex >= tabs.size -> tabs.lastIndex
            activeIndex > index -> activeIndex - 1
            else -> activeIndex
        }
        tabs.forEachIndexed { idx, tab ->
            tab.webView.visibility = if (idx == activeIndex) View.VISIBLE else View.GONE
        }
        return false
    }

    fun closeAllTabs() {
        tabs.forEach {
            it.previewBitmap?.recycle()
            it.previewBitmap = null
            it.faviconBitmap = null
            container.removeView(it.webView)
            it.webView.stopLoading()
            it.webView.destroy()
        }
        tabs.clear()
        activeIndex = -1
        createTab(initialUrl = "", isIncognito = false, switchToTab = true)
    }

    /**
     * Captures a live WebView snapshot safely. Keeps the last good snapshot even
     * when the user toggles back to Home so cards never turn blank or show about:blank.
     */
    fun captureActiveSnapshot() {
        val tab = activeTab ?: return
        if (tab.showingHome || tab.url.isBlank() || tab.url == "about:blank") return
        val w = tab.webView.width
        val h = tab.webView.height
        if (w <= 0 || h <= 0) return

        try {
            val scale = (380f / w.toFloat()).coerceAtMost(0.58f)
            val bmpW = (w * scale).toInt().coerceAtLeast(1)
            val bmpH = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            tab.webView.draw(canvas)
            tab.previewBitmap?.recycle()
            tab.previewBitmap = bitmap
        } catch (_: Exception) {
            // Preserve existing snapshot cleanly on transient draw errors
        }
    }
}
