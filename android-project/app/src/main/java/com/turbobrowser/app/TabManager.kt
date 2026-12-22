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
    val isIncognito: Boolean = false,
    val webView: WebView,
    var previewBitmap: Bitmap? = null
)

class TabManager(
    private val context: Context,
    private val container: FrameLayout,
    private val webViewFactory: (isIncognito: Boolean) -> WebView
) {
    val tabs = mutableListOf<BrowserTab>()
    var activeIndex: Int = -1
        private set

    val activeTab: BrowserTab?
        get() = tabs.getOrNull(activeIndex)

    fun createTab(initialUrl: String = "", isIncognito: Boolean = false, switchToTab: Boolean = true): BrowserTab {
        captureActiveSnapshot()
        val webView = webViewFactory(isIncognito)
        webView.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        webView.visibility = View.GONE
        container.addView(webView)

        val tab = BrowserTab(
            title = if (isIncognito) "Private Tab" else "New Tab",
            url = initialUrl,
            isIncognito = isIncognito,
            webView = webView
        )
        tabs.add(tab)
        if (switchToTab || activeIndex == -1) {
            switchTo(tabs.lastIndex)
        }
        if (initialUrl.isNotBlank()) {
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
            container.removeView(it.webView)
            it.webView.stopLoading()
            it.webView.destroy()
        }
        tabs.clear()
        activeIndex = -1
        createTab(initialUrl = "", isIncognito = false, switchToTab = true)
    }

    /**
     * Captures a lightweight RGB_565 thumbnail bitmap of the active WebView
     * so the Recent-Apps horizontal tab carousel shows live page previews ultra fast.
     */
    fun captureActiveSnapshot() {
        val tab = activeTab ?: return
        if (tab.url.isBlank() || tab.url == "about:blank") {
            tab.previewBitmap?.recycle()
            tab.previewBitmap = null
            return
        }
        val w = tab.webView.width
        val h = tab.webView.height
        if (w <= 0 || h <= 0) return

        try {
            val scale = (360f / w.toFloat()).coerceAtMost(0.55f)
            val bmpW = (w * scale).toInt().coerceAtLeast(1)
            val bmpH = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            tab.webView.draw(canvas)
            tab.previewBitmap?.recycle()
            tab.previewBitmap = bitmap
        } catch (_: Exception) {
            // Keep existing snapshot safely if draw fails during resize
        }
    }
}
