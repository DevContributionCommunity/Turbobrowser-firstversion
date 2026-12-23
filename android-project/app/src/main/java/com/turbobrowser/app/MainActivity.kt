package com.turbobrowser.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.text.TextUtils
import android.view.ActionMode
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var tabManager: TabManager

    private lateinit var urlInput: EditText
    private lateinit var urlInputContainer: LinearLayout
    private lateinit var btnReload: ImageButton
    private lateinit var pageProgress: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var homeScreen: View
    private lateinit var quickSitesContainer: LinearLayout
    private lateinit var bottomDockOuter: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var btnTabs: Button
    private lateinit var dockHoldProgress: View
    private lateinit var dockHoldHint: TextView

    // Recent-Apps Style Horizontal Tab Carousel
    private lateinit var recentsOverlay: FrameLayout
    private lateinit var recentsTitle: TextView
    private lateinit var recentsRecyclerView: RecyclerView
    private lateinit var recentsAdapter: RecentsCarouselAdapter
    private lateinit var recentsCloseAllBtn: ImageButton
    private lateinit var recentsPrivateBtn: Button
    private lateinit var recentsNewTabBtn: Button
    private val uiHandler = Handler(Looper.getMainLooper())
    private var isRecentsOpen = false
    private var dockHoldActive = false
    private var dockSwipeCandidate = false
    private var dockHoldTriggered = false
    private var dockDownRawX = 0f
    private var dockDownRawY = 0f
    private var dockDownTime = 0L
    private var dockHoldSecondsLeft = 4
    private val dockLocation = IntArray(2)
    private val dockRect = android.graphics.Rect()

    private val dockHoldShowRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldSecondsLeft = 4
        dockHoldHint.text = "Hold for tabs · ${dockHoldSecondsLeft}s"
        dockHoldHint.visibility = View.VISIBLE
        dockHoldProgress.pivotX = 0f
        dockHoldProgress.scaleX = 0f
        dockHoldProgress.alpha = 1f
        dockHoldProgress.animate()
            .scaleX(1f)
            .setDuration(HOLD_OPEN_TABS_MS - HOLD_VISUAL_DELAY_MS)
            .setInterpolator(LinearInterpolator())
            .start()
    }

    private val dockCountdownRunnable = object : Runnable {
        override fun run() {
            if (!dockHoldActive || isRecentsOpen) return
            dockHoldSecondsLeft = (dockHoldSecondsLeft - 1).coerceAtLeast(1)
            dockHoldHint.text = "Hold for tabs · ${dockHoldSecondsLeft}s"
            if (dockHoldSecondsLeft > 1) {
                uiHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val dockHoldTriggerRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldTriggered = true
        dockHoldActive = false
        dockSwipeCandidate = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
        uiHandler.removeCallbacks(dockCountdownRunnable)
        dockHoldHint.visibility = View.GONE
        dockHoldProgress.animate().cancel()
        dockHoldProgress.alpha = 0f
        dockHoldProgress.scaleX = 0f

        // Cancel every active child touch/ripple/long-press immediately
        val cancelEvent = MotionEvent.obtain(
            dockDownTime,
            android.os.SystemClock.uptimeMillis(),
            MotionEvent.ACTION_CANCEL,
            dockDownRawX,
            dockDownRawY,
            0
        )
        super.dispatchTouchEvent(cancelEvent)
        cancelEvent.recycle()

        urlInput.clearFocus()
        urlInput.isCursorVisible = false
        hideSoftKeyboard()
        bottomBar.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        openRecentsOverlay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = BrowserStore(this)

        urlInput = findViewById(R.id.urlInput)
        urlInputContainer = findViewById(R.id.urlInputContainer)
        btnReload = findViewById(R.id.btnReload)
        pageProgress = findViewById(R.id.pageProgress)
        webViewContainer = findViewById(R.id.webViewContainer)
        homeScreen = findViewById(R.id.homeScreen)
        quickSitesContainer = findViewById(R.id.quickSitesContainer)
        bottomDockOuter = findViewById(R.id.bottomDockOuter)
        bottomBar = findViewById(R.id.bottomBar)
        btnTabs = findViewById(R.id.btnTabs)
        dockHoldProgress = findViewById(R.id.dockHoldProgress)
        dockHoldHint = findViewById(R.id.dockHoldHint)

        recentsOverlay = findViewById(R.id.recentsOverlay)
        recentsTitle = findViewById(R.id.recentsTitle)
        recentsRecyclerView = findViewById(R.id.recentsRecyclerView)
        recentsCloseAllBtn = findViewById(R.id.btnRecentsCloseAll)
        recentsPrivateBtn = findViewById(R.id.btnRecentsPrivate)
        recentsNewTabBtn = findViewById(R.id.btnRecentsNewTab)

        styleDockAndRecentsChrome()

        tabManager = TabManager(this, webViewContainer) { isIncognito ->
            createConfiguredWebView(isIncognito)
        }

        val initialIntentUrl = intent?.dataString.orEmpty()
        tabManager.createTab(initialUrl = initialIntentUrl, isIncognito = false)

        setupRecentsCarousel()
        setupControls()
        renderQuickSites()
        syncUi()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isRecentsOpen) {
                    closeRecentsOverlay()
                } else {
                    handleBackAction()
                }
            }
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun styleDockAndRecentsChrome() {
        val accentColor = ContextCompat.getColor(this, R.color.tb_accent)

        bottomBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(28).toFloat()
            setColor(ContextCompat.getColor(this@MainActivity, R.color.tb_surface))
            setStroke(dp(1), ContextCompat.getColor(this@MainActivity, R.color.tb_border))
        }

        urlInputContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(ContextCompat.getColor(this@MainActivity, R.color.tb_surface_elevated))
        }

        btnTabs.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(9).toFloat()
            setColor(Color.TRANSPARENT)
            setStroke(dp(2), ContextCompat.getColor(this@MainActivity, R.color.tb_text_primary))
        }

        recentsCloseAllBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#3DFFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }

        recentsPrivateBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#2A7C3AED"))
            setStroke(dp(1), Color.parseColor("#55A78BFA"))
        }

        recentsNewTabBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(accentColor)
        }

        dockHoldHint.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(Color.parseColor("#E6131A26"))
            setStroke(dp(1), Color.parseColor("#5538BDF8"))
        }

        dockHoldProgress.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(2).toFloat()
            setColor(accentColor)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupRecentsCarousel() {
        val layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentsRecyclerView.layoutManager = layoutManager

        val screenW = resources.displayMetrics.widthPixels
        val cardW = (screenW * 0.72f).toInt()
        val sidePad = ((screenW - cardW) / 2).coerceAtLeast(dp(20))
        recentsRecyclerView.setPadding(sidePad, 0, sidePad, 0)

        val snapHelper = PagerSnapHelper()
        snapHelper.attachToRecyclerView(recentsRecyclerView)

        recentsAdapter = RecentsCarouselAdapter(
            cardWidth = cardW,
            onSelectTab = { index ->
                val tab = tabManager.tabs.getOrNull(index)
                tabManager.switchTo(index)
                // Tapping a card that has a website opens directly back into the live site!
                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                    tab.showingHome = false
                }
                syncUi()
                closeRecentsOverlay()
            },
            onCloseTab = { index ->
                tabManager.closeTab(index)
                recentsTitle.text = "Open Tabs (${tabManager.tabs.size})"
                recentsAdapter.notifyDataSetChanged()
                syncUi()
            }
        )
        recentsRecyclerView.adapter = recentsAdapter

        recentsRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                applyCarouselScale(recyclerView)
            }
        })

        findViewById<Button>(R.id.btnRecentsDone).setOnClickListener {
            closeRecentsOverlay()
        }

        recentsCloseAllBtn.setOnClickListener {
            tabManager.closeAllTabs()
            syncUi()
            closeRecentsOverlay()
            Toast.makeText(this, "All tabs closed", Toast.LENGTH_SHORT).show()
        }

        recentsNewTabBtn.setOnClickListener {
            tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true)
            syncUi()
            closeRecentsOverlay()
        }

        recentsPrivateBtn.setOnClickListener {
            tabManager.createTab(initialUrl = "", isIncognito = true, switchToTab = true)
            syncUi()
            closeRecentsOverlay()
        }

        // Completely block native Android floating Paste / Clipboard / AI Creation / Selection popups
        val noOpActionMode = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
            override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
            override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
            override fun onDestroyActionMode(mode: ActionMode?) = Unit
        }
        urlInput.isLongClickable = false
        urlInput.setTextIsSelectable(false)
        urlInput.isCursorVisible = false
        urlInput.customSelectionActionModeCallback = noOpActionMode
        urlInput.customInsertionActionModeCallback = noOpActionMode
        urlInput.setOnLongClickListener { true }
        urlInput.setOnFocusChangeListener { _, hasFocus ->
            urlInput.isCursorVisible = hasFocus
        }

        // Dedicated touch handler for the Search/URL bar:
        // Returns true on ACTION_DOWN so Android's EditText cursor/handle/Paste menu NEVER triggers while holding.
        // Clean short tap opens the keyboard; Activity.dispatchTouchEvent handles the 4s hold everywhere on the dock.
        urlInput.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> true
                MotionEvent.ACTION_MOVE -> true
                MotionEvent.ACTION_UP -> {
                    if (!dockHoldTriggered) {
                        val movedX = abs(event.rawX - dockDownRawX)
                        val movedY = abs(event.rawY - dockDownRawY)
                        if (movedX <= dp(24) && movedY <= dp(24)) {
                            urlInput.requestFocus()
                            urlInput.isCursorVisible = true
                            urlInput.setSelection(urlInput.text?.length ?: 0)
                            showSoftKeyboard()
                        }
                    }
                    true
                }
                else -> true
            }
        }

        // Normal short tap on Tabs count opens Recent Tabs instantly
        btnTabs.setOnClickListener {
            openRecentsOverlay()
        }
    }

    private fun startDockHold(rawX: Float, rawY: Float, downTime: Long) {
        cancelDockHold()
        dockHoldTriggered = false
        dockHoldActive = true
        dockDownRawX = rawX
        dockDownRawY = rawY
        dockDownTime = downTime
        uiHandler.postDelayed(dockHoldShowRunnable, HOLD_VISUAL_DELAY_MS)
        uiHandler.postDelayed(dockCountdownRunnable, 1000L)
        uiHandler.postDelayed(dockHoldTriggerRunnable, HOLD_OPEN_TABS_MS)
    }

    private fun cancelDockHold() {
        dockHoldActive = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
        uiHandler.removeCallbacks(dockCountdownRunnable)
        uiHandler.removeCallbacks(dockHoldTriggerRunnable)
        if (::dockHoldHint.isInitialized) dockHoldHint.visibility = View.GONE
        if (::dockHoldProgress.isInitialized) {
            dockHoldProgress.animate().cancel()
            dockHoldProgress.alpha = 0f
            dockHoldProgress.scaleX = 0f
        }
    }

    private fun isInsideBottomDock(rawX: Float, rawY: Float): Boolean {
        if (!::bottomDockOuter.isInitialized || bottomDockOuter.visibility != View.VISIBLE) return false
        bottomDockOuter.getLocationOnScreen(dockLocation)
        dockRect.set(
            dockLocation[0],
            dockLocation[1] - dp(8),
            dockLocation[0] + bottomDockOuter.width,
            dockLocation[1] + bottomDockOuter.height + dp(8)
        )
        return dockRect.contains(rawX.toInt(), rawY.toInt())
    }

    /**
     * Intercepts ALL touches at the Activity level BEFORE any child view sees them.
     * Guarantees that holding ANYWHERE on the bottom nav dock (Home, Search bar, Refresh, Tabs, Menu,
     * gaps, or outer margins) for 4 seconds ALWAYS opens the Recent Tabs switcher — no exceptions.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!isRecentsOpen) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isInsideBottomDock(ev.rawX, ev.rawY)) {
                        dockSwipeCandidate = true
                        startDockHold(ev.rawX, ev.rawY, ev.downTime)
                    } else {
                        dockSwipeCandidate = false
                        cancelDockHold()
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dockHoldActive) {
                        val moved = abs(ev.rawX - dockDownRawX) > dp(48) ||
                            abs(ev.rawY - dockDownRawY) > dp(48)
                        if (moved) cancelDockHold()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val wasTriggered = dockHoldTriggered
                    val wasSwipeCandidate = dockSwipeCandidate
                    dockSwipeCandidate = false
                    cancelDockHold()
                    if (wasTriggered) {
                        dockHoldTriggered = false
                        return true
                    }
                    if (wasSwipeCandidate) {
                        val deltaX = ev.rawX - dockDownRawX
                        val deltaY = ev.rawY - dockDownRawY
                        if (abs(deltaX) > dp(64) && abs(deltaX) > abs(deltaY) * 1.4f && tabManager.tabs.size > 1) {
                            val cancelEvent = MotionEvent.obtain(
                                dockDownTime,
                                ev.eventTime,
                                MotionEvent.ACTION_CANCEL,
                                ev.rawX,
                                ev.rawY,
                                0
                            )
                            super.dispatchTouchEvent(cancelEvent)
                            cancelEvent.recycle()

                            val nextIdx = if (deltaX < 0) {
                                (tabManager.activeIndex + 1) % tabManager.tabs.size
                            } else {
                                (tabManager.activeIndex - 1 + tabManager.tabs.size) % tabManager.tabs.size
                            }
                            bottomBar.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            tabManager.switchTo(nextIdx)
                            syncUi()
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    dockSwipeCandidate = false
                    cancelDockHold()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun showSoftKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(urlInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideSoftKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(urlInput.windowToken, 0)
    }

    private fun applyCarouselScale(recyclerView: RecyclerView) {
        val centerX = recyclerView.width / 2f
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val childCenter = (child.left + child.right) / 2f
            val dist = abs(centerX - childCenter) / recyclerView.width.coerceAtLeast(1)
            val scale = (1f - dist * 0.24f).coerceIn(0.86f, 1f)
            val alpha = (1f - dist * 0.45f).coerceIn(0.70f, 1f)
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = alpha
        }
    }

    private fun openRecentsOverlay() {
        tabManager.captureActiveSnapshot()
        recentsTitle.text = "Open Tabs (${tabManager.tabs.size})"
        recentsAdapter.notifyDataSetChanged()
        recentsOverlay.alpha = 0f
        recentsOverlay.visibility = View.VISIBLE
        recentsOverlay.animate().alpha(1f).setDuration(170).start()
        isRecentsOpen = true

        val target = tabManager.activeIndex.coerceAtLeast(0)
        recentsRecyclerView.scrollToPosition(target)
        recentsRecyclerView.post {
            applyCarouselScale(recentsRecyclerView)
        }
    }

    private fun closeRecentsOverlay() {
        recentsOverlay.animate().alpha(0f).setDuration(140).withEndAction {
            recentsOverlay.visibility = View.GONE
            isRecentsOpen = false
        }.start()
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
        uiHandler.removeCallbacksAndMessages(null)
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
            ContextCompat.startForegroundService(this, Intent(this, BackgroundPlayService::class.java))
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
                if (scheme == "http" || scheme == "https") return false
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
                // CRITICAL FIX: Never let about:blank overwrite a tab's real URL or title!
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.url = url
                    tab.showingHome = false
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.VISIBLE
                    syncUi()
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                if (url.isNullOrBlank() || url == "about:blank") return
                if (view === tabManager.activeTab?.webView) {
                    uiHandler.postDelayed({ tabManager.captureActiveSnapshot() }, 280L)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.url = url
                    val pageTitle = view?.title?.trim().orEmpty()
                    if (pageTitle.isNotBlank() && pageTitle != "about:blank") {
                        tab.title = pageTitle
                    } else {
                        tab.title = FaviconLoader.hostOf(url).ifBlank { url }
                    }
                    if (!tab.isIncognito) store.addHistory(tab.title, tab.url)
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
                    uiHandler.postDelayed({ tabManager.captureActiveSnapshot() }, 350L)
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
                val cleaned = title?.trim().orEmpty()
                if (cleaned.isBlank() || cleaned == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.title = cleaned
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon == null || icon.isRecycled) return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.faviconBitmap = icon
                    FaviconLoader.putCached(tab.url, icon)
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                if (store.popupBlockEnabled && !isUserGesture) return false
                val sourceIncognito = tabManager.tabs.find { it.webView === view }?.isIncognito ?: false
                val newTab = tabManager.createTab(initialUrl = "", isIncognito = sourceIncognito, switchToTab = true)
                newTab.showingHome = false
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
        // Non-destructive Home toggle: keeps the live site & history stack intact!
        // Tap once -> shows Speed Dial Home. Tap again -> returns straight back to your site!
        findViewById<ImageButton>(R.id.btnHome).setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (!active.showingHome) {
                tabManager.captureActiveSnapshot()
                active.showingHome = true
            } else if (active.url.isNotBlank() && active.url != "about:blank") {
                active.showingHome = false
            }
            syncUi()
        }

        btnReload.setOnClickListener {
            val active = tabManager.activeTab ?: return@setOnClickListener
            if (active.url.isNotBlank() && active.url != "about:blank") {
                active.showingHome = false
                active.webView.reload()
                syncUi()
            }
        }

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
        active.showingHome = false
        active.title = FaviconLoader.hostOf(target).ifBlank { target }
        active.previewBitmap?.recycle()
        active.previewBitmap = null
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
        if (!active.showingHome && active.webView.canGoBack()) {
            active.webView.goBack()
        } else if (!active.showingHome && active.url.isNotBlank()) {
            // Keep snapshot & full WebView history intact — NEVER destroy it with about:blank!
            tabManager.captureActiveSnapshot()
            active.showingHome = true
        } else if (active.showingHome && active.url.isNotBlank()) {
            finish()
        } else {
            finish()
        }
        syncUi()
    }

    private fun syncUi() {
        val active = tabManager.activeTab
        val hasRealUrl = !active?.url.isNullOrBlank() && active?.url != "about:blank"
        val showWeb = active != null && !active.showingHome && hasRealUrl

        homeScreen.visibility = if (showWeb) View.GONE else View.VISIBLE
        webViewContainer.visibility = if (showWeb) View.VISIBLE else View.GONE
        btnReload.visibility = if (showWeb) View.VISIBLE else View.GONE

        val displayHost = if (showWeb) {
            FaviconLoader.hostOf(active?.url.orEmpty()).ifBlank { active?.url.orEmpty() }
        } else {
            ""
        }
        if (!urlInput.hasFocus()) {
            urlInput.setText(displayHost)
        }
        btnTabs.text = tabManager.tabs.size.toString()

        val dockBg = bottomBar.background as? GradientDrawable
        dockBg?.setColor(
            if (active?.isIncognito == true) Color.parseColor("#2E1065")
            else ContextCompat.getColor(this, R.color.tb_surface)
        )
    }

    private fun renderQuickSites() {
        quickSitesContainer.removeAllViews()
        val sites = store.getQuickSites()
        val surfaceColor = ContextCompat.getColor(this, R.color.tb_surface)
        val borderColor = ContextCompat.getColor(this, R.color.tb_border)

        for (site in sites) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(surfaceColor)
                    setStroke(dp(1), borderColor)
                }
                setPadding(dp(14), dp(12), dp(12), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setOnClickListener { navigateActiveTab(site.url) }
            }

            // Rounded icon tile: shows crisp brand color immediately + loads real website favicon!
            val iconFrame = FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(FaviconLoader.brandColorFor(site.url.ifBlank { site.name }))
                }
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            }

            val letterFallback = TextView(this).apply {
                text = site.name.trim().firstOrNull()?.uppercase() ?: "W"
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val faviconView = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(6), dp(6), dp(6), dp(6))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconFrame.addView(letterFallback)
            iconFrame.addView(faviconView)

            FaviconLoader.loadInto(site.url, faviconView) {
                iconFrame.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.WHITE)
                }
                letterFallback.visibility = View.GONE
                faviconView.visibility = View.VISIBLE
            }

            val textStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(14)
                    marginEnd = dp(8)
                }
            }
            textStack.addView(TextView(this).apply {
                text = site.name
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.tb_text_primary))
            })
            textStack.addView(TextView(this).apply {
                text = FaviconLoader.hostOf(site.url).ifBlank { site.url }
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.tb_text_secondary))
            })

            val deleteBtn = ImageButton(this).apply {
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                setColorFilter(ContextCompat.getColor(this@MainActivity, R.color.tb_text_secondary))
                background = null
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                contentDescription = "Remove ${site.name}"
                setOnClickListener {
                    val updated = store.getQuickSites().filterNot { it.id == site.id }
                    store.saveQuickSites(updated)
                    renderQuickSites()
                }
            }

            row.addView(iconFrame)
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

    private fun showBrowserMenu() {
        val active = tabManager.activeTab
        val hasUrl = !active?.url.isNullOrBlank() && active?.url != "about:blank"
        val isSaved = hasUrl && store.isBookmarked(active?.url.orEmpty())
        val adStatus = if (store.adBlockEnabled) "ON (${AdBlockEngine.blockedCount} blocked)" else "OFF"
        val popupStatus = if (store.popupBlockEnabled) "ON" else "OFF"
        val bgStatus = if (store.backgroundPlayEnabled) "ON" else "OFF"
        val desktopStatus = if (store.desktopMode) "ON" else "OFF"

        val options = arrayOf(
            "New Tab",
            "New Private Tab",
            if (isSaved) "Remove Bookmark" else "Bookmark This Page",
            "Go Back (Previous Site)",
            "Go Forward",
            "Bookmarks",
            "History",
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
                    0 -> {
                        tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true)
                        syncUi()
                    }
                    1 -> {
                        tabManager.createTab(isIncognito = true, switchToTab = true)
                        syncUi()
                    }
                    2 -> {
                        if (active != null && hasUrl) {
                            val saved = store.toggleBookmark(active.title, active.url)
                            Toast.makeText(this, if (saved) "Bookmark saved" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Open a website first to bookmark", Toast.LENGTH_SHORT).show()
                        }
                    }
                    3 -> {
                        if (active != null && active.showingHome && hasUrl) {
                            active.showingHome = false
                            syncUi()
                        } else if (active?.webView?.canGoBack() == true) {
                            active.webView.goBack()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No previous page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    4 -> {
                        if (active?.webView?.canGoForward() == true) {
                            active.showingHome = false
                            active.webView.goForward()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No forward page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    5 -> showEntriesDialog("Bookmarks", store.getBookmarks(), isHistory = false)
                    6 -> showEntriesDialog("History", store.getHistory(), isHistory = true)
                    7 -> {
                        store.adBlockEnabled = !store.adBlockEnabled
                        Toast.makeText(this, "Ad Shield ${if (store.adBlockEnabled) "ON" else "OFF"} — reload page to apply", Toast.LENGTH_SHORT).show()
                    }
                    8 -> {
                        store.popupBlockEnabled = !store.popupBlockEnabled
                        Toast.makeText(this, "Pop-up Blocker ${if (store.popupBlockEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                    }
                    9 -> {
                        store.backgroundPlayEnabled = !store.backgroundPlayEnabled
                        if (store.backgroundPlayEnabled) requestNotificationPermissionIfNeeded() else stopBackgroundService()
                        Toast.makeText(this, "Background Play ${if (store.backgroundPlayEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                    }
                    10 -> {
                        store.desktopMode = !store.desktopMode
                        Toast.makeText(this, "Desktop mode updated — open a new tab or reload", Toast.LENGTH_SHORT).show()
                    }
                    11 -> showAddSiteDialog()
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

    // Android Recent-Apps Style Horizontal Card Adapter with REAL Favicons & Snapshots
    private inner class RecentsCarouselAdapter(
        private val cardWidth: Int,
        private val onSelectTab: (Int) -> Unit,
        private val onCloseTab: (Int) -> Unit
    ) : RecyclerView.Adapter<RecentsCarouselAdapter.CardHolder>() {

        inner class CardHolder(
            val root: LinearLayout,
            val iconFrame: FrameLayout,
            val iconBadgeText: TextView,
            val iconBadgeImg: ImageView,
            val titleView: TextView,
            val closeBtn: ImageButton,
            val previewFrame: FrameLayout,
            val previewImage: ImageView,
            val fallbackIcon: ImageView,
            val fallbackText: TextView,
            val hostLabel: TextView
        ) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardHolder {
            val root = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    cardWidth,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply {
                    marginStart = dp(8)
                    marginEnd = dp(8)
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                }
            }

            val header = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(44)
                )
            }

            val iconFrame = FrameLayout(parent.context).apply {
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            }

            val iconBadgeText = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconBadgeImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(3), dp(3), dp(3), dp(3))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconFrame.addView(iconBadgeText)
            iconFrame.addView(iconBadgeImg)

            val titleView = TextView(parent.context).apply {
                textSize = 14f
                setTextColor(Color.parseColor("#F1F5F9"))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                    marginEnd = dp(6)
                }
            }

            val closeBtn = ImageButton(parent.context).apply {
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                setColorFilter(Color.parseColor("#CBD5E1"))
                background = null
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                contentDescription = "Close tab"
            }

            header.addView(iconFrame)
            header.addView(titleView)
            header.addView(closeBtn)

            val previewFrame = FrameLayout(parent.context).apply {
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            }

            val previewImage = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val fallbackStack = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(24), dp(24), dp(24))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val fallbackIcon = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                    bottomMargin = dp(14)
                }
            }

            val fallbackText = TextView(parent.context).apply {
                textSize = 18f
                setTextColor(Color.parseColor("#F1F5F9"))
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }

            val hostLabel = TextView(parent.context).apply {
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }

            fallbackStack.addView(fallbackIcon)
            fallbackStack.addView(fallbackText)
            fallbackStack.addView(hostLabel)
            previewFrame.addView(fallbackStack)
            previewFrame.addView(previewImage)

            root.addView(header)
            root.addView(previewFrame)

            return CardHolder(
                root, iconFrame, iconBadgeText, iconBadgeImg, titleView,
                closeBtn, previewFrame, previewImage, fallbackIcon, fallbackText, hostLabel
            )
        }

        override fun getItemCount(): Int = tabManager.tabs.size

        override fun onBindViewHolder(holder: CardHolder, position: Int) {
            val tab = tabManager.tabs[position]
            val isActive = position == tabManager.activeIndex
            val hasSite = tab.url.isNotBlank() && tab.url != "about:blank"
            val host = if (hasSite) FaviconLoader.hostOf(tab.url).ifBlank { tab.url } else "Speed Dial Home"
            val badgeColor = if (tab.isIncognito) {
                ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
            } else if (hasSite) {
                FaviconLoader.brandColorFor(tab.url)
            } else {
                ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
            }

            val safeTitle = if (tab.title == "about:blank" || tab.title.isBlank()) {
                if (hasSite) host else if (tab.isIncognito) "Private Tab" else "Home"
            } else {
                tab.title
            }

            holder.iconFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(badgeColor)
            }
            holder.iconBadgeText.text = if (tab.isIncognito) "P" else safeTitle.trim().firstOrNull()?.uppercase() ?: "T"
            holder.iconBadgeText.visibility = View.VISIBLE
            holder.iconBadgeImg.setImageDrawable(null)
            holder.iconBadgeImg.visibility = View.GONE

            val knownIcon = tab.faviconBitmap ?: FaviconLoader.getCached(tab.url)
            if (knownIcon != null && !knownIcon.isRecycled) {
                holder.iconFrame.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.WHITE)
                }
                holder.iconBadgeImg.setImageBitmap(knownIcon)
                holder.iconBadgeImg.visibility = View.VISIBLE
                holder.iconBadgeText.visibility = View.GONE
                holder.fallbackIcon.setImageBitmap(knownIcon)
            } else if (hasSite) {
                holder.fallbackIcon.setImageResource(R.drawable.ic_launcher_turbo)
                FaviconLoader.loadInto(tab.url, holder.iconBadgeImg) { bmp ->
                    tab.faviconBitmap = bmp
                    holder.iconFrame.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(8).toFloat()
                        setColor(Color.WHITE)
                    }
                    holder.iconBadgeImg.visibility = View.VISIBLE
                    holder.iconBadgeText.visibility = View.GONE
                    holder.fallbackIcon.setImageBitmap(bmp)
                }
            } else {
                holder.fallbackIcon.setImageResource(R.drawable.ic_launcher_turbo)
            }

            holder.titleView.text = if (tab.isIncognito) "Private · $safeTitle" else safeTitle

            holder.previewFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(ContextCompat.getColor(this@MainActivity, R.color.tb_surface))
                setStroke(
                    dp(if (isActive) 2 else 1),
                    if (isActive) ContextCompat.getColor(this@MainActivity, R.color.tb_accent) else Color.parseColor("#334155")
                )
            }

            val bmp = tab.previewBitmap
            if (bmp != null && !bmp.isRecycled && hasSite) {
                holder.previewImage.setImageBitmap(bmp)
                holder.previewImage.visibility = View.VISIBLE
            } else {
                holder.previewImage.setImageDrawable(null)
                holder.previewImage.visibility = View.GONE
            }

            holder.fallbackText.text = safeTitle
            holder.hostLabel.text = if (tab.showingHome && hasSite) "$host · Tap to resume" else host

            // Always reset card transforms so recycled holders never appear shifted or faded
            holder.root.animate().cancel()
            holder.root.translationY = 0f
            holder.root.alpha = 1f
            holder.root.scaleX = 1f
            holder.root.scaleY = 1f

            val selectListener = View.OnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onSelectTab(pos)
            }
            holder.previewFrame.setOnClickListener(selectListener)
            holder.titleView.setOnClickListener(selectListener)
            holder.closeBtn.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onCloseTab(pos)
            }

            // Android Recent-Apps Style Swipe-Up to Close/Delete Tab Card
            attachSwipeUpToClose(holder)
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun attachSwipeUpToClose(holder: CardHolder) {
            var downRawX = 0f
            var downRawY = 0f
            var draggingUp = false
            var draggingSideways = false
            var velocityTracker: VelocityTracker? = null
            val touchSlop = dp(10).toFloat()
            val closeThreshold = dp(105).toFloat()

            val swipeTouchListener = View.OnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        draggingUp = false
                        draggingSideways = false
                        velocityTracker?.recycle()
                        velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        velocityTracker?.addMovement(event)
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY

                        if (!draggingUp && !draggingSideways) {
                            if (abs(dy) > touchSlop && abs(dy) > abs(dx) * 1.15f && dy < 0f) {
                                draggingUp = true
                                view.parent?.requestDisallowInterceptTouchEvent(true)
                                recentsRecyclerView.requestDisallowInterceptTouchEvent(true)
                            } else if (abs(dx) > touchSlop && abs(dx) >= abs(dy)) {
                                draggingSideways = true
                            }
                        }

                        if (draggingUp) {
                            val clampedY = dy.coerceAtMost(dp(18).toFloat())
                            val progress = (-clampedY / dp(260).toFloat()).coerceIn(0f, 1f)
                            holder.root.translationY = clampedY
                            holder.root.alpha = 1f - progress * 0.72f
                            holder.root.scaleX = 1f - progress * 0.06f
                            holder.root.scaleY = 1f - progress * 0.06f
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        velocityTracker?.addMovement(event)
                        velocityTracker?.computeCurrentVelocity(1000)
                        val yVelocity = velocityTracker?.yVelocity ?: 0f
                        velocityTracker?.recycle()
                        velocityTracker = null

                        if (draggingUp) {
                            val shouldClose = holder.root.translationY < -closeThreshold || yVelocity < -850f
                            draggingUp = false
                            if (shouldClose) {
                                holder.root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                val flyDistance = -(recentsRecyclerView.height.coerceAtLeast(dp(500))).toFloat()
                                holder.root.animate()
                                    .translationY(flyDistance)
                                    .alpha(0f)
                                    .scaleX(0.90f)
                                    .scaleY(0.90f)
                                    .setDuration(190L)
                                    .withEndAction {
                                        val pos = holder.bindingAdapterPosition
                                        holder.root.translationY = 0f
                                        holder.root.alpha = 1f
                                        holder.root.scaleX = 1f
                                        holder.root.scaleY = 1f
                                        if (pos != RecyclerView.NO_POSITION) {
                                            onCloseTab(pos)
                                        }
                                    }
                                    .start()
                            } else {
                                holder.root.animate()
                                    .translationY(0f)
                                    .alpha(1f)
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(180L)
                                    .start()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        velocityTracker?.recycle()
                        velocityTracker = null
                        if (draggingUp) {
                            draggingUp = false
                            holder.root.animate()
                                .translationY(0f)
                                .alpha(1f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(160L)
                                .start()
                        }
                        false
                    }
                    else -> false
                }
            }

            holder.previewFrame.setOnTouchListener(swipeTouchListener)
            holder.titleView.setOnTouchListener(swipeTouchListener)
        }
    }

    companion object {
        private const val REQUEST_NOTIFICATIONS = 2001
        private const val HOLD_OPEN_TABS_MS = 4000L
        private const val HOLD_VISUAL_DELAY_MS = 120L
    }
}
