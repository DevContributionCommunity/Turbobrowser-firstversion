package com.turbobrowser.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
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
        // Keep background tabs INVISIBLE (not GONE) so Chromium keeps them laid out & alive for chats/Gmail/OTP.
        webView.visibility = View.INVISIBLE
        webView.isEnabled = false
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
        applyContainerVisibility()
    }

    fun applyContainerVisibility() {
        tabs.forEachIndexed { idx, tab ->
            if (tab.webView.parent === container) {
                val isCurrent = idx == activeIndex
                tab.webView.visibility = if (isCurrent) View.VISIBLE else View.INVISIBLE
                tab.webView.isEnabled = isCurrent
                if (isCurrent) {
                    tab.webView.bringToFront()
                }
            }
        }
    }

    fun mountWebViewInto(tab: BrowserTab, targetParent: FrameLayout) {
        if (tab.webView.parent !== targetParent) {
            (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
            targetParent.addView(
                tab.webView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        tab.webView.visibility = View.VISIBLE
        tab.webView.isEnabled = true
        tab.webView.isFocusable = true
        tab.webView.isFocusableInTouchMode = true
        try {
            tab.webView.onResume()
        } catch (_: Exception) {
        }
        tab.webView.requestLayout()
    }

    fun restoreWebViewToContainer(tab: BrowserTab) {
        if (tab.webView.parent === container) return
        if (tab.url.isNotBlank() && tab.url != "about:blank") {
            captureSnapshotFor(tab)
        }
        (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
        container.addView(
            tab.webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        applyContainerVisibility()
    }

    fun restoreAllWebViewsToContainer() {
        var changed = false
        tabs.forEach { tab ->
            if (tab.webView.parent !== container) {
                if (tab.url.isNotBlank() && tab.url != "about:blank") {
                    captureSnapshotFor(tab)
                }
                (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
                container.addView(
                    tab.webView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                changed = true
            }
        }
        if (changed) {
            applyContainerVisibility()
        }
    }

    fun closeTab(index: Int): Boolean {
        if (index !in tabs.indices) return false
        val removed = tabs.removeAt(index)
        removed.previewBitmap = null
        removed.faviconBitmap = null
        (removed.webView.parent as? ViewGroup)?.removeView(removed.webView)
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
        applyContainerVisibility()
        return false
    }

    fun closeAllTabs() {
        tabs.forEach {
            it.previewBitmap = null
            it.faviconBitmap = null
            (it.webView.parent as? ViewGroup)?.removeView(it.webView)
            it.webView.stopLoading()
            it.webView.destroy()
        }
        tabs.clear()
        activeIndex = -1
        createTab(initialUrl = "", isIncognito = false, switchToTab = true)
    }

    /**
     * Captures a live WebView snapshot safely without prematurely recycling a bitmap
     * that a RecyclerView ImageView might still be drawing on the current frame.
     */
    fun captureActiveSnapshot() {
        val tab = activeTab ?: return
        if (tab.showingHome) return
        captureSnapshotFor(tab)
    }

    fun captureSnapshotFor(tab: BrowserTab): Boolean {
        if (tab.url.isBlank() || tab.url == "about:blank") return false
        val w = tab.webView.width
        val h = tab.webView.height
        if (w <= 0 || h <= 0) return false

        return try {
            val scale = (380f / w.toFloat()).coerceAtMost(0.58f)
            val bmpW = (w * scale).toInt().coerceAtLeast(1)
            val bmpH = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            tab.webView.draw(canvas)
            tab.previewBitmap = bitmap
            true
        } catch (_: Exception) {
            false
        }
    }
}
