package com.turbobrowser.app

import android.content.Context
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "New Tab",
    var url: String = "",
    val isIncognito: Boolean = false,
    val webView: WebView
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
        activeIndex = index
        tabs.forEachIndexed { idx, tab ->
            tab.webView.visibility = if (idx == activeIndex) View.VISIBLE else View.GONE
        }
    }

    fun closeTab(index: Int): Boolean {
        if (index !in tabs.indices) return false
        val removed = tabs.removeAt(index)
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
        switchTo(activeIndex)
        return false
    }

    fun closeAllTabs() {
        tabs.forEach {
            container.removeView(it.webView)
            it.webView.stopLoading()
            it.webView.destroy()
        }
        tabs.clear()
        activeIndex = -1
        createTab(initialUrl = "", isIncognito = false, switchToTab = true)
    }
}
