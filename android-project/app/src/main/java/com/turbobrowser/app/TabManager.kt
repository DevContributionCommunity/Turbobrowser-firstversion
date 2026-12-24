package com.turbobrowser.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebView
import android.widget.FrameLayout
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "New Tab",
    var url: String = "",
    var pendingUrl: String = "",
    var showingHome: Boolean = true,
    val isIncognito: Boolean = false,
    val profileId: String = "default",
    val profileLabel: String = "",
    var isDesktopMode: Boolean = false,
    val webView: WebView,
    var previewBitmap: Bitmap? = null,
    var faviconBitmap: Bitmap? = null,
    var lastUsedAt: Long = System.currentTimeMillis(),
    var isHibernated: Boolean = false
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
        initialDesktopMode: Boolean = false,
        initialTitle: String = "",
        initialShowingHome: Boolean? = null,
        loadImmediately: Boolean = true,
        tabId: String = UUID.randomUUID().toString()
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

        val resolvedTitle = when {
            initialTitle.isNotBlank() && initialTitle != "about:blank" -> initialTitle
            hasRealUrl -> FaviconLoader.hostOf(initialUrl).ifBlank { "Loading..." }
            isIncognito -> "Private Tab"
            else -> "New Tab"
        }

        val tab = BrowserTab(
            id = tabId,
            title = resolvedTitle,
            url = if (hasRealUrl) initialUrl else "",
            pendingUrl = if (hasRealUrl && !loadImmediately) initialUrl else "",
            showingHome = initialShowingHome ?: !hasRealUrl,
            isIncognito = isIncognito,
            profileId = profileId.ifBlank { "default" },
            profileLabel = profileLabel,
            isDesktopMode = initialDesktopMode,
            webView = webView
        )
        tabs.add(tab)
        if (switchToTab) {
            switchTo(tabs.lastIndex)
        } else if (activeIndex == -1) {
            activeIndex = tabs.lastIndex
            applyContainerVisibility()
        }
        val isBuiltInApp = BrowserStore.isBuiltInAppUrl(initialUrl)
        if (hasRealUrl && loadImmediately && !isBuiltInApp) {
            webView.loadUrl(initialUrl)
        }
        return tab
    }

    fun findBuiltInAppTabIndex(appUri: String): Int =
        tabs.indexOfFirst {
            it.url.equals(appUri, ignoreCase = true) ||
                it.pendingUrl.equals(appUri, ignoreCase = true)
        }

    fun findYtMusicTabIndex(): Int = findBuiltInAppTabIndex(BrowserStore.APP_URI_YT_MUSIC)

    fun ensureLoaded(tab: BrowserTab) {
        val deferred = tab.pendingUrl
        if (deferred.isNotBlank() && deferred != "about:blank") {
            if (BrowserStore.isBuiltInAppUrl(deferred)) {
                tab.pendingUrl = ""
                tab.isHibernated = false
                return
            }
            tab.pendingUrl = ""
            tab.isHibernated = false
            tab.lastUsedAt = System.currentTimeMillis()
            tab.webView.loadUrl(deferred)
        }
    }

    private fun isLivePriorityTab(tab: BrowserTab): Boolean {
        val u = (tab.url.ifBlank { tab.pendingUrl }).lowercase()
        return u.contains("whatsapp") ||
            u.contains("mail.google") ||
            u.contains("gmail") ||
            u.contains("telegram") ||
            u.contains("discord") ||
            u.contains("slack") ||
            u.contains("messages.google") ||
            u.contains("outlook")
    }

    /**
     * Keeps active, most recent, and chat/mail/OTP tabs warm in memory.
     * When 50-100+ tabs are open, hibernates the oldest idle renderer pages cleanly
     * while preserving their URL, title, favicon, and preview screenshot.
     */
    fun hibernateIdleTabsIfNeeded(maxWarmTabs: Int = 10) {
        val warmCandidates = tabs.filterIndexed { idx, tab ->
            idx != activeIndex &&
                !tab.isIncognito &&
                !tab.isHibernated &&
                tab.pendingUrl.isBlank() &&
                tab.url.isNotBlank() &&
                tab.url != "about:blank" &&
                !BrowserStore.isBuiltInAppUrl(tab.url) &&
                !isLivePriorityTab(tab)
        }
        val currentWarmCount = tabs.count {
            !it.isHibernated && it.pendingUrl.isBlank() && it.url.isNotBlank() && it.url != "about:blank"
        }
        val excess = currentWarmCount - maxWarmTabs
        if (excess <= 0) return

        warmCandidates
            .sortedBy { it.lastUsedAt }
            .take(excess)
            .forEach { idle ->
                idle.pendingUrl = idle.url
                idle.isHibernated = true
                try {
                    idle.webView.stopLoading()
                    idle.webView.loadUrl("about:blank")
                } catch (_: Exception) {
                }
            }
    }

    fun exportPersistableTabs(): Pair<List<SavedTabState>, Int> {
        val out = mutableListOf<SavedTabState>()
        var mappedActive = 0
        tabs.forEachIndexed { idx, tab ->
            if (tab.isIncognito) return@forEachIndexed
            val effectiveUrl = tab.url.ifBlank { tab.pendingUrl }
            if (idx == activeIndex) {
                mappedActive = out.size
            }
            out.add(
                SavedTabState(
                    id = tab.id,
                    title = tab.title,
                    url = effectiveUrl,
                    profileId = tab.profileId,
                    profileLabel = tab.profileLabel,
                    isDesktopMode = tab.isDesktopMode,
                    showingHome = tab.showingHome
                )
            )
        }
        return Pair(out, mappedActive.coerceIn(0, (out.size - 1).coerceAtLeast(0)))
    }

    fun restoreTabs(saved: List<SavedTabState>, savedActiveIndex: Int): Boolean {
        if (saved.isEmpty()) return false
        val targetIdx = savedActiveIndex.coerceIn(0, saved.lastIndex)
        saved.forEachIndexed { idx, item ->
            val isTarget = idx == targetIdx
            val hasRealUrl = item.url.isNotBlank() && item.url != "about:blank"
            createTab(
                initialUrl = item.url,
                isIncognito = false,
                switchToTab = isTarget,
                profileId = item.profileId,
                profileLabel = item.profileLabel,
                initialDesktopMode = item.isDesktopMode,
                initialTitle = item.title,
                initialShowingHome = if (hasRealUrl && !BrowserStore.isBuiltInAppUrl(item.url)) item.showingHome else true,
                // Load active tab immediately (if not showing Home or if it has a URL),
                // lazily defer inactive tabs so 20+ saved tabs restore instantly!
                loadImmediately = isTarget && hasRealUrl && !BrowserStore.isBuiltInAppUrl(item.url),
                tabId = item.id.ifBlank { UUID.randomUUID().toString() }
            )
        }
        switchTo(targetIdx)
        return true
    }

    fun switchTo(index: Int) {
        if (index !in tabs.indices) return
        if (activeIndex != index) {
            captureActiveSnapshot()
        }
        activeIndex = index
        val current = tabs[index]
        current.lastUsedAt = System.currentTimeMillis()
        ensureLoaded(current)
        applyContainerVisibility()
        hibernateIdleTabsIfNeeded()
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
        ensureLoaded(tab)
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
        if (tab.url.isNotBlank() && tab.url != "about:blank" && tab.webView.visibility == View.VISIBLE) {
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
                if (tab.url.isNotBlank() && tab.url != "about:blank" && tab.webView.visibility == View.VISIBLE) {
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
     * Checks a 5x5 grid of pixels to detect blank/solid white, grey, or black frames
     * returned when a hardware-accelerated WebView hasn't painted into a software canvas.
     */
    private fun isBlankOrSolid(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return true
        val cols = 5
        val rows = 5
        var minR = 255
        var maxR = 0
        var minG = 255
        var maxG = 0
        var minB = 255
        var maxB = 0
        for (ry in 0 until rows) {
            val y = ((ry + 0.5f) * h / rows).toInt().coerceIn(0, h - 1)
            for (rx in 0 until cols) {
                val x = ((rx + 0.5f) * w / cols).toInt().coerceIn(0, w - 1)
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                if (r < minR) minR = r
                if (r > maxR) maxR = r
                if (g < minG) minG = g
                if (g > maxG) maxG = g
                if (b < minB) minB = b
                if (b > maxB) maxB = b
            }
        }
        val spread = maxOf(maxR - minR, maxG - minG, maxB - minB)
        return spread < 10
    }

    /**
     * Captures the REAL GPU-composited pixels of a visible WebView using PixelCopy (API 26+)
     * so big cards and mini strip thumbnails always match what the user sees — never solid blank boxes.
     */
    fun captureViewWithPixelCopy(
        window: Window,
        targetView: View,
        tab: BrowserTab,
        handler: Handler,
        onDone: (Bitmap?) -> Unit
    ) {
        if (tab.url.isBlank() || tab.url == "about:blank" || BrowserStore.isBuiltInAppUrl(tab.url)) {
            onDone(null)
            return
        }
        if (targetView.visibility != View.VISIBLE || !targetView.isShown) {
            onDone(null)
            return
        }
        val vw = targetView.width
        val vh = targetView.height
        val decor = window.decorView
        if (vw < 40 || vh < 40 || decor.width < 40 || decor.height < 40) {
            onDone(null)
            return
        }

        val loc = IntArray(2)
        targetView.getLocationInWindow(loc)
        val rawLeft = loc[0]
        val rawTop = loc[1]
        val rawRight = rawLeft + vw
        val rawBottom = rawTop + vh

        val clampedLeft = rawLeft.coerceIn(0, decor.width)
        val clampedTop = rawTop.coerceIn(0, decor.height)
        val clampedRight = rawRight.coerceIn(0, decor.width)
        val clampedBottom = rawBottom.coerceIn(0, decor.height)

        val visW = clampedRight - clampedLeft
        val visH = clampedBottom - clampedTop
        // Ignore tiny sliver peeks at the screen edge so mini cards don't capture cropped strips
        if (visW < (vw * 0.65f).toInt() || visH < (vh * 0.55f).toInt()) {
            onDone(null)
            return
        }

        val scale = (360f / visW.toFloat()).coerceAtMost(0.55f)
        val bmpW = (visW * scale).toInt().coerceAtLeast(1)
        val bmpH = (visH * scale).toInt().coerceAtLeast(1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val dest = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val srcRect = Rect(clampedLeft, clampedTop, clampedRight, clampedBottom)
                PixelCopy.request(window, srcRect, dest, { result ->
                    if (result == PixelCopy.SUCCESS && !isBlankOrSolid(dest)) {
                        tab.previewBitmap = dest
                        onDone(dest)
                    } else {
                        onDone(null)
                    }
                }, handler)
                return
            } catch (_: Exception) {
                // Fall through to software capture guard below
            }
        }

        val ok = captureSnapshotFor(tab)
        onDone(if (ok) tab.previewBitmap else null)
    }

    /**
     * Captures a live WebView snapshot safely without prematurely recycling a bitmap
     * and WITHOUT ever overwriting a good screenshot with a blank/solid frame.
     */
    fun captureActiveSnapshot() {
        val tab = activeTab ?: return
        if (tab.showingHome) return
        captureSnapshotFor(tab)
    }

    fun captureSnapshotFor(tab: BrowserTab): Boolean {
        if (tab.url.isBlank() || tab.url == "about:blank" || BrowserStore.isBuiltInAppUrl(tab.url)) return false
        // CRITICAL: Never draw an INVISIBLE Chromium WebView — it paints solid blank white/grey frames!
        if (tab.webView.visibility != View.VISIBLE) return false
        val w = tab.webView.width
        val h = tab.webView.height
        if (w <= 0 || h <= 0) return false

        return try {
            val scale = (360f / w.toFloat()).coerceAtMost(0.55f)
            val bmpW = (w * scale).toInt().coerceAtLeast(1)
            val bmpH = (h * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            tab.webView.draw(canvas)
            if (isBlankOrSolid(bitmap)) {
                false
            } else {
                tab.previewBitmap = bitmap
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
