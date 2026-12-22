package com.turbobrowser.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var tabManager: TabManager

    private lateinit var urlInput: EditText
    private lateinit var pageProgress: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var homeScreen: View
    private lateinit var quickSitesContainer: LinearLayout
    private lateinit var btnTabs: Button
    private lateinit var btnBookmark: ImageButton
    private lateinit var btnBack: ImageButton
    private lateinit var btnForward: ImageButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = BrowserStore(this)

        urlInput = findViewById(R.id.urlInput)
        pageProgress = findViewById(R.id.pageProgress)
        webViewContainer = findViewById(R.id.webViewContainer)
        homeScreen = findViewById(R.id.homeScreen)
        quickSitesContainer = findViewById(R.id.quickSitesContainer)
        btnTabs = findViewById(R.id.btnTabs)
        btnBookmark = findViewById(R.id.btnBookmark)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)

        tabManager = TabManager(this, webViewContainer) { isIncognito ->
            createConfiguredWebView(isIncognito)
        }

        val initialIntentUrl = intent?.dataString.orEmpty()
        tabManager.createTab(initialUrl = initialIntentUrl, isIncognito = false)

        setupControls()
        renderQuickSites()
        syncUi()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackAction()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        stopBackgroundService()
    }

    override fun onStop() {
        super.onStop()
        val hasActivePage = !tabManager.activeTab?.url.isNullOrBlank() && tabManager.activeTab?.url != "about:blank"
        if (store.backgroundPlayEnabled && hasActivePage && !isFinishing) {
            startBackgroundServiceIfAllowed()
        }
    }

    override fun onDestroy() {
        stopBackgroundService()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingUrl = intent.dataString
        if (!incomingUrl.isNullOrBlank()) {
            tabManager.createTab(initialUrl = incomingUrl, isIncognito = false, switchToTab = true)
            syncUi()
        }
    }

    private fun startBackgroundServiceIfAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val serviceIntent = Intent(this, BackgroundPlayService::class.java)
            ContextCompat.startForegroundService(this, serviceIntent)
        } catch (_: Exception) {
        }
    }

    private fun stopBackgroundService() {
        try {
            stopService(Intent(this, BackgroundPlayService::class.java))
        } catch (_: Exception) {
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATIONS
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isIncognito: Boolean): WebView {
        val webView = BackgroundWebView(this) { store.backgroundPlayEnabled }
        val settings = webView.settings

        settings.javaScriptEnabled = true
        settings.domStorageEnabled = !isIncognito
        settings.databaseEnabled = !isIncognito
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = false

        // Critical: Allows target="_blank" and window.open() to stay INSIDE TurboBrowser
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = false

        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        if (store.desktopMode) {
            settings.userAgentString =
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        }

        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !isIncognito)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "http" || scheme == "https") {
                    return false
                }
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                    true
                } catch (_: Exception) {
                    true
                }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (store.adBlockEnabled && AdBlockEngine.shouldBlock(request)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null && !url.isNullOrBlank()) {
                    tab.url = url
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.VISIBLE
                    syncUi()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null && !url.isNullOrBlank()) {
                    tab.url = url
                    tab.title = view?.title?.ifBlank { url } ?: url
                    if (!tab.isIncognito) {
                        store.addHistory(tab.title, tab.url)
                    }
                }
                if (store.adBlockEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.GONE
                    syncUi()
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.progress = newProgress
                    pageProgress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null && !title.isNullOrBlank()) {
                    tab.title = title
                }
            }

            // Intercepts new tab links inside TurboBrowser AND blocks automatic pop-up ads
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (store.popupBlockEnabled && !isUserGesture) {
                    return false
                }
                val sourceIncognito = tabManager.tabs.find { it.webView === view }?.isIncognito ?: false
                val newTab = tabManager.createTab(initialUrl = "", isIncognito = sourceIncognito, switchToTab = true)
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = newTab.webView
                resultMsg.sendToTarget()
                syncUi()
                return true
            }
        }

        return webView
    }

    private fun setupControls() {
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener {
            tabManager.activeTab?.let {
                it.url = ""
                it.title = "New Tab"
                it.webView.loadUrl("about:blank")
            }
            syncUi()
        }

        findViewById<ImageButton>(R.id.btnReload).setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (active.url.isNotBlank()) active.webView.reload()
        }

        btnBookmark.setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (active.url.isBlank()) {
                Toast.makeText(this, "Open a website first to bookmark", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val saved = store.toggleBookmark(active.title, active.url)
            Toast.makeText(this, if (saved) "Bookmark saved" else "Bookmark removed", Toast.LENGTH_SHORT).show()
            syncUi()
        }

        btnBack.setOnClickListener { handleBackAction() }

        btnForward.setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (active.webView.canGoForward()) {
                active.webView.goForward()
                syncUi()
            }
        }

        findViewById<ImageButton>(R.id.btnNewTab).setOnClickListener {
            tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true)
            syncUi()
        }

        btnTabs.setOnClickListener { showTabsDialog() }
        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener { showBrowserMenu() }
        findViewById<Button>(R.id.btnAddSite).setOnClickListener { showAddSiteDialog() }

        urlInput.setOnEditorActionListener { _, actionId, event ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isGo) {
                navigateActiveTab(urlInput.text.toString())
                true
            } else {
                false
            }
        }
    }

    private fun navigateActiveTab(rawInput: String) {
        val target = resolveInputToUrl(rawInput)
        val active = tabManager.activeTab ?: tabManager.createTab()
        active.url = target
        active.webView.loadUrl(target)
        urlInput.clearFocus()
        syncUi()
    }

    private fun resolveInputToUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        if (trimmed.contains(".") && !trimmed.contains(" ")) return "https://$trimmed"
        return store.searchEngineUrl + URLEncoder.encode(trimmed, "UTF-8")
    }

    private fun handleBackAction() {
        val active = tabManager.activeTab ?: return
        if (active.url.isNotBlank() && active.webView.canGoBack()) {
            active.webView.goBack()
        } else if (active.url.isNotBlank()) {
            active.url = ""
            active.title = "New Tab"
            active.webView.loadUrl("about:blank")
        } else {
            finish()
        }
        syncUi()
    }

    private fun syncUi() {
        val active = tabManager.activeTab
        val hasUrl = !active?.url.isNullOrBlank() && active?.url != "about:blank"

        homeScreen.visibility = if (hasUrl) View.GONE else View.VISIBLE
        webViewContainer.visibility = if (hasUrl) View.VISIBLE else View.GONE

        urlInput.setText(if (hasUrl) active?.url else "")
        btnTabs.text = tabManager.tabs.size.toString()

        val saved = hasUrl && store.isBookmarked(active?.url.orEmpty())
        btnBookmark.setColorFilter(
            ContextCompat.getColor(this, if (saved) R.color.tb_accent else R.color.tb_text_secondary)
        )
        btnBack.alpha = if (hasUrl) 1f else 0.45f
        btnForward.alpha = if (active?.webView?.canGoForward() == true) 1f else 0.45f
    }

    private fun renderQuickSites() {
        quickSitesContainer.removeAllViews()
        val sites = store.getQuickSites()
        for (site in sites) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.tb_surface))
                setPadding(32, 24, 24, 24)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = 16
                layoutParams = params
                setOnClickListener { navigateActiveTab(site.url) }
            }

            val textStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textStack.addView(TextView(this).apply {
                text = site.name
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.tb_text_primary))
            })
            textStack.addView(TextView(this).apply {
                text = site.url
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.tb_text_secondary))
            })

            val deleteBtn = Button(this).apply {
                text = "Remove"
                textSize = 11f
                isAllCaps = false
                setOnClickListener {
                    val updated = store.getQuickSites().filterNot { it.id == site.id }
                    store.saveQuickSites(updated)
                    renderQuickSites()
                }
            }

            row.addView(textStack)
            row.addView(deleteBtn)
            quickSitesContainer.addView(row)
        }
    }

    private fun showAddSiteDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val nameInput = EditText(this).apply { hint = "Website name (e.g. Cricbuzz)" }
        val urlField = EditText(this).apply { hint = "URL (e.g. https://cricbuzz.com)" }
        layout.addView(nameInput)
        layout.addView(urlField)

        AlertDialog.Builder(this)
            .setTitle("Add Quick Site")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val rawUrl = urlField.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val updated = store.getQuickSites()
                    updated.add(0, QuickSite(UUID.randomUUID().toString(), name, normalized))
                    store.saveQuickSites(updated)
                    renderQuickSites()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTabsDialog() {
        val items = tabManager.tabs.mapIndexed { idx, tab ->
            val prefix = if (tab.isIncognito) "[Private] " else ""
            val activeMark = if (idx == tabManager.activeIndex) " (Active)" else ""
            "$prefix${tab.title}$activeMark"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Open Tabs (${tabManager.tabs.size})")
            .setItems(items) { _, which ->
                tabManager.switchTo(which)
                syncUi()
            }
            .setPositiveButton("+ New Tab") { _, _ ->
                tabManager.createTab(isIncognito = false, switchToTab = true)
                syncUi()
            }
            .setNeutralButton("Close Current") { _, _ ->
                tabManager.closeTab(tabManager.activeIndex)
                syncUi()
            }
            .setNegativeButton("Close All") { _, _ ->
                tabManager.closeAllTabs()
                syncUi()
            }
            .show()
    }

    private fun showBrowserMenu() {
        val adStatus = if (store.adBlockEnabled) "ON (${AdBlockEngine.blockedCount} blocked)" else "OFF"
        val popupStatus = if (store.popupBlockEnabled) "ON" else "OFF"
        val bgStatus = if (store.backgroundPlayEnabled) "ON" else "OFF"
        val desktopStatus = if (store.desktopMode) "ON" else "OFF"
        val options = arrayOf(
            "Bookmarks",
            "History",
            "New Private Tab",
            "Ad & Tracker Shield: $adStatus",
            "Pop-up Blocker: $popupStatus",
            "Background Play: $bgStatus",
            "Desktop Site: $desktopStatus",
            "Add Website Shortcut"
        )
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.app_name))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEntriesDialog("Bookmarks", store.getBookmarks(), isHistory = false)
                    1 -> showEntriesDialog("History", store.getHistory(), isHistory = true)
                    2 -> {
                        tabManager.createTab(isIncognito = true, switchToTab = true)
                        syncUi()
                    }
                    3 -> {
                        store.adBlockEnabled = !store.adBlockEnabled
                        Toast.makeText(
                            this,
                            "Ad Shield ${if (store.adBlockEnabled) "ON" else "OFF"} — reload page to apply",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    4 -> {
                        store.popupBlockEnabled = !store.popupBlockEnabled
                        Toast.makeText(
                            this,
                            "Pop-up Blocker ${if (store.popupBlockEnabled) "ON" else "OFF"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    5 -> {
                        store.backgroundPlayEnabled = !store.backgroundPlayEnabled
                        if (store.backgroundPlayEnabled) {
                            requestNotificationPermissionIfNeeded()
                        } else {
                            stopBackgroundService()
                        }
                        Toast.makeText(
                            this,
                            "Background Play ${if (store.backgroundPlayEnabled) "ON" else "OFF"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    6 -> {
                        store.desktopMode = !store.desktopMode
                        Toast.makeText(this, "Desktop mode updated — open a new tab or reload", Toast.LENGTH_SHORT).show()
                    }
                    7 -> showAddSiteDialog()
                }
            }
            .show()
    }

    private fun showEntriesDialog(title: String, entries: List<SavedEntry>, isHistory: Boolean) {
        if (entries.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("No items saved yet.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val labels = entries.map { "${it.title}\n${it.url}" }.toTypedArray()
        val builder = AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(labels) { _, which -> navigateActiveTab(entries[which].url) }
            .setPositiveButton("Close", null)
        if (isHistory) {
            builder.setNeutralButton("Clear All") { _, _ ->
                store.clearHistory()
                Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    companion object {
        private const val REQUEST_NOTIFICATIONS = 2001
    }
}
