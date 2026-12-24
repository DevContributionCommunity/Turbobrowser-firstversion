package com.turbobrowser.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var tabManager: TabManager

    private lateinit var urlInput: EditText
    private lateinit var urlInputContainer: LinearLayout
    private lateinit var btnReload: ImageButton
    private lateinit var btnPageMenu: ImageButton
    private lateinit var btnHomeEdit: ImageButton
    private var homeEditMode = false
    private val groupScrollPositions = mutableMapOf<String, Int>()
    private lateinit var appWallpaperBg: ImageView
    private lateinit var appWallpaperScrim: View
    private var hasActiveWallpaper = false
    private val wallpaperPickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                saveAndApplyCustomWallpaper(uri)
            }
        }
    private var pendingExamImagePurpose: String = ExamStudioController.PURPOSE_PHOTO
    private val examImagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null && ::examStudioController.isInitialized) {
                examStudioController.onImagePicked(uri, pendingExamImagePurpose)
            }
        }
    private lateinit var pageProgress: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var homeScreen: View
    private lateinit var quickSitesContainer: LinearLayout
    private lateinit var recentSection: LinearLayout
    private lateinit var recentSectionTitle: TextView
    private lateinit var recentSitesContainer: LinearLayout
    private lateinit var bottomDockOuter: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var btnTabs: Button
    private lateinit var dockHoldProgress: View
    private val defaultMobileUserAgent: String by lazy { WebSettings.getDefaultUserAgent(this) }

    // Recent-Apps Style Horizontal Tab Carousel
    private lateinit var recentsOverlay: FrameLayout
    private lateinit var recentsRecyclerView: RecyclerView
    private lateinit var recentsAdapter: RecentsCarouselAdapter
    private lateinit var recentsMiniStrip: RecyclerView
    private lateinit var recentsMiniAdapter: RecentsMiniStripAdapter
    private var focusedRecentsIndex = 0
    private var miniSnapHelper: LinearSnapHelper? = null
    private var isScrubbingMini = false
    private var isUserDraggingBig = false
    private lateinit var recentsCloseAllBtn: ImageButton
    private lateinit var cbRecentsLiveMode: CheckBox
    private lateinit var recentsPrivateBtn: Button
    private lateinit var recentsNewTabBtn: Button
    private lateinit var recentsDoneBtn: Button
    private lateinit var btnHomeApps: LinearLayout
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var settingsItemsContainer: LinearLayout
    private lateinit var btnSettingsClose: ImageButton
    private var isSettingsOpen = false
    private lateinit var appsHubOverlay: FrameLayout
    private lateinit var appsHubItemsContainer: LinearLayout
    private lateinit var btnAppsHubClose: ImageButton
    private var isAppsHubOpen = false
    private lateinit var ytMusicController: YouTubeMusicPlayerController
    private lateinit var turboSaverController: TurboSaverController
    private lateinit var examStudioController: ExamStudioController
    private val uiHandler = Handler(Looper.getMainLooper())
    private val persistTabsRunnable = Runnable {
        if (!::tabManager.isInitialized) return@Runnable
        val (tabs, activeIdx) = tabManager.exportPersistableTabs()
        store.saveOpenTabs(tabs, activeIdx, flush = false)
    }
    private var isRecentsOpen = false
    private var recentsLiveMode = false
    private val recentsLiveRefreshRunnable = object : Runnable {
        override fun run() {
            if (!isRecentsOpen || !recentsLiveMode) return
            refreshLiveCardsPixelCopy()
            uiHandler.postDelayed(this, RECENTS_LIVE_REFRESH_MS)
        }
    }
    private var dockHoldActive = false
    private var dockSwipeCandidate = false
    private var dockHoldTriggered = false
    private var dockDownRawX = 0f
    private var dockDownRawY = 0f
    private var dockDownTime = 0L
    private val dockLocation = IntArray(2)
    private val dockRect = android.graphics.Rect()

    // 3x3 Pattern App Lock Overlay
    private enum class LockMode { UNLOCK, SET_PATTERN, CONFIRM_PATTERN, VERIFY_TO_DISABLE, VERIFY_TO_CHANGE }
    private lateinit var appLockOverlay: FrameLayout
    private lateinit var lockTitle: TextView
    private lateinit var lockSubtitle: TextView
    private lateinit var patternLockView: PatternLockView
    private lateinit var btnLockReset: Button
    private lateinit var btnLockCancel: Button
    private var lockMode: LockMode = LockMode.UNLOCK
    private var isLockOverlayOpen = false
    private var pendingPattern: List<Int>? = null
    private var isSessionUnlocked = false
    private var appLockManagerDialog: AppLockManagerDialog? = null
    private var pendingRefreshAppLock = false

    private val dockHoldShowRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldProgress.pivotX = 0f
        dockHoldProgress.scaleX = 0f
        dockHoldProgress.alpha = 1f
        dockHoldProgress.animate()
            .scaleX(1f)
            .setDuration(HOLD_OPEN_TABS_MS - HOLD_VISUAL_DELAY_MS)
            .setInterpolator(LinearInterpolator())
            .start()
    }

    private val dockHoldTriggerRunnable = Runnable {
        if (!dockHoldActive || isRecentsOpen) return@Runnable
        dockHoldTriggered = true
        dockHoldActive = false
        dockSwipeCandidate = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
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
        btnPageMenu = findViewById(R.id.btnPageMenu)
        btnHomeEdit = findViewById(R.id.btnHomeEdit)
        appWallpaperBg = findViewById(R.id.appWallpaperBg)
        appWallpaperScrim = findViewById(R.id.appWallpaperScrim)
        pageProgress = findViewById(R.id.pageProgress)
        webViewContainer = findViewById(R.id.webViewContainer)
        homeScreen = findViewById(R.id.homeScreen)
        quickSitesContainer = findViewById(R.id.quickSitesContainer)
        recentSection = findViewById(R.id.recentSection)
        recentSectionTitle = findViewById(R.id.recentSectionTitle)
        recentSitesContainer = findViewById(R.id.recentSitesContainer)
        bottomDockOuter = findViewById(R.id.bottomDockOuter)
        bottomBar = findViewById(R.id.bottomBar)
        btnTabs = findViewById(R.id.btnTabs)
        dockHoldProgress = findViewById(R.id.dockHoldProgress)

        recentsOverlay = findViewById(R.id.recentsOverlay)
        recentsRecyclerView = findViewById(R.id.recentsRecyclerView)
        recentsMiniStrip = findViewById(R.id.recentsMiniStrip)
        recentsCloseAllBtn = findViewById(R.id.btnRecentsCloseAll)
        cbRecentsLiveMode = findViewById(R.id.cbRecentsLiveMode)
        recentsPrivateBtn = findViewById(R.id.btnRecentsPrivate)
        recentsNewTabBtn = findViewById(R.id.btnRecentsNewTab)
        recentsDoneBtn = findViewById(R.id.btnRecentsDone)
        btnHomeApps = findViewById(R.id.btnHomeApps)
        btnHomeApps.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(Color.parseColor("#520E1523"))
            setStroke(dp(1), Color.parseColor("#3DFFFFFF"))
        }
        settingsOverlay = findViewById(R.id.settingsOverlay)
        settingsItemsContainer = findViewById(R.id.settingsItemsContainer)
        btnSettingsClose = findViewById(R.id.btnSettingsClose)
        btnSettingsClose.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#33FFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        btnSettingsClose.setOnClickListener { closeSettingsOverlay() }
        appsHubOverlay = findViewById(R.id.appsHubOverlay)
        appsHubItemsContainer = findViewById(R.id.appsHubItemsContainer)
        btnAppsHubClose = findViewById(R.id.btnAppsHubClose)
        btnAppsHubClose.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#33FFFFFF"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        btnAppsHubClose.setOnClickListener { closeAppsHubOverlay() }
        ytMusicController = YouTubeMusicPlayerController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.ytMusicOverlay),
            audioHost = findViewById(R.id.musicAudioHost),
            miniPlayerContainer = findViewById(R.id.musicMiniPlayerContainer),
            hasWallpaperProvider = { hasActiveWallpaper },
            onVisibilityChanged = {
                val ytIdx = tabManager.findYtMusicTabIndex()
                if (ytIdx in tabManager.tabs.indices && !ytMusicController.isOpen) {
                    tabManager.tabs[ytIdx].showingHome = true
                }
                syncUi()
            },
            onTrackStateChanged = { track, playing ->
                val ytIdx = tabManager.findYtMusicTabIndex()
                if (ytIdx in tabManager.tabs.indices) {
                    tabManager.tabs[ytIdx].title = if (track != null) {
                        "YouTube Music · ${track.title}"
                    } else {
                        "YouTube Music"
                    }
                    if (isRecentsOpen) {
                        recentsAdapter.notifyItemChanged(ytIdx)
                        recentsMiniAdapter.notifyItemChanged(ytIdx)
                    }
                }
                if (track != null && playing) {
                    BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
                } else if (track != null && !playing) {
                    BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, false)
                } else {
                    stopBackgroundService()
                }
            },
            onRequestNotificationPermission = {
                requestNotificationPermissionIfNeeded()
            }
        )
        BackgroundPlayService.mediaCommandListener = { action ->
            if (::ytMusicController.isInitialized) {
                when (action) {
                    BackgroundPlayService.ACTION_PREV -> ytMusicController.mediaPrev()
                    BackgroundPlayService.ACTION_TOGGLE -> ytMusicController.mediaTogglePlayPause()
                    BackgroundPlayService.ACTION_NEXT -> ytMusicController.mediaNext()
                    BackgroundPlayService.ACTION_STOP -> ytMusicController.stopPlayback()
                }
            }
        }
        turboSaverController = TurboSaverController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.turboSaverOverlay),
            hasWallpaperProvider = { hasActiveWallpaper },
            onOpenInBrowser = { targetUrl ->
                tabManager.createTab(initialUrl = targetUrl, isIncognito = false, switchToTab = true, initialDesktopMode = store.desktopMode)
                persistOpenTabs()
                syncUi()
            },
            onVisibilityChanged = {
                val idx = tabManager.findBuiltInAppTabIndex(BrowserStore.APP_URI_TURBO_SAVER)
                if (idx in tabManager.tabs.indices && !turboSaverController.isOpen) {
                    tabManager.tabs[idx].showingHome = true
                }
                syncUi()
            }
        )
        examStudioController = ExamStudioController(
            activity = this,
            store = store,
            overlayRoot = findViewById(R.id.examStudioOverlay),
            hasWallpaperProvider = { hasActiveWallpaper },
            onPickImage = { purpose ->
                pendingExamImagePurpose = purpose
                examImagePickerLauncher.launch("image/*")
            },
            onVisibilityChanged = {
                val idx = tabManager.findBuiltInAppTabIndex(BrowserStore.APP_URI_EXAM_STUDIO)
                if (idx in tabManager.tabs.indices && !examStudioController.isOpen) {
                    tabManager.tabs[idx].showingHome = true
                }
                syncUi()
            }
        )
        recentsLiveMode = store.recentsLiveMode
        cbRecentsLiveMode.isChecked = recentsLiveMode

        appLockOverlay = findViewById(R.id.appLockOverlay)
        lockTitle = findViewById(R.id.lockTitle)
        lockSubtitle = findViewById(R.id.lockSubtitle)
        patternLockView = findViewById(R.id.patternLockView)
        btnLockReset = findViewById(R.id.btnLockReset)
        btnLockCancel = findViewById(R.id.btnLockCancel)

        styleDockAndRecentsChrome()
        setupPatternLock()

        tabManager = TabManager(this, webViewContainer) { isIncognito, profileId ->
            createConfiguredWebView(isIncognito, profileId)
        }

        val (savedTabs, savedActiveIdx) = store.loadSavedTabs()
        val restored = tabManager.restoreTabs(savedTabs, savedActiveIdx)
        val initialIntentUrl = intent?.dataString.orEmpty()
        if (initialIntentUrl.isNotBlank()) {
            tabManager.createTab(
                initialUrl = if (store.desktopMode) toDesktopUrl(initialIntentUrl) else initialIntentUrl,
                isIncognito = false,
                switchToTab = true,
                initialDesktopMode = store.desktopMode
            )
            persistOpenTabs()
        } else if (!restored) {
            tabManager.createTab(
                initialUrl = "",
                isIncognito = false,
                initialDesktopMode = store.desktopMode
            )
        }

        setupRecentsCarousel()
        setupControls()
        updateHomeEditButtonUi()
        applyWallpaperUi()
        renderQuickSites()
        syncUi()

        isSessionUnlocked = savedInstanceState?.getBoolean(KEY_SESSION_UNLOCKED, false) ?: false
        if (store.appLockEnabled && store.hasAppLockPattern() && !isSessionUnlocked) {
            showLockOverlay(LockMode.UNLOCK)
        }
        AppLockService.syncState(this, store)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isLockOverlayOpen) {
                    if (lockMode == LockMode.UNLOCK) {
                        moveTaskToBack(true)
                    } else {
                        hideLockOverlay()
                    }
                } else if (::ytMusicController.isInitialized && ytMusicController.handleBack()) {
                    // Handled cleanly inside YouTube Music overlay (minimizes while audio keeps playing)
                } else if (::turboSaverController.isInitialized && turboSaverController.handleBack()) {
                    // Minimized Turbo Saver cleanly
                } else if (::examStudioController.isInitialized && examStudioController.handleBack()) {
                    // Minimized Exam Studio cleanly
                } else if (isAppsHubOpen) {
                    closeAppsHubOverlay()
                } else if (isSettingsOpen) {
                    closeSettingsOverlay()
                } else if (isRecentsOpen) {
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
            cornerRadius = dp(8).toFloat()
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

        recentsDoneBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(Color.parseColor("#1E293B"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        recentsDoneBtn.setTextColor(Color.WHITE)

        dockHoldProgress.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(2).toFloat()
            setColor(accentColor)
        }

        btnPageMenu.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#A60B0F17"))
            setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupRecentsCarousel() {
        val layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentsRecyclerView.layoutManager = layoutManager

        val screenW = resources.displayMetrics.widthPixels
        val cardW = (screenW * 0.78f).toInt()
        val sidePad = ((screenW - cardW) / 2).coerceAtLeast(dp(18))
        recentsRecyclerView.setPadding(sidePad, 0, sidePad, 0)

        val snapHelper = PagerSnapHelper()
        snapHelper.attachToRecyclerView(recentsRecyclerView)

        recentsRecyclerView.setHasFixedSize(true)
        recentsRecyclerView.setItemViewCacheSize(6)

        recentsAdapter = RecentsCarouselAdapter(
            cardWidth = cardW,
            onSelectTab = { index ->
                tabManager.restoreAllWebViewsToContainer()
                val tab = tabManager.tabs.getOrNull(index)
                tabManager.switchTo(index)
                if (tab != null && BrowserStore.isBuiltInAppUrl(tab.url)) {
                    tab.showingHome = false
                    persistOpenTabs()
                    closeRecentsOverlay()
                    openBuiltInApp(tab.url)
                    return@RecentsCarouselAdapter
                }
                // Tapping a card that has a website opens directly back into the live site!
                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                    tab.showingHome = false
                }
                persistOpenTabs()
                syncUi()
                closeRecentsOverlay()
            },
            onCloseTab = { index ->
                val closing = tabManager.tabs.getOrNull(index)
                if (closing != null && BrowserStore.isYtMusicUrl(closing.url) && ::ytMusicController.isInitialized) {
                    ytMusicController.stopPlayback()
                    stopBackgroundService()
                }
                tabManager.closeTab(index)
                focusedRecentsIndex = tabManager.activeIndex.coerceIn(0, (tabManager.tabs.size - 1).coerceAtLeast(0))
                updateMiniStripPadding()
                recentsAdapter.notifyDataSetChanged()
                recentsMiniAdapter.notifyDataSetChanged()
                persistOpenTabs()
                syncUi()
            }
        )
        recentsRecyclerView.adapter = recentsAdapter

        val miniLayoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recentsMiniStrip.layoutManager = miniLayoutManager
        recentsMiniStrip.setHasFixedSize(true)
        recentsMiniStrip.itemAnimator = null
        recentsMiniStrip.setItemViewCacheSize(14)
        val snapMini = LinearSnapHelper()
        snapMini.attachToRecyclerView(recentsMiniStrip)
        miniSnapHelper = snapMini

        recentsMiniAdapter = RecentsMiniStripAdapter { index ->
            if (index !in tabManager.tabs.indices) return@RecentsMiniStripAdapter
            if (index == focusedRecentsIndex) {
                tabManager.restoreAllWebViewsToContainer()
                val tab = tabManager.tabs.getOrNull(index)
                tabManager.switchTo(index)
                if (tab != null && BrowserStore.isBuiltInAppUrl(tab.url)) {
                    tab.showingHome = false
                    persistOpenTabs()
                    closeRecentsOverlay()
                    openBuiltInApp(tab.url)
                    return@RecentsMiniStripAdapter
                }
                if (tab != null && tab.url.isNotBlank() && tab.url != "about:blank") {
                    tab.showingHome = false
                }
                persistOpenTabs()
                syncUi()
                closeRecentsOverlay()
            } else {
                val prev = focusedRecentsIndex
                focusedRecentsIndex = index
                recentsMiniStrip.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                recentsMiniAdapter.notifyItemChanged(prev)
                recentsMiniAdapter.notifyItemChanged(index)
                centerMiniPosition(index, smooth = true)
                recentsRecyclerView.smoothScrollToPosition(index)
            }
        }
        recentsMiniStrip.adapter = recentsMiniAdapter

        recentsMiniStrip.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    isScrubbingMini = true
                    isUserDraggingBig = false
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    if (isScrubbingMini) {
                        val snapped = snapMini.findSnapView(miniLayoutManager)
                        val pos = if (snapped != null) miniLayoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                        if (pos != RecyclerView.NO_POSITION) {
                            layoutManager.scrollToPositionWithOffset(pos, 0)
                            recentsRecyclerView.post { applyCarouselScale(recentsRecyclerView) }
                        }
                    }
                    isScrubbingMini = false
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                applyMiniStripScale(recyclerView)
                if (!isScrubbingMini || isUserDraggingBig) return
                val snapped = snapMini.findSnapView(miniLayoutManager)
                val pos = if (snapped != null) miniLayoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                if (pos != RecyclerView.NO_POSITION && pos != focusedRecentsIndex) {
                    val prev = focusedRecentsIndex
                    focusedRecentsIndex = pos
                    recentsMiniStrip.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    recentsMiniAdapter.notifyItemChanged(prev)
                    recentsMiniAdapter.notifyItemChanged(pos)
                    // Instantly sync big card above with zero click required!
                    layoutManager.scrollToPositionWithOffset(pos, 0)
                    recentsRecyclerView.post { applyCarouselScale(recentsRecyclerView) }
                }
            }
        })

        recentsRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    isUserDraggingBig = true
                    isScrubbingMini = false
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    isUserDraggingBig = false
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                applyCarouselScale(recyclerView)
                if (isScrubbingMini) return
                val snapped = snapHelper.findSnapView(layoutManager)
                val pos = if (snapped != null) layoutManager.getPosition(snapped) else RecyclerView.NO_POSITION
                if (pos != RecyclerView.NO_POSITION && pos != focusedRecentsIndex) {
                    val prev = focusedRecentsIndex
                    focusedRecentsIndex = pos
                    recentsMiniAdapter.notifyItemChanged(prev)
                    recentsMiniAdapter.notifyItemChanged(pos)
                    centerMiniPosition(pos, smooth = true)
                }
            }
        })

        cbRecentsLiveMode.setOnCheckedChangeListener { _, checked ->
            if (recentsLiveMode == checked) return@setOnCheckedChangeListener
            if (checked) {
                recentsLiveMode = true
                store.recentsLiveMode = true
                recentsAdapter.notifyDataSetChanged()
                uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
                uiHandler.postDelayed(recentsLiveRefreshRunnable, 650L)
                Toast.makeText(this, "Live mode ON — use sites inside cards", Toast.LENGTH_SHORT).show()
            } else {
                // Capture REAL GPU pixels of every currently visible live card BEFORE moving WebViews back!
                uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
                snapshotVisibleLiveCardsThen {
                    recentsLiveMode = false
                    store.recentsLiveMode = false
                    tabManager.restoreAllWebViewsToContainer()
                    recentsAdapter.notifyDataSetChanged()
                    recentsMiniAdapter.notifyDataSetChanged()
                    Toast.makeText(this, "Live mode OFF — tap card to open full", Toast.LENGTH_SHORT).show()
                }
            }
        }

        findViewById<Button>(R.id.btnRecentsDone).setOnClickListener {
            closeRecentsOverlay()
        }

        recentsCloseAllBtn.setOnClickListener {
            if (::ytMusicController.isInitialized) {
                ytMusicController.stopPlayback()
            }
            stopBackgroundService()
            tabManager.closeAllTabs()
            persistOpenTabs(flush = true)
            syncUi()
            closeRecentsOverlay()
            Toast.makeText(this, "All tabs closed", Toast.LENGTH_SHORT).show()
        }

        recentsNewTabBtn.setOnClickListener {
            tabManager.restoreAllWebViewsToContainer()
            tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true)
            persistOpenTabs()
            syncUi()
            closeRecentsOverlay()
        }

        recentsPrivateBtn.setOnClickListener {
            tabManager.restoreAllWebViewsToContainer()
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
        // Clean short tap opens the keyboard; Activity.dispatchTouchEvent handles the 0.25s hold everywhere on the dock.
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
        uiHandler.postDelayed(dockHoldTriggerRunnable, HOLD_OPEN_TABS_MS)
    }

    private fun cancelDockHold() {
        dockHoldActive = false
        uiHandler.removeCallbacks(dockHoldShowRunnable)
        uiHandler.removeCallbacks(dockHoldTriggerRunnable)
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
     * Guarantees that holding ANYWHERE on the bottom nav dock (Menu, Tabs, Search bar, Refresh, Home,
     * gaps, or outer margins) for 0.25 seconds ALWAYS opens the Recent Tabs switcher — no exceptions.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isLockOverlayOpen) {
            return super.dispatchTouchEvent(ev)
        }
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
                            persistOpenTabs()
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

    private fun applyMiniStripScale(recyclerView: RecyclerView) {
        val centerX = recyclerView.width / 2f
        if (centerX <= 0f) return
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val childCenter = (child.left + child.right) / 2f
            val dist = (abs(centerX - childCenter) / (dp(MINI_ITEM_STRIDE_DP) * 2.4f)).coerceIn(0f, 1f)
            val scale = 1.12f - dist * 0.22f
            val alpha = 1f - dist * 0.42f
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = alpha
        }
    }

    private fun centerMiniPosition(pos: Int, smooth: Boolean) {
        val lm = recentsMiniStrip.layoutManager as? LinearLayoutManager ?: return
        if (smooth) {
            recentsMiniStrip.smoothScrollToPosition(pos)
            recentsMiniStrip.postDelayed({
                if (!isScrubbingMini && focusedRecentsIndex == pos) {
                    lm.scrollToPositionWithOffset(pos, 0)
                    applyMiniStripScale(recentsMiniStrip)
                }
            }, 220L)
        } else {
            lm.scrollToPositionWithOffset(pos, 0)
            recentsMiniStrip.post { applyMiniStripScale(recentsMiniStrip) }
        }
    }

    private fun updateMiniStripPadding() {
        val screenW = resources.displayMetrics.widthPixels
        val itemW = dp(MINI_CARD_W_DP + MINI_CARD_SIDE_MARGIN_DP * 2)
        // Always pad both sides to half-screen so even 1, 2, 4, or 5 tabs scrub freely across the exact center!
        val sidePad = ((screenW - itemW) / 2).coerceAtLeast(dp(16))
        recentsMiniStrip.setPadding(sidePad, 0, sidePad, 0)
    }

    private fun refreshLiveCardsPixelCopy() {
        if (!isRecentsOpen || !recentsLiveMode) return
        val lm = recentsRecyclerView.layoutManager as? LinearLayoutManager ?: return
        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val last = lm.findLastVisibleItemPosition().coerceAtMost(tabManager.tabs.lastIndex)
        if (last < first) return

        for (pos in first..last) {
            val tab = tabManager.tabs.getOrNull(pos) ?: continue
            if (tab.url.isBlank() || tab.url == "about:blank") continue
            val cardHolder = recentsRecyclerView.findViewHolderForAdapterPosition(pos) as? RecentsCarouselAdapter.CardHolder ?: continue
            if (cardHolder.mountedTabId != tab.id) continue
            tabManager.captureViewWithPixelCopy(window, cardHolder.liveWebHost, tab, uiHandler) { bmp ->
                if (bmp == null || bmp.isRecycled) return@captureViewWithPixelCopy
                val miniHolder = recentsMiniStrip.findViewHolderForAdapterPosition(pos) as? RecentsMiniStripAdapter.MiniHolder
                if (miniHolder != null) {
                    miniHolder.previewImg.setImageBitmap(bmp)
                    miniHolder.previewImg.visibility = View.VISIBLE
                    miniHolder.iconBg.visibility = View.GONE
                }
            }
        }
    }

    private fun snapshotVisibleLiveCardsThen(onAllDone: () -> Unit) {
        val lm = recentsRecyclerView.layoutManager as? LinearLayoutManager
        if (lm == null || tabManager.tabs.isEmpty()) {
            onAllDone()
            return
        }
        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val last = lm.findLastVisibleItemPosition().coerceAtMost(tabManager.tabs.lastIndex)
        val targets = mutableListOf<Pair<BrowserTab, View>>()
        for (pos in first..last) {
            val tab = tabManager.tabs.getOrNull(pos) ?: continue
            if (tab.url.isBlank() || tab.url == "about:blank") continue
            val cardHolder = recentsRecyclerView.findViewHolderForAdapterPosition(pos) as? RecentsCarouselAdapter.CardHolder ?: continue
            if (cardHolder.mountedTabId == tab.id && cardHolder.liveWebHost.isShown) {
                targets.add(tab to cardHolder.liveWebHost)
            }
        }
        if (targets.isEmpty()) {
            onAllDone()
            return
        }
        var finished = false
        var remaining = targets.size
        val finishOnce = {
            if (!finished) {
                finished = true
                onAllDone()
            }
        }
        uiHandler.postDelayed({ finishOnce() }, 120L)
        targets.forEach { (tab, view) ->
            tabManager.captureViewWithPixelCopy(window, view, tab, uiHandler) {
                remaining--
                if (remaining <= 0) {
                    finishOnce()
                }
            }
        }
    }

    private fun openRecentsOverlay() {
        val showOverlayNow = {
            recentsLiveMode = store.recentsLiveMode
            cbRecentsLiveMode.isChecked = recentsLiveMode
            val target = tabManager.activeIndex.coerceIn(0, (tabManager.tabs.size - 1).coerceAtLeast(0))
            focusedRecentsIndex = target
            updateMiniStripPadding()
            recentsAdapter.notifyDataSetChanged()
            recentsMiniAdapter.notifyDataSetChanged()
            recentsOverlay.alpha = 0f
            recentsOverlay.visibility = View.VISIBLE
            recentsOverlay.animate().alpha(1f).setDuration(170).start()
            isRecentsOpen = true
            // Hide Home screen, bottom search bar, and floating site button so ONLY the pure wallpaper shows behind Recents!
            homeScreen.visibility = View.GONE
            bottomDockOuter.visibility = View.GONE
            btnPageMenu.visibility = View.GONE
            pageProgress.visibility = View.GONE
            webViewContainer.visibility = View.INVISIBLE
            if (hasActiveWallpaper) {
                appWallpaperBg.visibility = View.VISIBLE
                appWallpaperScrim.visibility = View.VISIBLE
                recentsOverlay.setBackgroundColor(Color.parseColor("#38050912"))
            } else {
                recentsOverlay.setBackgroundColor(Color.parseColor("#F5070A10"))
            }

            recentsRecyclerView.scrollToPosition(target)
            centerMiniPosition(target, smooth = false)
            recentsRecyclerView.post {
                applyCarouselScale(recentsRecyclerView)
                applyMiniStripScale(recentsMiniStrip)
            }

            uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
            if (recentsLiveMode) {
                uiHandler.postDelayed(recentsLiveRefreshRunnable, 650L)
            }
        }

        val active = tabManager.activeTab
        if (active != null && !active.showingHome && active.url.isNotBlank() && active.url != "about:blank" && active.webView.visibility == View.VISIBLE) {
            var launched = false
            val launchOnce = {
                if (!launched) {
                    launched = true
                    showOverlayNow()
                }
            }
            uiHandler.postDelayed({ launchOnce() }, 70L)
            tabManager.captureViewWithPixelCopy(window, active.webView, active, uiHandler) {
                launchOnce()
            }
        } else {
            showOverlayNow()
        }
    }

    private fun closeRecentsOverlay() {
        uiHandler.removeCallbacks(recentsLiveRefreshRunnable)
        tabManager.restoreAllWebViewsToContainer()
        recentsOverlay.animate().alpha(0f).setDuration(140).withEndAction {
            recentsOverlay.visibility = View.GONE
            isRecentsOpen = false
            syncUi()
        }.start()
    }

    private fun setupPatternLock() {
        btnLockCancel.setOnClickListener {
            if (lockMode != LockMode.UNLOCK) {
                hideLockOverlay()
            }
        }
        btnLockReset.setOnClickListener {
            if (lockMode == LockMode.CONFIRM_PATTERN) {
                pendingPattern = null
                showLockOverlay(LockMode.SET_PATTERN)
            }
        }
        patternLockView.onPatternComplete = { pattern ->
            handlePatternCompleted(pattern)
        }
    }

    private fun showLockOverlay(mode: LockMode, errorMessage: String? = null) {
        cancelDockHold()
        dockSwipeCandidate = false
        urlInput.clearFocus()
        hideSoftKeyboard()

        lockMode = mode
        isLockOverlayOpen = true
        if (mode == LockMode.SET_PATTERN || mode == LockMode.UNLOCK) {
            pendingPattern = null
        }

        lockTitle.text = when (mode) {
            LockMode.UNLOCK -> "${getString(R.string.app_name)} Locked"
            LockMode.SET_PATTERN -> "Set Pattern Lock"
            LockMode.CONFIRM_PATTERN -> "Confirm Pattern"
            LockMode.VERIFY_TO_DISABLE -> "Draw Current Pattern"
            LockMode.VERIFY_TO_CHANGE -> "Verify Current Pattern"
        }

        val defaultMsg = when (mode) {
            LockMode.UNLOCK -> "Draw your 3×3 pattern to unlock"
            LockMode.SET_PATTERN -> "Connect at least 4 dots to lock the app"
            LockMode.CONFIRM_PATTERN -> "Draw the same pattern again to confirm"
            LockMode.VERIFY_TO_DISABLE -> "Confirm your pattern to turn off App Lock"
            LockMode.VERIFY_TO_CHANGE -> "Draw your current pattern before setting a new one"
        }

        lockSubtitle.text = errorMessage ?: defaultMsg
        lockSubtitle.setTextColor(
            if (errorMessage != null) Color.parseColor("#F87171")
            else ContextCompat.getColor(this, R.color.tb_text_secondary)
        )

        btnLockCancel.visibility = if (mode == LockMode.UNLOCK) View.GONE else View.VISIBLE
        btnLockReset.visibility = if (mode == LockMode.CONFIRM_PATTERN) View.VISIBLE else View.GONE

        patternLockView.reset()
        appLockOverlay.visibility = View.VISIBLE
        appLockOverlay.bringToFront()
        appLockOverlay.alpha = 1f
    }

    private fun hideLockOverlay() {
        pendingPattern = null
        patternLockView.reset()
        appLockOverlay.visibility = View.GONE
        isLockOverlayOpen = false
    }

    private fun setLockError(msg: String) {
        lockSubtitle.text = msg
        lockSubtitle.setTextColor(Color.parseColor("#F87171"))
        patternLockView.showError()
    }

    private fun handlePatternCompleted(pattern: List<Int>) {
        when (lockMode) {
            LockMode.UNLOCK -> {
                if (store.verifyAppLockPattern(pattern)) {
                    isSessionUnlocked = true
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({ hideLockOverlay() }, 180L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
            LockMode.SET_PATTERN -> {
                if (pattern.size < 4) {
                    setLockError("Connect at least 4 dots")
                } else {
                    pendingPattern = pattern
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({
                        showLockOverlay(LockMode.CONFIRM_PATTERN)
                    }, 180L)
                }
            }
            LockMode.CONFIRM_PATTERN -> {
                val first = pendingPattern
                if (first != null && first == pattern) {
                    store.saveAppLockPattern(pattern)
                    isSessionUnlocked = true
                    patternLockView.showSuccess(220L)
                    uiHandler.postDelayed({
                        hideLockOverlay()
                        Toast.makeText(this, "Pattern lock enabled", Toast.LENGTH_SHORT).show()
                    }, 220L)
                } else {
                    setLockError("Patterns didn't match — try again")
                }
            }
            LockMode.VERIFY_TO_DISABLE -> {
                if (store.verifyAppLockPattern(pattern)) {
                    store.clearAppLockPattern()
                    patternLockView.showSuccess(200L)
                    uiHandler.postDelayed({
                        hideLockOverlay()
                        Toast.makeText(this, "Pattern lock turned OFF", Toast.LENGTH_SHORT).show()
                    }, 200L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
            LockMode.VERIFY_TO_CHANGE -> {
                if (store.verifyAppLockPattern(pattern)) {
                    patternLockView.showSuccess(180L)
                    uiHandler.postDelayed({
                        showLockOverlay(LockMode.SET_PATTERN)
                    }, 180L)
                } else {
                    setLockError("Wrong pattern — try again")
                }
            }
        }
    }

    private fun handleAppLockMenuAction() {
        if (!store.appLockEnabled || !store.hasAppLockPattern()) {
            showLockOverlay(LockMode.SET_PATTERN)
            return
        }
        AlertDialog.Builder(this)
            .setTitle("App Lock (Pattern)")
            .setItems(arrayOf("Turn OFF Pattern Lock", "Change Pattern", "Cancel")) { _, choice ->
                when (choice) {
                    0 -> showLockOverlay(LockMode.VERIFY_TO_DISABLE)
                    1 -> showLockOverlay(LockMode.VERIFY_TO_CHANGE)
                }
            }
            .show()
    }

    private fun openExternalAppLockManager() {
        val manager = AppLockManagerDialog(
            activity = this,
            store = store,
            onNeedPatternSetup = { showLockOverlay(LockMode.SET_PATTERN) },
            onPermissionLaunch = { pendingRefreshAppLock = true }
        )
        appLockManagerDialog = manager
        manager.show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_SESSION_UNLOCKED, isSessionUnlocked)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        super.onPause()
        if (::ytMusicController.isInitialized && ytMusicController.isPlaying) {
            ytMusicController.onHostPause()
            val track = ytMusicController.currentTrack
            if (track != null && !isFinishing) {
                BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasMusicActive = ::ytMusicController.isInitialized && ytMusicController.currentTrack != null && ytMusicController.isPlaying
        if (!hasMusicActive) {
            stopBackgroundService()
        }
        // Keep all open tabs (chat / Gmail / OTP) awake so messages arrive even in background tabs
        tabManager.tabs.forEach { t ->
            try {
                t.webView.onResume()
            } catch (_: Exception) {
            }
        }
        try {
            tabManager.activeTab?.webView?.resumeTimers()
        } catch (_: Exception) {
        }
        if (::ytMusicController.isInitialized) {
            ytMusicController.onHostResume()
        }
        if (pendingRefreshAppLock) {
            pendingRefreshAppLock = false
            appLockManagerDialog?.takeIf { it.isShowing() }?.refreshPermissions()
        }
        AppLockService.syncState(this, store)
    }

    override fun onStop() {
        super.onStop()
        persistOpenTabs(flush = true)
        val hasActivePage = !tabManager.activeTab?.url.isNullOrBlank() &&
            tabManager.activeTab?.url != "about:blank" &&
            !BrowserStore.isBuiltInAppUrl(tabManager.activeTab?.url)
        val track = if (::ytMusicController.isInitialized) ytMusicController.currentTrack else null
        val hasMusicPlaying = ::ytMusicController.isInitialized && ytMusicController.isPlaying && track != null
        if (hasMusicPlaying && track != null && !isFinishing) {
            BackgroundPlayService.startOrUpdateMusic(this, track.title, track.artist, true)
        } else if (store.backgroundPlayEnabled && hasActivePage && !isFinishing) {
            startBackgroundServiceIfAllowed()
        }
    }

    override fun onDestroy() {
        persistOpenTabs(flush = true)
        uiHandler.removeCallbacksAndMessages(null)
        BackgroundPlayService.mediaCommandListener = null
        if (::ytMusicController.isInitialized) {
            ytMusicController.onHostDestroy()
        }
        stopBackgroundService()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(BackgroundPlayService.EXTRA_OPEN_MUSIC, false)) {
            openYouTubeMusicApp()
            return
        }
        val incomingUrl = intent.dataString
        if (!incomingUrl.isNullOrBlank()) {
            tabManager.createTab(initialUrl = incomingUrl, isIncognito = false, switchToTab = true)
            persistOpenTabs()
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

    private fun safeProfileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        if (cleaned.isBlank() || cleaned.equals("Default", ignoreCase = true) || cleaned == "default") {
            return "default"
        }
        return cleaned.take(40)
    }

    private fun profileColorFor(profileId: String): Int {
        val palette = intArrayOf(
            Color.parseColor("#10B981"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#06B6D4"),
            Color.parseColor("#F97316"),
            Color.parseColor("#8B5CF6")
        )
        val idx = (profileId.hashCode() and Int.MAX_VALUE) % palette.size
        return palette[idx]
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isIncognito: Boolean, profileId: String = "default"): WebView {
        val webView = BackgroundWebView(this) { store.backgroundPlayEnabled }

        // Bind isolated WebView profile BEFORE any loadUrl() or CookieManager access
        val safeName = safeProfileName(profileId)
        var appliedIsolatedProfile = false
        if (!isIncognito && safeName != "default" && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                val profile = ProfileStore.getInstance().getOrCreateProfile(safeName)
                WebViewCompat.setProfile(webView, safeName)
                profile.cookieManager.setAcceptCookie(true)
                profile.cookieManager.setAcceptThirdPartyCookies(webView, true)
                appliedIsolatedProfile = true
            } catch (_: Exception) {
                appliedIsolatedProfile = false
            }
        }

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            settings.offscreenPreRaster = false
        }
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        if (store.desktopMode) {
            settings.userAgentString = DESKTOP_USER_AGENT
        }

        if (!appliedIsolatedProfile) {
            try {
                CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !isIncognito)
            } catch (_: Exception) {
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: ""
                if (scheme == "http" || scheme == "https") {
                    val tab = tabManager.tabs.find { it.webView === view }
                    if (tab?.isDesktopMode == true && request.isForMainFrame) {
                        val original = uri.toString()
                        val forcedDesktop = toDesktopUrl(original)
                        if (forcedDesktop != original) {
                            view?.loadUrl(forcedDesktop, mapOf("Cache-Control" to "no-cache"))
                            return true
                        }
                    }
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
                // CRITICAL FIX: Never let about:blank overwrite a tab's real URL or title!
                if (url.isNullOrBlank() || url == "about:blank") return
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null) {
                    tab.url = url
                    tab.showingHome = false
                    if (tab.isDesktopMode) {
                        view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                    }
                }
                if (store.adBlockEnabled && AdBlockEngine.isYouTubeHost(url)) {
                    view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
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
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab?.isDesktopMode == true) {
                    view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                }
                if (store.adBlockEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
                    if (AdBlockEngine.isYouTubeHost(url)) {
                        view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
                    }
                }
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
                    if (!tab.isIncognito) {
                        store.addHistory(tab.title, tab.url)
                        persistOpenTabs()
                    }
                    if (tab.isDesktopMode) {
                        view?.evaluateJavascript(DESKTOP_VIEWPORT_JS, null)
                    }
                }
                if (store.adBlockEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
                    if (AdBlockEngine.isYouTubeHost(url)) {
                        view?.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
                    }
                }
                if (store.backgroundPlayEnabled) {
                    view?.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
                }
                tabManager.hibernateIdleTabsIfNeeded()
                if (view === tabManager.activeTab?.webView) {
                    pageProgress.visibility = View.GONE
                    syncUi()
                    val finishedTab = tabManager.activeTab
                    uiHandler.postDelayed({
                        if (finishedTab != null && !isRecentsOpen && !isSettingsOpen && finishedTab === tabManager.activeTab && !finishedTab.showingHome) {
                            tabManager.captureViewWithPixelCopy(window, finishedTab.webView, finishedTab, uiHandler) { }
                        }
                    }, 450L)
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
                val parentTab = tabManager.tabs.find { it.webView === view }
                val sourceIncognito = parentTab?.isIncognito ?: false
                val sourceProfileId = parentTab?.profileId ?: "default"
                val sourceProfileLabel = parentTab?.profileLabel ?: ""
                val newTab = tabManager.createTab(
                    initialUrl = "",
                    isIncognito = sourceIncognito,
                    switchToTab = true,
                    profileId = sourceProfileId,
                    profileLabel = sourceProfileLabel
                )
                newTab.showingHome = false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                transport.webView = newTab.webView
                resultMsg.sendToTarget()
                if (!newTab.isIncognito) persistOpenTabs()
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
            persistOpenTabs()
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

        btnPageMenu.setOnClickListener { showPageMenu() }
        btnHomeEdit.setOnClickListener { toggleHomeEditMode() }
        btnHomeApps.setOnClickListener { openAppsHubOverlay() }
        findViewById<ImageButton>(R.id.btnHomeSettings).setOnClickListener { showSettingsHubDialog() }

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

    private fun toDesktopUrl(rawUrl: String): String {
        return try {
            val uri = Uri.parse(rawUrl)
            val host = uri.host?.lowercase() ?: return rawUrl
            val isYouTube = host == "m.youtube.com" || host == "youtube.com" || host == "www.youtube.com"
            if (isYouTube) {
                val builder = uri.buildUpon().authority("www.youtube.com").clearQuery()
                for (name in uri.queryParameterNames) {
                    if (name.equals("app", true) || name.equals("persist_app", true)) continue
                    uri.getQueryParameters(name).forEach { v -> builder.appendQueryParameter(name, v) }
                }
                builder.appendQueryParameter("persist_app", "1")
                builder.appendQueryParameter("app", "desktop")
                return builder.build().toString()
            }
            val newHost = when {
                host == "mobile.twitter.com" || host == "m.twitter.com" -> "x.com"
                host.contains(".m.wikipedia.org") -> host.replace(".m.wikipedia.org", ".wikipedia.org")
                host.startsWith("m.") && host.length > 2 -> "www." + host.removePrefix("m.")
                else -> return rawUrl
            }
            uri.buildUpon().authority(newHost).build().toString()
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun toMobileUrl(rawUrl: String): String {
        return try {
            val uri = Uri.parse(rawUrl)
            val host = uri.host?.lowercase() ?: return rawUrl
            val isYouTube = host == "www.youtube.com" || host == "youtube.com" || host == "m.youtube.com"
            if (isYouTube) {
                val builder = uri.buildUpon().authority("m.youtube.com").clearQuery()
                for (name in uri.queryParameterNames) {
                    if (name.equals("app", true) || name.equals("persist_app", true)) continue
                    uri.getQueryParameters(name).forEach { v -> builder.appendQueryParameter(name, v) }
                }
                builder.appendQueryParameter("persist_app", "1")
                builder.appendQueryParameter("app", "m")
                return builder.build().toString()
            }
            if (host == "www.facebook.com") {
                return uri.buildUpon().authority("m.facebook.com").build().toString()
            }
            rawUrl
        } catch (_: Exception) {
            rawUrl
        }
    }

    private fun applyDesktopModeToTab(tab: BrowserTab, enabled: Boolean, reloadNow: Boolean = true) {
        tab.isDesktopMode = enabled
        val settings = tab.webView.settings
        settings.userAgentString = if (enabled) DESKTOP_USER_AGENT else defaultMobileUserAgent
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false

        if (!reloadNow) return
        val current = tab.url
        if (current.isBlank() || current == "about:blank") return

        val targetUrl = if (enabled) toDesktopUrl(current) else toMobileUrl(current)
        tab.url = targetUrl
        tab.showingHome = false
        tab.previewBitmap?.recycle()
        tab.previewBitmap = null
        tab.webView.stopLoading()
        tab.webView.loadUrl(targetUrl, mapOf("Cache-Control" to "no-cache", "Pragma" to "no-cache"))
        persistOpenTabs()
        syncUi()
    }

    private fun openYouTubeMusicApp() {
        if (!::ytMusicController.isInitialized) return
        val existingIdx = tabManager.findYtMusicTabIndex()
        val track = ytMusicController.currentTrack
        val label = if (track != null) "YouTube Music · ${track.title}" else "YouTube Music"
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].title = label
            tabManager.tabs[existingIdx].showingHome = false
        } else {
            tabManager.createTab(
                initialUrl = BrowserStore.APP_URI_YT_MUSIC,
                isIncognito = false,
                switchToTab = true,
                profileId = "default",
                profileLabel = "APP",
                initialDesktopMode = false,
                initialTitle = label,
                initialShowingHome = false,
                loadImmediately = false
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
        ytMusicController.openOverlay()
    }

    private fun openBuiltInApp(appUri: String) {
        when {
            BrowserStore.isYtMusicUrl(appUri) -> openYouTubeMusicApp()
            BrowserStore.isTurboSaverUrl(appUri) -> openTurboSaverApp()
            BrowserStore.isExamStudioUrl(appUri) -> openExamStudioApp()
        }
    }

    private fun openOrCreateAppTab(appUri: String, title: String) {
        val existingIdx = tabManager.findBuiltInAppTabIndex(appUri)
        if (existingIdx >= 0) {
            tabManager.switchTo(existingIdx)
            tabManager.tabs[existingIdx].title = title
            tabManager.tabs[existingIdx].showingHome = false
        } else {
            tabManager.createTab(
                initialUrl = appUri,
                isIncognito = false,
                switchToTab = true,
                profileId = "default",
                profileLabel = "APP",
                initialDesktopMode = false,
                initialTitle = title,
                initialShowingHome = false,
                loadImmediately = false
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
    }

    private fun openTurboSaverApp() {
        if (!::turboSaverController.isInitialized) return
        openOrCreateAppTab(BrowserStore.APP_URI_TURBO_SAVER, "Turbo Saver")
        turboSaverController.openOverlay()
    }

    private fun openExamStudioApp() {
        if (!::examStudioController.isInitialized) return
        openOrCreateAppTab(BrowserStore.APP_URI_EXAM_STUDIO, "Exam Studio")
        examStudioController.openOverlay()
    }

    private fun navigateSite(site: QuickSite) {
        if (BrowserStore.isBuiltInAppUrl(site.url)) {
            openBuiltInApp(site.url)
            return
        }
        val rawTarget = resolveInputToUrl(site.url)
        val group = store.getAccountGroups().find { it.id == site.groupId }
        val resolvedProfileId = group?.profileId ?: site.profileId
        val resolvedLabel = when {
            group != null && !group.isOther -> group.name
            else -> site.profileLabel
        }
        val siteProfile = safeProfileName(resolvedProfileId)
        val active = tabManager.activeTab
        val activeIsEmptyBlank = active != null &&
            !active.isIncognito &&
            (active.url.isBlank() || active.url == "about:blank") &&
            active.pendingUrl.isBlank() &&
            safeProfileName(active.profileId) == siteProfile

        if (activeIsEmptyBlank && active != null) {
            val target = if (active.isDesktopMode) toDesktopUrl(rawTarget) else rawTarget
            active.url = target
            active.showingHome = false
            active.title = FaviconLoader.hostOf(target).ifBlank { site.name }
            active.previewBitmap = null
            active.webView.loadUrl(target)
        } else {
            val target = if (store.desktopMode) toDesktopUrl(rawTarget) else rawTarget
            // Always create a dedicated tab per app shortcut so pressing Back returns cleanly to Home
            // instead of navigating backwards into a previously opened app in the same account.
            tabManager.createTab(
                initialUrl = target,
                isIncognito = false,
                switchToTab = true,
                profileId = siteProfile,
                profileLabel = resolvedLabel,
                initialDesktopMode = store.desktopMode
            )
        }
        persistOpenTabs()
        urlInput.clearFocus()
        syncUi()
    }

    private fun navigateActiveTab(rawInput: String) {
        val rawTarget = resolveInputToUrl(rawInput)
        val active = tabManager.activeTab ?: tabManager.createTab(initialDesktopMode = store.desktopMode)
        val target = if (active.isDesktopMode) toDesktopUrl(rawTarget) else rawTarget
        active.url = target
        active.showingHome = false
        active.title = FaviconLoader.hostOf(target).ifBlank { target }
        active.previewBitmap = null
        active.webView.loadUrl(target)
        persistOpenTabs()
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
            // Keep snapshot & full WebView history intact — return cleanly to Home
            tabManager.captureActiveSnapshot()
            active.showingHome = true
            persistOpenTabs()
        } else {
            finish()
        }
        syncUi()
    }

    private fun syncUi() {
        val active = tabManager.activeTab
        val hasRealUrl = !active?.url.isNullOrBlank() &&
            active?.url != "about:blank" &&
            !BrowserStore.isBuiltInAppUrl(active?.url)
        val showWeb = active != null && !active.showingHome && hasRealUrl

        val musicOpen = ::ytMusicController.isInitialized && ytMusicController.isOpen
        val saverOpen = ::turboSaverController.isInitialized && turboSaverController.isOpen
        val examOpen = ::examStudioController.isInitialized && examStudioController.isOpen
        val overlayCovering = isRecentsOpen || isSettingsOpen || isAppsHubOpen || musicOpen || saverOpen || examOpen
        homeScreen.visibility = if (showWeb || overlayCovering) View.GONE else View.VISIBLE
        bottomDockOuter.visibility = if (overlayCovering) View.GONE else View.VISIBLE
        webViewContainer.visibility = if (showWeb && !overlayCovering) View.VISIBLE else if (showWeb) View.INVISIBLE else View.GONE
        val showWallpaper = hasActiveWallpaper && (!showWeb || overlayCovering)
        appWallpaperBg.visibility = if (showWallpaper) View.VISIBLE else View.GONE
        appWallpaperScrim.visibility = if (showWallpaper) View.VISIBLE else View.GONE
        btnReload.visibility = if (showWeb && !overlayCovering) View.VISIBLE else View.GONE
        btnPageMenu.visibility = if (showWeb && !overlayCovering) View.VISIBLE else View.GONE
        if (::ytMusicController.isInitialized) {
            if (overlayCovering) {
                findViewById<FrameLayout>(R.id.musicMiniPlayerContainer).visibility = View.GONE
            } else {
                ytMusicController.updateExternalMiniPlayer()
            }
        }
        if (showWeb) btnPageMenu.bringToFront()

        val displayHost = if (showWeb) {
            FaviconLoader.hostOf(active?.url.orEmpty()).ifBlank { active?.url.orEmpty() }
        } else {
            ""
        }
        if (!urlInput.hasFocus()) {
            urlInput.setText(displayHost)
        }
        btnTabs.text = tabManager.tabs.size.toString()

        if (showWallpaper) {
            bottomDockOuter.setBackgroundColor(Color.parseColor("#2E070B14"))
        } else {
            bottomDockOuter.setBackgroundColor(ContextCompat.getColor(this, R.color.tb_background))
        }

        val dockBg = bottomBar.background as? GradientDrawable
        dockBg?.setColor(
            when {
                active?.isIncognito == true && showWallpaper -> Color.parseColor("#992E1065")
                active?.isIncognito == true -> Color.parseColor("#2E1065")
                showWallpaper -> Color.parseColor("#7A0E1523")
                else -> ContextCompat.getColor(this, R.color.tb_surface)
            }
        )
        dockBg?.setStroke(
            dp(1),
            if (showWallpaper) Color.parseColor("#44FFFFFF")
            else ContextCompat.getColor(this, R.color.tb_border)
        )
        val inputBg = urlInputContainer.background as? GradientDrawable
        inputBg?.setColor(
            if (showWallpaper) Color.parseColor("#501E293B")
            else ContextCompat.getColor(this, R.color.tb_surface_elevated)
        )
        if (!showWeb) {
            renderRecentEntries()
        }
    }

    private fun parseGroupColor(hex: String): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor("#0EA5E9")
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun renderQuickSites() {
        quickSitesContainer.removeAllViews()
        val groups = store.getAccountGroups()
        val sites = store.getQuickSites()

        if (groups.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(22), dp(28), dp(22), dp(26))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(Color.parseColor("#E60E1523"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"), dp(5).toFloat(), dp(4).toFloat())
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12); bottomMargin = dp(14) }
            }

            emptyCard.addView(TextView(this).apply {
                text = "Clean Home — No tabs yet"
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })

            emptyCard.addView(TextView(this).apply {
                text = "Create your own account tabs and add only the apps you want."
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            })

            emptyCard.addView(Button(this).apply {
                text = "+ Create Account Tab"
                isAllCaps = false
                textSize = 13f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(ContextCompat.getColor(this@MainActivity, R.color.tb_accent))
                }
                setPadding(dp(20), dp(10), dp(20), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(16) }
                setOnClickListener { showAddOrEditGroupDialog(null) }
            })

            emptyCard.addView(TextView(this).apply {
                text = "Restore Default Tabs"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#60A5FA"))
                setPadding(dp(12), dp(10), dp(12), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
                setOnClickListener {
                    store.restoreDefaultSpacesAndApps()
                    renderQuickSites()
                    Toast.makeText(this@MainActivity, "Default tabs restored", Toast.LENGTH_SHORT).show()
                }
            })

            quickSitesContainer.addView(emptyCard)
            renderRecentEntries()
            return
        }

        val otherGroupId = groups.find { it.isOther || it.id == "grp-other" }?.id ?: groups.lastOrNull()?.id ?: "grp-other"

        for (group in groups) {
            val groupColor = parseGroupColor(group.colorHex)
            val groupSites = sites.filter { s ->
                s.groupId == group.id || (s.groupId.isBlank() && group.id == otherGroupId)
            }

            // Wrapper for folder tab ear + horizontal scroll card (NO per-row edit icon)
            val groupWrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            }

            // Top-left folder tab header showing the user's account/Gmail name
            val tabEar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(5), dp(14), dp(5))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(
                        dp(13).toFloat(), dp(13).toFloat(),
                        dp(13).toFloat(), dp(13).toFloat(),
                        0f, 0f,
                        0f, 0f
                    )
                    setColor(if (hasActiveWallpaper) Color.parseColor("#660E1523") else Color.parseColor("#0E1523"))
                    setStroke(dp(1), withAlpha(groupColor, 215))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(groupColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                    marginEnd = dp(6)
                }
            }

            val groupTitle = TextView(this).apply {
                text = group.name
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            tabEar.addView(dot)
            tabEar.addView(groupTitle)

            // Glowing bordered card container with single horizontal scrollable row
            val cardFrame = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(
                        0f, 0f,
                        dp(18).toFloat(), dp(18).toFloat(),
                        dp(18).toFloat(), dp(18).toFloat(),
                        dp(18).toFloat(), dp(18).toFloat()
                    )
                    setColor(if (hasActiveWallpaper) Color.parseColor("#580E1523") else Color.parseColor("#F00E1523"))
                    setStroke(dp(1), withAlpha(groupColor, 205))
                }
                elevation = dp(3).toFloat()
                clipChildren = false
                clipToPadding = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = -dp(1) }
            }

            val hScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                clipChildren = false
                clipToPadding = false
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val rowStrip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                clipChildren = false
                clipToPadding = false
                setPadding(dp(10), dp(10), dp(10), dp(10))
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val orderedSiteIds = groupSites.map { it.id }.toMutableList()
            val appCells = mutableListOf<View>()
            val slotStepPx = dp(72).toFloat()
            val accentColor = ContextCompat.getColor(this, R.color.tb_accent)

            groupSites.forEachIndexed { startIdx, site ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(3), dp(2), dp(3), dp(2))
                    layoutParams = LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(4)
                    }
                    setOnClickListener {
                        if (homeEditMode) {
                            showEditSiteDialog(site)
                        } else {
                            navigateSite(site)
                        }
                    }
                }

                val iconFrame = FrameLayout(this).apply {
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(15).toFloat()
                        setColor(FaviconLoader.brandColorFor(site.url.ifBlank { site.name }))
                        if (homeEditMode) {
                            setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                        } else {
                            setStroke(dp(1), withAlpha(groupColor, 110))
                        }
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(50), dp(50))
                }

                val letterFallback = TextView(this).apply {
                    text = site.name.trim().firstOrNull()?.uppercase() ?: "W"
                    textSize = 18f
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
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                    visibility = View.GONE
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }

                iconFrame.addView(letterFallback)
                iconFrame.addView(faviconView)

                if (BrowserStore.isBuiltInAppUrl(site.url)) {
                    val (bgHex, iconRes) = when {
                        BrowserStore.isYtMusicUrl(site.url) -> "#FF0033" to R.drawable.ic_youtube_music
                        BrowserStore.isTurboSaverUrl(site.url) -> "#0EA5E9" to R.drawable.ic_turbo_saver
                        else -> "#10B981" to R.drawable.ic_exam_studio
                    }
                    iconFrame.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(15).toFloat()
                        setColor(Color.parseColor(bgHex))
                        if (homeEditMode) {
                            setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                        } else {
                            setStroke(dp(1), withAlpha(groupColor, 140))
                        }
                    }
                    letterFallback.visibility = View.GONE
                    faviconView.setPadding(dp(5), dp(5), dp(5), dp(5))
                    faviconView.setImageResource(iconRes)
                    faviconView.visibility = View.VISIBLE
                } else {
                    FaviconLoader.loadInto(site.url, faviconView) {
                        iconFrame.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = dp(15).toFloat()
                            setColor(Color.WHITE)
                            if (homeEditMode) {
                                setStroke(dp(2), accentColor, dp(4).toFloat(), dp(3).toFloat())
                            } else {
                                setStroke(dp(1), withAlpha(groupColor, 120))
                            }
                        }
                        letterFallback.visibility = View.GONE
                        faviconView.visibility = View.VISIBLE
                    }
                }

                val label = TextView(this).apply {
                    text = site.name
                    textSize = 10.5f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                }

                cell.addView(iconFrame)
                cell.addView(label)
                appCells.add(cell)
                rowStrip.addView(cell)

                // Launcher-style hold-and-drag reordering inside this account row (no popup menu!)
                attachHoldDragReorder(
                    cell = cell,
                    startIdx = startIdx,
                    site = site,
                    groupId = group.id,
                    hScroll = hScroll,
                    appCells = appCells,
                    orderedSiteIds = orderedSiteIds,
                    slotStepPx = slotStepPx
                )
            }

            // Always ONE empty dashed + Add icon at the end of EVERY row
            val addCell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                setPadding(dp(3), dp(2), dp(3), dp(2))
                layoutParams = LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener { showAddSiteDialog(preselectedGroupId = group.id) }
            }

            val addFrame = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(15).toFloat()
                    setColor(Color.parseColor("#0FFFFFFF"))
                    setStroke(dp(1), withAlpha(groupColor, 140), dp(4).toFloat(), dp(3).toFloat())
                }
                layoutParams = LinearLayout.LayoutParams(dp(50), dp(50))
            }

            val plusIcon = ImageView(this).apply {
                setImageResource(R.drawable.ic_nav_plus)
                setColorFilter(Color.parseColor("#CBD5E1"))
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20)).apply {
                    gravity = Gravity.CENTER
                }
            }
            addFrame.addView(plusIcon)

            val addLabel = TextView(this).apply {
                text = "Add"
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            addCell.addView(addFrame)
            addCell.addView(addLabel)
            rowStrip.addView(addCell)

            hScroll.addView(rowStrip)
            val savedScroll = groupScrollPositions[group.id] ?: 0
            if (savedScroll > 0) {
                hScroll.post { hScroll.scrollTo(savedScroll, 0) }
            }
            cardFrame.addView(hScroll)
            groupWrapper.addView(tabEar)
            groupWrapper.addView(cardFrame)
            quickSitesContainer.addView(groupWrapper)
        }
        renderRecentEntries()
    }

    private fun toggleHomeEditMode() {
        homeEditMode = !homeEditMode
        updateHomeEditButtonUi()
        renderQuickSites()
        Toast.makeText(
            this,
            if (homeEditMode) "Edit mode ON · Tap any app to edit or remove" else "Edit mode OFF",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateHomeEditButtonUi() {
        val accent = ContextCompat.getColor(this, R.color.tb_accent)
        val muted = ContextCompat.getColor(this, R.color.tb_text_secondary)
        if (homeEditMode) {
            btnHomeEdit.alpha = 1f
            btnHomeEdit.setColorFilter(accent)
            btnHomeEdit.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(withAlpha(accent, 42))
                setStroke(dp(1), withAlpha(accent, 180))
            }
        } else {
            btnHomeEdit.alpha = 0.72f
            btnHomeEdit.setColorFilter(muted)
            btnHomeEdit.background = null
        }
    }

    private fun persistOpenTabs(flush: Boolean = false) {
        if (!::tabManager.isInitialized) return
        uiHandler.removeCallbacks(persistTabsRunnable)
        if (flush) {
            val (tabs, activeIdx) = tabManager.exportPersistableTabs()
            store.saveOpenTabs(tabs, activeIdx, flush = true)
        } else {
            uiHandler.postDelayed(persistTabsRunnable, 350L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHoldDragReorder(
        cell: View,
        startIdx: Int,
        site: QuickSite,
        groupId: String,
        hScroll: HorizontalScrollView,
        appCells: List<View>,
        orderedSiteIds: MutableList<String>,
        slotStepPx: Float
    ) {
        val touchSlopPx = dp(10).toFloat()
        val edgeZonePx = dp(44).toFloat()
        val autoScrollStepPx = dp(7)
        val scrollLoc = IntArray(2)

        var downRawX = 0f
        var downRawY = 0f
        var dragStartRawX = 0f
        var dragStartScrollX = 0
        var lastRawX = 0f
        var currentIdx = startIdx
        var isDragging = false
        var pendingHold = false

        fun updatePositions(rawX: Float) {
            val deltaX = (rawX - dragStartRawX) + (hScroll.scrollX - dragStartScrollX)
            cell.translationX = deltaX
            val slotDelta = Math.round(deltaX / slotStepPx)
            val newIdx = (startIdx + slotDelta).coerceIn(0, appCells.lastIndex)
            if (newIdx != currentIdx) {
                currentIdx = newIdx
                cell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                appCells.forEachIndexed { idx, sibling ->
                    if (idx == startIdx) return@forEachIndexed
                    val targetTx = when {
                        currentIdx > startIdx && idx in (startIdx + 1)..currentIdx -> -slotStepPx
                        currentIdx < startIdx && idx in currentIdx until startIdx -> slotStepPx
                        else -> 0f
                    }
                    sibling.animate().translationX(targetTx).setDuration(130).start()
                }
            }
        }

        val autoScrollRunnable = object : Runnable {
            override fun run() {
                if (!isDragging) return
                hScroll.getLocationOnScreen(scrollLoc)
                val localX = lastRawX - scrollLoc[0]
                var scrolled = false
                if (localX < edgeZonePx && hScroll.scrollX > 0) {
                    hScroll.scrollBy(-autoScrollStepPx, 0)
                    scrolled = true
                } else if (localX > hScroll.width - edgeZonePx && hScroll.canScrollHorizontally(1)) {
                    hScroll.scrollBy(autoScrollStepPx, 0)
                    scrolled = true
                }
                if (scrolled) {
                    updatePositions(lastRawX)
                }
                uiHandler.postDelayed(this, 16L)
            }
        }

        val holdStartRunnable = Runnable {
            if (!pendingHold || isDragging) return@Runnable
            if (appCells.size <= 1) return@Runnable
            isDragging = true
            pendingHold = false
            dragStartRawX = lastRawX
            dragStartScrollX = hScroll.scrollX
            currentIdx = startIdx
            hScroll.requestDisallowInterceptTouchEvent(true)
            homeScreen.parent?.requestDisallowInterceptTouchEvent(true)
            cell.parent?.requestDisallowInterceptTouchEvent(true)
            cell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cell.z = 120f
            cell.elevation = dp(12).toFloat()
            cell.animate().scaleX(1.15f).scaleY(1.15f).alpha(0.92f).setDuration(110).start()
            uiHandler.removeCallbacks(autoScrollRunnable)
            uiHandler.postDelayed(autoScrollRunnable, 16L)
        }

        cell.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    pendingHold = true
                    isDragging = false
                    uiHandler.removeCallbacks(holdStartRunnable)
                    uiHandler.postDelayed(holdStartRunnable, APP_DRAG_HOLD_MS)
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    if (isDragging) {
                        hScroll.requestDisallowInterceptTouchEvent(true)
                        updatePositions(event.rawX)
                        true
                    } else {
                        val moved = abs(event.rawX - downRawX) > touchSlopPx || abs(event.rawY - downRawY) > touchSlopPx
                        if (moved && pendingHold) {
                            pendingHold = false
                            uiHandler.removeCallbacks(holdStartRunnable)
                        }
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = isDragging
                    pendingHold = false
                    isDragging = false
                    uiHandler.removeCallbacks(holdStartRunnable)
                    uiHandler.removeCallbacks(autoScrollRunnable)
                    hScroll.requestDisallowInterceptTouchEvent(false)
                    cell.parent?.requestDisallowInterceptTouchEvent(false)
                    homeScreen.parent?.requestDisallowInterceptTouchEvent(false)

                    if (wasDragging) {
                        val finalIdx = currentIdx
                        if (finalIdx != startIdx && startIdx in orderedSiteIds.indices && finalIdx in orderedSiteIds.indices) {
                            val movedId = orderedSiteIds.removeAt(startIdx)
                            orderedSiteIds.add(finalIdx, movedId)
                            store.saveGroupSiteOrder(groupId, orderedSiteIds)
                            groupScrollPositions[groupId] = hScroll.scrollX
                            val targetTx = (finalIdx - startIdx) * slotStepPx
                            cell.animate()
                                .translationX(targetTx)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(100)
                                .withEndAction {
                                    cell.z = 0f
                                    cell.elevation = 0f
                                    renderQuickSites()
                                }
                                .start()
                        } else {
                            appCells.forEach { sib ->
                                sib.animate().translationX(0f).setDuration(100).start()
                            }
                            cell.animate()
                                .translationX(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(110)
                                .withEndAction {
                                    cell.z = 0f
                                    cell.elevation = 0f
                                }
                                .start()
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    }

    private fun cellLongPressOptions(site: QuickSite) {
        val options = arrayOf("Move Left / Earlier (↑)", "Move Right / Later (↓)", "Edit App", "Remove Shortcut", "Cancel")
        AlertDialog.Builder(this)
            .setTitle(site.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (store.moveSiteInGroup(site.groupId, site.id, -1)) {
                            renderQuickSites()
                        } else {
                            Toast.makeText(this, "Already first in row", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        if (store.moveSiteInGroup(site.groupId, site.id, 1)) {
                            renderQuickSites()
                        } else {
                            Toast.makeText(this, "Already last in row", Toast.LENGTH_SHORT).show()
                        }
                    }
                    2 -> showEditSiteDialog(site)
                    3 -> {
                        val updated = store.getQuickSites().filterNot { it.id == site.id }
                        store.saveQuickSites(updated)
                        renderQuickSites()
                    }
                }
            }
            .show()
    }

    private fun renderRecentEntries() {
        val bookmarks = store.getBookmarks()
        val entries = if (bookmarks.isNotEmpty()) bookmarks else store.getHistory()
        if (entries.isEmpty()) {
            recentSection.visibility = View.GONE
            return
        }
        recentSection.visibility = View.VISIBLE
        recentSectionTitle.text = if (bookmarks.isNotEmpty()) "Bookmarks" else "Recently Visited"
        recentSitesContainer.removeAllViews()

        val surfaceColor = ContextCompat.getColor(this, R.color.tb_surface)
        val borderColor = ContextCompat.getColor(this, R.color.tb_border)
        val textPrimary = ContextCompat.getColor(this, R.color.tb_text_primary)
        val textSecondary = ContextCompat.getColor(this, R.color.tb_text_secondary)

        entries.take(4).forEach { entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(if (hasActiveWallpaper) Color.parseColor("#580F172A") else surfaceColor)
                    setStroke(dp(1), if (hasActiveWallpaper) Color.parseColor("#38FFFFFF") else borderColor)
                }
                setPadding(dp(12), dp(10), dp(14), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener { navigateActiveTab(entry.url) }
            }

            val iconBox = FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(FaviconLoader.brandColorFor(entry.url))
                }
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            }

            val letter = TextView(this).apply {
                text = entry.title.trim().firstOrNull()?.uppercase() ?: "W"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val img = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(5), dp(5), dp(5), dp(5))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            iconBox.addView(letter)
            iconBox.addView(img)
            FaviconLoader.loadInto(entry.url, img) {
                iconBox.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.WHITE)
                }
                letter.visibility = View.GONE
                img.visibility = View.VISIBLE
            }

            val stack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(12)
                }
            }
            stack.addView(TextView(this).apply {
                text = entry.title
                textSize = 13.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(textPrimary)
            })
            stack.addView(TextView(this).apply {
                text = FaviconLoader.hostOf(entry.url).ifBlank { entry.url }
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textSecondary)
            })

            card.addView(iconBox)
            card.addView(stack)
            recentSitesContainer.addView(card)
        }
    }

    private fun showManageHomeDialog() {
        val groups = store.getAccountGroups()
        val sites = store.getQuickSites()
        val itemLabels = mutableListOf<String>()
        groups.forEach { grp ->
            val count = sites.count { it.groupId == grp.id }
            val tag = if (grp.isOther) "General" else "Own login"
            itemLabels.add("${grp.name}  ($count apps · $tag)")
        }
        val newTabIdx = itemLabels.size
        itemLabels.add("+ Create New Account Tab")
        val clearIdx = itemLabels.size
        itemLabels.add("Clear All Defaults (Clean Home)")
        val restoreIdx = itemLabels.size
        itemLabels.add("Restore Default Tabs")

        AlertDialog.Builder(this)
            .setTitle("Select Tab to Manage")
            .setItems(itemLabels.toTypedArray()) { _, which ->
                when {
                    which < groups.size -> showSelectedGroupManagerDialog(groups[which])
                    which == newTabIdx -> showAddOrEditGroupDialog(null)
                    which == clearIdx -> {
                        AlertDialog.Builder(this)
                            .setTitle("Clear All Tabs & Apps?")
                            .setMessage("This removes all default tabs and shortcuts so you can start with a completely clean Home screen.")
                            .setPositiveButton("Clear All") { _, _ ->
                                store.clearAllSpacesAndApps()
                                renderQuickSites()
                                Toast.makeText(this, "Home cleared — add your own tabs anytime", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    which == restoreIdx -> {
                        store.restoreDefaultSpacesAndApps()
                        renderQuickSites()
                        Toast.makeText(this, "Default tabs restored", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSelectedGroupManagerDialog(group: AccountGroup) {
        val freshGroup = store.getAccountGroups().find { it.id == group.id } ?: group
        val count = store.getQuickSites().count { it.groupId == freshGroup.id }
        val actions = arrayOf(
            "Manage & Reorder Apps ($count)",
            "Add App to ${freshGroup.name}",
            "Edit Tab Name / Color",
            "Delete Tab & Its Apps",
            "Back"
        )
        AlertDialog.Builder(this)
            .setTitle(freshGroup.name)
            .setItems(actions) { _, act ->
                when (act) {
                    0 -> showReorderGroupAppsDialog(freshGroup)
                    1 -> showAddSiteDialog(preselectedGroupId = freshGroup.id)
                    2 -> showAddOrEditGroupDialog(freshGroup)
                    3 -> {
                        AlertDialog.Builder(this)
                            .setTitle("Delete ${freshGroup.name}?")
                            .setMessage("This removes the tab and its $count apps.")
                            .setPositiveButton("Delete") { _, _ ->
                                val nextGroups = store.getAccountGroups().filterNot { it.id == freshGroup.id }
                                val nextSites = store.getQuickSites().filterNot { it.groupId == freshGroup.id }
                                store.saveAccountGroups(nextGroups)
                                store.saveQuickSites(nextSites)
                                renderQuickSites()
                                Toast.makeText(this, "Deleted ${freshGroup.name}", Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    4 -> showManageHomeDialog()
                }
            }
            .show()
    }

    private fun showReorderGroupAppsDialog(group: AccountGroup) {
        val groupSites = store.getQuickSites().filter { it.groupId == group.id }
        if (groupSites.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("${group.name} Apps")
                .setMessage("No apps inside ${group.name} yet.")
                .setPositiveButton("+ Add App") { _, _ -> showAddSiteDialog(preselectedGroupId = group.id) }
                .setNegativeButton("Back") { _, _ -> showSelectedGroupManagerDialog(group) }
                .show()
            return
        }

        val labels = groupSites.mapIndexed { idx, s ->
            "${idx + 1}. ${s.name}  (${FaviconLoader.hostOf(s.url)})"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("${group.name} — Reorder Apps")
            .setItems(labels) { _, index ->
                val site = groupSites[index]
                val actions = arrayOf(
                    "Move Left / Earlier (↑)",
                    "Move Right / Later (↓)",
                    "Edit App",
                    "Remove App",
                    "Back"
                )
                AlertDialog.Builder(this)
                    .setTitle("${index + 1}. ${site.name}")
                    .setItems(actions) { _, act ->
                        when (act) {
                            0 -> {
                                if (store.moveSiteInGroup(group.id, site.id, -1)) {
                                    renderQuickSites()
                                } else {
                                    Toast.makeText(this, "Already first", Toast.LENGTH_SHORT).show()
                                }
                                showReorderGroupAppsDialog(group)
                            }
                            1 -> {
                                if (store.moveSiteInGroup(group.id, site.id, 1)) {
                                    renderQuickSites()
                                } else {
                                    Toast.makeText(this, "Already last", Toast.LENGTH_SHORT).show()
                                }
                                showReorderGroupAppsDialog(group)
                            }
                            2 -> showEditSiteDialog(site)
                            3 -> {
                                val updated = store.getQuickSites().filterNot { it.id == site.id }
                                store.saveQuickSites(updated)
                                renderQuickSites()
                                showReorderGroupAppsDialog(group)
                            }
                            4 -> showReorderGroupAppsDialog(group)
                        }
                    }
                    .show()
            }
            .setPositiveButton("+ Add App") { _, _ -> showAddSiteDialog(preselectedGroupId = group.id) }
            .setNegativeButton("Back") { _, _ -> showSelectedGroupManagerDialog(group) }
            .show()
    }

    private fun showAddOrEditGroupDialog(existing: AccountGroup?) {
        val palette = listOf("#0EA5E9", "#D946EF", "#22C55E", "#F59E0B", "#8B5CF6", "#F43F5E")
        val paletteNames = arrayOf("Cyan Blue", "Magenta", "Neon Green", "Amber Gold", "Violet", "Coral Rose")
        var selectedHex = existing?.colorHex ?: palette[(store.getAccountGroups().size) % palette.size]

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }

        val nameInput = EditText(this).apply {
            hint = "Account / Gmail name (e.g. ZancyVerma)"
            setText(existing?.name.orEmpty())
        }
        val colorSpinner = Spinner(this)
        colorSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, paletteNames)
        val initialIdx = palette.indexOfFirst { it.equals(selectedHex, ignoreCase = true) }.coerceAtLeast(0)
        colorSpinner.setSelection(initialIdx)

        layout.addView(nameInput)
        layout.addView(TextView(this).apply {
            text = "Folder glow color"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(12), 0, dp(4))
        })
        layout.addView(colorSpinner)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "New Account Tab" else "Edit Account Tab")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val cleanName = nameInput.text.toString().trim()
                if (cleanName.isNotEmpty()) {
                    selectedHex = palette[colorSpinner.selectedItemPosition.coerceIn(palette.indices)]
                    val groups = store.getAccountGroups()
                    if (existing == null) {
                        val newId = "grp_${System.currentTimeMillis()}"
                        val newProfileId = "acct_${System.currentTimeMillis()}"
                        val newGrp = AccountGroup(newId, cleanName, selectedHex, newProfileId, false)
                        val otherIdx = groups.indexOfFirst { it.isOther || it.id == "grp-other" }
                        if (otherIdx >= 0) groups.add(otherIdx, newGrp) else groups.add(newGrp)
                        store.saveAccountGroups(groups)
                        Toast.makeText(this, "Added '$cleanName' tab", Toast.LENGTH_SHORT).show()
                    } else {
                        val idx = groups.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) {
                            groups[idx] = existing.copy(name = cleanName, colorHex = selectedHex)
                            store.saveAccountGroups(groups)
                            val updatedSites = store.getQuickSites().map {
                                if (it.groupId == existing.id && !existing.isOther) it.copy(profileLabel = cleanName) else it
                            }
                            store.saveQuickSites(updatedSites)
                            Toast.makeText(this, "Updated '$cleanName'", Toast.LENGTH_SHORT).show()
                        }
                    }
                    renderQuickSites()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showManageAppsListDialog() {
        showManageHomeDialog()
    }

    private fun showEditSiteDialog(site: QuickSite) {
        val groups = store.getAccountGroups()
        val groupNames = groups.map { it.name }.toTypedArray()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }
        val nameInput = EditText(this).apply {
            hint = "App name"
            setText(site.name)
        }
        val urlField = EditText(this).apply {
            hint = "URL"
            setText(site.url)
        }
        val groupSpinner = Spinner(this)
        groupSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groupNames)
        val initialIdx = groups.indexOfFirst { it.id == site.groupId }.coerceAtLeast(0)
        groupSpinner.setSelection(initialIdx)

        layout.addView(nameInput)
        layout.addView(urlField)
        layout.addView(TextView(this).apply {
            text = "Account tab"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(10), 0, dp(4))
        })
        layout.addView(groupSpinner)

        AlertDialog.Builder(this)
            .setTitle("Edit App")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val rawUrl = urlField.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val targetGroup = groups.getOrNull(groupSpinner.selectedItemPosition) ?: groups.first()
                    val updated = store.getQuickSites().map {
                        if (it.id == site.id) {
                            it.copy(
                                name = name,
                                url = normalized,
                                groupId = targetGroup.id,
                                profileId = targetGroup.profileId,
                                profileLabel = if (targetGroup.isOther) "" else targetGroup.name
                            )
                        } else {
                            it
                        }
                    }
                    store.saveQuickSites(updated)
                    renderQuickSites()
                    Toast.makeText(this, "App updated", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Remove") { _, _ ->
                val updated = store.getQuickSites().filterNot { it.id == site.id }
                store.saveQuickSites(updated)
                renderQuickSites()
                Toast.makeText(this, "${site.name} removed", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddSiteDialog(preselectedGroupId: String? = null) {
        val groups = store.getAccountGroups()
        if (groups.isEmpty()) {
            Toast.makeText(this, "Create an account tab first", Toast.LENGTH_SHORT).show()
            showAddOrEditGroupDialog(null)
            return
        }
        val groupNames = groups.map { grp ->
            if (grp.isOther) "${grp.name} (General)" else "${grp.name} (Own login)"
        }.toTypedArray()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
        }
        val groupSpinner = Spinner(this)
        groupSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, groupNames)
        if (!preselectedGroupId.isNullOrBlank()) {
            val match = groups.indexOfFirst { it.id == preselectedGroupId }
            if (match >= 0) groupSpinner.setSelection(match)
        }
        val nameInput = EditText(this).apply { hint = "App name (e.g. Gmail, GitHub)" }
        val urlField = EditText(this).apply { hint = "URL (e.g. https://google.com)" }

        layout.addView(groupSpinner)
        layout.addView(nameInput)
        layout.addView(urlField)

        AlertDialog.Builder(this)
            .setTitle("Add App Shortcut")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                val name = nameInput.text.toString().trim()
                val rawUrl = urlField.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val targetGroup = groups.getOrNull(groupSpinner.selectedItemPosition) ?: groups.first()
                    val updated = store.getQuickSites()
                    updated.add(
                        QuickSite(
                            id = UUID.randomUUID().toString(),
                            name = name,
                            url = normalized,
                            profileId = targetGroup.profileId,
                            profileLabel = if (targetGroup.isOther) "" else targetGroup.name,
                            groupId = targetGroup.id
                        )
                    )
                    store.saveQuickSites(updated)
                    renderQuickSites()
                    if (!targetGroup.isOther && !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                        Toast.makeText(
                            this,
                            "Update Android System WebView to enable separate logins",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(this, "Added to ${targetGroup.name}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Minimal site-only menu triggered by the tiny floating top-left 3-dot icon
     * whenever a website or app is open.
     */
    private fun showPageMenu() {
        val active = tabManager.activeTab ?: return
        val hasUrl = active.url.isNotBlank() && active.url != "about:blank"
        if (!hasUrl) return
        val isSaved = store.isBookmarked(active.url)
        val desktopStatus = if (active.isDesktopMode) "ON" else "OFF"

        val options = arrayOf(
            if (isSaved) "Remove Bookmark" else "Bookmark This Page",
            "Desktop Site: $desktopStatus",
            "Reload Page",
            "Go Back",
            "Go Forward",
            "Add to Home Shortcut",
            "Share Link"
        )
        AlertDialog.Builder(this)
            .setTitle(FaviconLoader.hostOf(active.url).ifBlank { active.title })
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val saved = store.toggleBookmark(active.title, active.url)
                        Toast.makeText(this, if (saved) "Bookmark saved" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        val nextDesktop = !active.isDesktopMode
                        applyDesktopModeToTab(active, nextDesktop, reloadNow = true)
                        Toast.makeText(
                            this,
                            if (nextDesktop) "Desktop view ON (reloading)" else "Mobile view ON (reloading)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    2 -> {
                        active.webView.reload()
                        syncUi()
                    }
                    3 -> {
                        if (active.webView.canGoBack()) {
                            active.webView.goBack()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No previous page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    4 -> {
                        if (active.webView.canGoForward()) {
                            active.webView.goForward()
                            syncUi()
                        } else {
                            Toast.makeText(this, "No forward page", Toast.LENGTH_SHORT).show()
                        }
                    }
                    5 -> showAddSiteDialog()
                    6 -> {
                        try {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, active.url)
                                type = "text/plain"
                            }
                            startActivity(Intent.createChooser(sendIntent, "Share link"))
                        } catch (_: Exception) {
                            Toast.makeText(this, "Unable to share link", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .show()
    }

    /**
     * Full browser Settings hub opened from the tiny gear icon on the Home screen.
     * Contains all heavy tools moved out of the bottom dock.
     */
    private fun showSettingsHubDialog() {
        openSettingsOverlay()
    }

    private fun openSettingsOverlay() {
        isSettingsOpen = true
        renderSettingsOverlayItems()
        homeScreen.visibility = View.GONE
        bottomDockOuter.visibility = View.GONE
        btnPageMenu.visibility = View.GONE
        pageProgress.visibility = View.GONE
        webViewContainer.visibility = View.INVISIBLE
        if (hasActiveWallpaper) {
            appWallpaperBg.visibility = View.VISIBLE
            appWallpaperScrim.visibility = View.VISIBLE
            settingsOverlay.setBackgroundColor(Color.parseColor("#38050912"))
        } else {
            settingsOverlay.setBackgroundColor(Color.parseColor("#F5070A10"))
        }
        settingsOverlay.alpha = 0f
        settingsOverlay.visibility = View.VISIBLE
        settingsOverlay.bringToFront()
        settingsOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeSettingsOverlay() {
        if (!isSettingsOpen) return
        settingsOverlay.animate().alpha(0f).setDuration(130).withEndAction {
            settingsOverlay.visibility = View.GONE
            isSettingsOpen = false
            syncUi()
        }.start()
    }

    private fun openAppsHubOverlay() {
        isAppsHubOpen = true
        renderAppsHubItems()
        homeScreen.visibility = View.GONE
        bottomDockOuter.visibility = View.GONE
        btnPageMenu.visibility = View.GONE
        pageProgress.visibility = View.GONE
        webViewContainer.visibility = View.INVISIBLE
        if (hasActiveWallpaper) {
            appWallpaperBg.visibility = View.VISIBLE
            appWallpaperScrim.visibility = View.VISIBLE
            appsHubOverlay.setBackgroundColor(Color.parseColor("#38050912"))
        } else {
            appsHubOverlay.setBackgroundColor(Color.parseColor("#F5070A10"))
        }
        appsHubOverlay.alpha = 0f
        appsHubOverlay.visibility = View.VISIBLE
        appsHubOverlay.bringToFront()
        appsHubOverlay.animate().alpha(1f).setDuration(160).start()
        syncUi()
    }

    private fun closeAppsHubOverlay() {
        if (!isAppsHubOpen) return
        appsHubOverlay.animate().alpha(0f).setDuration(130).withEndAction {
            appsHubOverlay.visibility = View.GONE
            isAppsHubOpen = false
            syncUi()
        }.start()
    }

    private fun renderAppsHubItems() {
        if (!::appsHubItemsContainer.isInitialized) return
        appsHubItemsContainer.removeAllViews()

        val allSites = store.getQuickSites()
        val allGroups = store.getAccountGroups()

        TurboAppCatalog.allApps.forEach { app ->
            val accent = parseGroupColor(app.accentHex)
            val addedGroups = allSites
                .filter { it.url.equals(app.appUri, ignoreCase = true) }
                .mapNotNull { s -> allGroups.find { it.id == s.groupId }?.name }
                .distinct()

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(15), dp(16), dp(15))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(20).toFloat()
                    setColor(if (hasActiveWallpaper) Color.parseColor("#6E0E1523") else Color.parseColor("#E6111827"))
                    setStroke(dp(1), if (hasActiveWallpaper) Color.parseColor("#3DFFFFFF") else Color.parseColor("#2A3A52"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val iconBox = ImageView(this).apply {
                setImageResource(app.iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(14) }
            }

            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = app.name
                textSize = 16.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            titleRow.addView(TextView(this).apply {
                text = app.badgeText
                textSize = 9.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(withAlpha(accent, 190))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            })

            infoCol.addView(titleRow)
            infoCol.addView(TextView(this).apply {
                text = app.subtitle
                textSize = 12f
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            })
            if (addedGroups.isNotEmpty()) {
                infoCol.addView(TextView(this).apply {
                    text = "Added in: ${addedGroups.joinToString(", ")}"
                    textSize = 11f
                    setTextColor(Color.parseColor("#34D399"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(4) }
                })
            }

            topRow.addView(iconBox)
            topRow.addView(infoCol)
            card.addView(topRow)

            // Action Buttons Row: + Add to Account | Open
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }
            }

            val addToAcctBtn = TextView(this).apply {
                text = "+ Add to Account"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#38FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#4DFFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener { showAddBuiltInAppToAccountDialog(app) }
            }

            val openBtn = TextView(this).apply {
                text = "Open App"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(accent)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    closeAppsHubOverlay()
                    openBuiltInApp(app.appUri)
                }
            }

            btnRow.addView(addToAcctBtn)
            btnRow.addView(openBtn)
            card.addView(btnRow)
            appsHubItemsContainer.addView(card)
        }

        // Extensibility hint for future built-in apps
        appsHubItemsContainer.addView(TextView(this).apply {
            text = "More built-in ad-free apps coming soon"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(14), 0, dp(8))
        })
    }

    private fun showAddBuiltInAppToAccountDialog(app: TurboBuiltInApp) {
        val groups = store.getAccountGroups()
        if (groups.isEmpty()) {
            Toast.makeText(this, "Create an Account row first from Settings", Toast.LENGTH_SHORT).show()
            return
        }
        val names = groups.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add ${app.name} to Account")
            .setItems(names) { _, which ->
                val targetGroup = groups[which]
                val sites = store.getQuickSites()
                val alreadyExists = sites.any {
                    it.groupId == targetGroup.id && it.url.equals(app.appUri, ignoreCase = true)
                }
                if (alreadyExists) {
                    Toast.makeText(this, "${app.shortName} is already in ${targetGroup.name}", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                sites.add(
                    QuickSite(
                        id = "site-app-${app.id}-${targetGroup.id}-${System.currentTimeMillis()}",
                        name = app.shortName,
                        url = app.appUri,
                        profileId = targetGroup.profileId,
                        profileLabel = if (targetGroup.isOther) "" else targetGroup.name,
                        groupId = targetGroup.id
                    )
                )
                store.saveQuickSites(sites)
                renderQuickSites()
                renderAppsHubItems()
                Toast.makeText(this, "${app.shortName} added to ${targetGroup.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderSettingsOverlayItems() {
        if (!::settingsItemsContainer.isInitialized) return
        settingsItemsContainer.removeAllViews()

        val accent = ContextCompat.getColor(this, R.color.tb_accent)
        val adStatus = if (store.adBlockEnabled) "ON · ${AdBlockEngine.blockedCount}" else "OFF"
        val popupStatus = if (store.popupBlockEnabled) "ON" else "OFF"
        val bgStatus = if (store.backgroundPlayEnabled) "ON" else "OFF"
        val desktopStatus = if (store.desktopMode) "ON" else "OFF"
        val lockStatus = if (store.appLockEnabled && store.hasAppLockPattern()) "ON" else "OFF"
        val lockedAppsCount = store.getLockedPackages().size
        val extLockStatus = when {
            store.externalAppLockEnabled && lockedAppsCount > 0 -> "$lockedAppsCount ON"
            lockedAppsCount > 0 -> "$lockedAppsCount paused"
            else -> "OFF"
        }

        val items = listOf(
            Triple("Manage Spaces & Apps", "Edit, rename, reorder & delete account rows", "") to {
                closeSettingsOverlay()
                showManageHomeDialog()
            },
            Triple("Background Wallpaper", "Built-in themes or upload photo from gallery", currentWallpaperLabel()) to {
                showWallpaperPickerDialog()
            },
            Triple("New Tab", "Open a fresh browser tab", "") to {
                closeSettingsOverlay()
                tabManager.createTab(initialUrl = "", isIncognito = false, switchToTab = true, initialDesktopMode = store.desktopMode)
                persistOpenTabs()
                syncUi()
            },
            Triple("New Separate Account Tab", "Isolated login & cookie container", "Multi") to {
                closeSettingsOverlay()
                val acctNum = store.nextAccountNumber()
                val label = "A$acctNum"
                val profileId = "acct_${System.currentTimeMillis()}"
                tabManager.createTab(
                    initialUrl = "",
                    isIncognito = false,
                    switchToTab = true,
                    profileId = profileId,
                    profileLabel = label,
                    initialDesktopMode = store.desktopMode
                )
                persistOpenTabs()
                syncUi()
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    Toast.makeText(this, "Separate account tab ($label) ready", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Update Android System WebView to enable separate logins", Toast.LENGTH_LONG).show()
                }
            },
            Triple("New Private Tab", "Not saved in history or after closing", "Private") to {
                closeSettingsOverlay()
                tabManager.createTab(isIncognito = true, switchToTab = true, initialDesktopMode = store.desktopMode)
                syncUi()
            },
            Triple("Bookmarks", "${store.getBookmarks().size} saved websites", "") to {
                closeSettingsOverlay()
                showEntriesDialog("Bookmarks", store.getBookmarks(), isHistory = false)
            },
            Triple("History", "${store.getHistory().size} recent pages", "") to {
                closeSettingsOverlay()
                showEntriesDialog("History", store.getHistory(), isHistory = true)
            },
            Triple("Ad & Tracker Shield", "Enhanced YouTube + web ad blocking", adStatus) to {
                store.adBlockEnabled = !store.adBlockEnabled
                renderSettingsOverlayItems()
                Toast.makeText(this, "Ad Shield ${if (store.adBlockEnabled) "ON" else "OFF"} — reload page to apply", Toast.LENGTH_SHORT).show()
            },
            Triple("Pop-up Blocker", "Stop unwanted redirects & pop-up windows", popupStatus) to {
                store.popupBlockEnabled = !store.popupBlockEnabled
                renderSettingsOverlayItems()
                Toast.makeText(this, "Pop-up Blocker ${if (store.popupBlockEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("Background Play", "Keep videos & chats alive in background", bgStatus) to {
                store.backgroundPlayEnabled = !store.backgroundPlayEnabled
                if (store.backgroundPlayEnabled) requestNotificationPermissionIfNeeded() else stopBackgroundService()
                renderSettingsOverlayItems()
                Toast.makeText(this, "Background Play ${if (store.backgroundPlayEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("Default Desktop Mode", "Open new tabs in full desktop layout", desktopStatus) to {
                store.desktopMode = !store.desktopMode
                renderSettingsOverlayItems()
                Toast.makeText(this, "Default Desktop Mode ${if (store.desktopMode) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
            },
            Triple("App Lock (Pattern)", "Protect TurboBrowser with 3×3 pattern", lockStatus) to {
                closeSettingsOverlay()
                handleAppLockMenuAction()
            },
            Triple("Lock Other Apps", "Smart lock timer for WhatsApp, Insta & more", extLockStatus) to {
                closeSettingsOverlay()
                openExternalAppLockManager()
            },
            Triple("Add Website Shortcut", "Pin any website to an Account row", "+") to {
                closeSettingsOverlay()
                showAddSiteDialog()
            }
        )

        items.forEach { (meta, onClick) ->
            val (title, subtitle, badge) = meta
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(14), dp(14), dp(14))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(16).toFloat()
                    setColor(if (hasActiveWallpaper) Color.parseColor("#600E1523") else Color.parseColor("#E6111827"))
                    setStroke(dp(1), if (hasActiveWallpaper) Color.parseColor("#30FFFFFF") else Color.parseColor("#243045"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(9) }
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }

            val textStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textStack.addView(TextView(this).apply {
                text = title
                textSize = 14.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            textStack.addView(TextView(this).apply {
                text = subtitle
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })
            card.addView(textStack)

            if (badge.isNotBlank()) {
                val isOn = badge.startsWith("ON")
                val badgeColor = when {
                    badge == "Private" -> Color.parseColor("#A78BFA")
                    badge == "OFF" -> Color.parseColor("#94A3B8")
                    isOn -> Color.parseColor("#34D399")
                    else -> accent
                }
                card.addView(TextView(this).apply {
                    text = badge
                    textSize = 11.5f
                    setTextColor(badgeColor)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(withAlpha(badgeColor, 34))
                        setStroke(dp(1), withAlpha(badgeColor, 110))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(10) }
                })
            }

            settingsItemsContainer.addView(card)
        }
    }

    private fun currentWallpaperLabel(): String = when (store.wallpaperId) {
        BrowserStore.WALLPAPER_SUNSET -> "Sunset Lake"
        BrowserStore.WALLPAPER_AURORA -> "Aurora Peaks"
        BrowserStore.WALLPAPER_COSMIC -> "Cosmic Nebula"
        BrowserStore.WALLPAPER_NEON -> "Neon Rain"
        BrowserStore.WALLPAPER_CUSTOM -> if (store.customWallpaperPath.isNotBlank() && File(store.customWallpaperPath).exists()) "Custom Photo" else "Default Dark"
        else -> "Default Dark"
    }

    private fun applyWallpaperUi() {
        val wpId = store.wallpaperId
        var loaded = false
        when (wpId) {
            BrowserStore.WALLPAPER_SUNSET -> {
                appWallpaperBg.setImageResource(R.drawable.wp_sunset_lake)
                loaded = true
            }
            BrowserStore.WALLPAPER_AURORA -> {
                appWallpaperBg.setImageResource(R.drawable.wp_aurora_peaks)
                loaded = true
            }
            BrowserStore.WALLPAPER_COSMIC -> {
                appWallpaperBg.setImageResource(R.drawable.wp_cosmic_nebula)
                loaded = true
            }
            BrowserStore.WALLPAPER_NEON -> {
                appWallpaperBg.setImageResource(R.drawable.wp_neon_rain)
                loaded = true
            }
            BrowserStore.WALLPAPER_CUSTOM -> {
                val path = store.customWallpaperPath
                val file = if (path.isNotBlank()) File(path) else null
                if (file != null && file.exists()) {
                    try {
                        val bmp = BitmapFactory.decodeFile(file.absolutePath)
                        if (bmp != null) {
                            appWallpaperBg.setImageBitmap(bmp)
                            loaded = true
                        }
                    } catch (_: Exception) {
                        loaded = false
                    }
                }
            }
        }
        hasActiveWallpaper = loaded
        if (!loaded) {
            appWallpaperBg.setImageDrawable(null)
            appWallpaperBg.visibility = View.GONE
            appWallpaperScrim.visibility = View.GONE
        }
        recentsDoneBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(if (loaded) Color.parseColor("#701E293B") else Color.parseColor("#1E293B"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF"))
        }
        if (::settingsOverlay.isInitialized) {
            settingsOverlay.setBackgroundColor(
                if (loaded) Color.parseColor("#38050912") else Color.parseColor("#F5070A10")
            )
        }
        if (::appsHubOverlay.isInitialized) {
            appsHubOverlay.setBackgroundColor(
                if (loaded) Color.parseColor("#38050912") else Color.parseColor("#F5070A10")
            )
        }
        if (::ytMusicController.isInitialized) {
            ytMusicController.refreshTheme()
        }
        if (::turboSaverController.isInitialized) {
            turboSaverController.refreshTheme()
        }
        if (::examStudioController.isInitialized) {
            examStudioController.refreshTheme()
        }
        if (isSettingsOpen) {
            renderSettingsOverlayItems()
        }
        if (isAppsHubOpen) {
            renderAppsHubItems()
        }
    }

    private fun saveAndApplyCustomWallpaper(uri: Uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                Toast.makeText(this, "Could not read selected photo", Toast.LENGTH_SHORT).show()
                return
            }
            var sampleSize = 1
            val maxDim = 1440
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            if (decoded == null) {
                Toast.makeText(this, "Could not load selected photo", Toast.LENGTH_SHORT).show()
                return
            }
            val outFile = File(filesDir, "custom_wallpaper.jpg")
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            decoded.recycle()
            store.customWallpaperPath = outFile.absolutePath
            store.wallpaperId = BrowserStore.WALLPAPER_CUSTOM
            applyWallpaperUi()
            renderQuickSites()
            syncUi()
            Toast.makeText(this, "Custom wallpaper applied", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Failed to set wallpaper", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showWallpaperPickerDialog() {
        val current = store.wallpaperId
        val accentColor = ContextCompat.getColor(this, R.color.tb_accent)
        val presets = listOf(
            Triple(BrowserStore.WALLPAPER_SUNSET, "Sunset Lake", R.drawable.wp_sunset_lake),
            Triple(BrowserStore.WALLPAPER_AURORA, "Aurora Peaks", R.drawable.wp_aurora_peaks),
            Triple(BrowserStore.WALLPAPER_COSMIC, "Cosmic Nebula", R.drawable.wp_cosmic_nebula),
            Triple(BrowserStore.WALLPAPER_NEON, "Neon Rain", R.drawable.wp_neon_rain)
        )

        var dialogRef: AlertDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
        }

        val hint = TextView(this).apply {
            text = "Pick a built-in wallpaper or upload your own photo from Gallery"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(hint)

        // 2x2 Thumbnail Grid for built-in wallpapers
        for (rowStart in presets.indices step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }
            for (i in rowStart until (rowStart + 2).coerceAtMost(presets.size)) {
                val (id, label, resId) = presets[i]
                val isSelected = current == id
                val card = FrameLayout(this).apply {
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.parseColor("#0F172A"))
                        setStroke(dp(if (isSelected) 2 else 1), if (isSelected) accentColor else Color.parseColor("#33FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(148), 1f).apply {
                        if (i == rowStart) marginEnd = dp(6) else marginStart = dp(6)
                    }
                    setOnClickListener {
                        store.wallpaperId = id
                        applyWallpaperUi()
                        renderQuickSites()
                        syncUi()
                        dialogRef?.dismiss()
                        Toast.makeText(this@MainActivity, "$label wallpaper applied", Toast.LENGTH_SHORT).show()
                    }
                }
                val thumb = ImageView(this).apply {
                    setImageResource(resId)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val caption = TextView(this).apply {
                    text = if (isSelected) "✓ $label" else label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setBackgroundColor(Color.parseColor("#8C070B14"))
                    setPadding(dp(6), dp(5), dp(6), dp(5))
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    ).apply { gravity = Gravity.BOTTOM }
                }
                card.addView(thumb)
                card.addView(caption)
                row.addView(card)
            }
            root.addView(row)
        }

        val uploadBtn = Button(this).apply {
            text = "Upload Photo from Gallery"
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { topMargin = dp(4) }
            setOnClickListener {
                dialogRef?.dismiss()
                wallpaperPickerLauncher.launch("image/*")
            }
        }
        root.addView(uploadBtn)

        val scroll = ScrollView(this).apply { addView(root) }

        dialogRef = AlertDialog.Builder(this)
            .setTitle("Background Wallpaper")
            .setView(scroll)
            .setNeutralButton("Default Dark") { _, _ ->
                store.wallpaperId = BrowserStore.WALLPAPER_NONE
                applyWallpaperUi()
                renderQuickSites()
                syncUi()
                Toast.makeText(this, "Default dark background restored", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .create()
        dialogRef.show()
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
            val liveWebHost: FrameLayout,
            val fallbackIcon: ImageView,
            val fallbackText: TextView,
            val hostLabel: TextView,
            var mountedTabId: String? = null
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
                setImageResource(R.drawable.ic_nav_close)
                setColorFilter(Color.parseColor("#CBD5E1"))
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9))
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

            // Custom host that lets live WebViews scroll/tap/type freely without the horizontal carousel stealing touches
            val liveWebHost = object : FrameLayout(parent.context) {
                override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean {
                    if (ev?.actionMasked == MotionEvent.ACTION_DOWN || ev?.actionMasked == MotionEvent.ACTION_MOVE) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    return false
                }
            }.apply {
                visibility = View.GONE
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
            previewFrame.addView(liveWebHost)

            root.addView(header)
            root.addView(previewFrame)

            return CardHolder(
                root, iconFrame, iconBadgeText, iconBadgeImg, titleView,
                closeBtn, previewFrame, previewImage, liveWebHost, fallbackIcon, fallbackText, hostLabel
            )
        }

        override fun onViewRecycled(holder: CardHolder) {
            val prevId = holder.mountedTabId
            if (prevId != null) {
                tabManager.tabs.find { it.id == prevId }?.let { tabManager.restoreWebViewToContainer(it) }
                holder.mountedTabId = null
            }
            super.onViewRecycled(holder)
        }

        override fun getItemCount(): Int = tabManager.tabs.size

        override fun onBindViewHolder(holder: CardHolder, position: Int) {
            val tab = tabManager.tabs[position]
            val isActive = position == tabManager.activeIndex
            val isYtMusicTab = BrowserStore.isYtMusicUrl(tab.url)
            val isSaverTab = BrowserStore.isTurboSaverUrl(tab.url)
            val isExamTab = BrowserStore.isExamStudioUrl(tab.url)
            val isBuiltInTab = isYtMusicTab || isSaverTab || isExamTab
            val hasSite = tab.url.isNotBlank() && tab.url != "about:blank"
            val host = when {
                isYtMusicTab -> "Built-in Ad-Free Audio"
                isSaverTab -> "HD Video · Reel · Audio Saver"
                isExamTab -> "Govt Exam Photo & Signature"
                hasSite -> FaviconLoader.hostOf(tab.url).ifBlank { tab.url }
                else -> "Speed Dial Home"
            }
            val isSeparateProfile = !tab.isIncognito && !isBuiltInTab && safeProfileName(tab.profileId) != "default"
            val badgeColor = when {
                isYtMusicTab -> Color.parseColor("#FF0033")
                isSaverTab -> Color.parseColor("#0EA5E9")
                isExamTab -> Color.parseColor("#10B981")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                isSeparateProfile -> profileColorFor(tab.profileId)
                hasSite -> FaviconLoader.brandColorFor(tab.url)
                else -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
            }

            val currentMusicTrack = if (isYtMusicTab && ::ytMusicController.isInitialized) ytMusicController.currentTrack else null
            val currentMusicPlaying = isYtMusicTab && ::ytMusicController.isInitialized && ytMusicController.isPlaying

            val safeTitle = when {
                isYtMusicTab -> currentMusicTrack?.title ?: "YouTube Music"
                isSaverTab -> "Turbo Saver"
                isExamTab -> "Exam Studio"
                tab.title == "about:blank" || tab.title.isBlank() -> if (hasSite) host else if (tab.isIncognito) "Private Tab" else "Home"
                else -> tab.title
            }

            holder.iconFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(badgeColor)
            }
            holder.iconBadgeText.text = when {
                isYtMusicTab -> "♫"
                isSaverTab -> "↓"
                isExamTab -> "E"
                tab.isIncognito -> "P"
                isSeparateProfile && tab.profileLabel.isNotBlank() -> tab.profileLabel.take(2).uppercase()
                else -> safeTitle.trim().firstOrNull()?.uppercase() ?: "T"
            }
            holder.iconBadgeText.visibility = View.VISIBLE
            holder.iconBadgeImg.setImageDrawable(null)
            holder.iconBadgeImg.visibility = View.GONE

            if (isBuiltInTab) {
                holder.fallbackIcon.tag = null
                val appIcon = when {
                    isYtMusicTab -> R.drawable.ic_youtube_music
                    isSaverTab -> R.drawable.ic_turbo_saver
                    else -> R.drawable.ic_exam_studio
                }
                holder.iconBadgeImg.setImageResource(appIcon)
                holder.iconBadgeImg.visibility = View.VISIBLE
                holder.iconBadgeText.visibility = View.GONE
                if (isYtMusicTab && currentMusicTrack != null && currentMusicTrack.thumbnailUrl.isNotBlank()) {
                    YouTubeMusicEngine.loadThumbnail(currentMusicTrack.thumbnailUrl, holder.fallbackIcon, R.drawable.ic_youtube_music)
                } else {
                    holder.fallbackIcon.setImageResource(appIcon)
                }
            } else {
                holder.fallbackIcon.tag = null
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
            }

            holder.titleView.text = when {
                isYtMusicTab -> if (currentMusicPlaying) "♫ YouTube Music · Playing" else "YouTube Music"
                isSaverTab -> "Turbo Saver"
                isExamTab -> "Exam Studio"
                tab.isIncognito -> "Private · $safeTitle"
                isSeparateProfile && tab.profileLabel.isNotBlank() -> "${tab.profileLabel} · $safeTitle"
                else -> safeTitle
            }

            val bmp = tab.previewBitmap
            val isGlassCard = hasActiveWallpaper && (bmp == null || bmp.isRecycled || !hasSite || isBuiltInTab)
            val cardStroke = when {
                isYtMusicTab -> Color.parseColor("#FF2E5B")
                isSaverTab -> Color.parseColor("#38BDF8")
                isExamTab -> Color.parseColor("#34D399")
                isActive && isSeparateProfile -> profileColorFor(tab.profileId)
                isActive -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
                isSeparateProfile -> profileColorFor(tab.profileId)
                isGlassCard -> Color.parseColor("#66FFFFFF")
                else -> Color.parseColor("#334155")
            }

            holder.previewFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(
                    when {
                        isYtMusicTab -> Color.parseColor("#992A0812")
                        isSaverTab -> Color.parseColor("#99082032")
                        isExamTab -> Color.parseColor("#9906241B")
                        isGlassCard -> Color.parseColor("#440F172A")
                        else -> ContextCompat.getColor(this@MainActivity, R.color.tb_surface)
                    }
                )
                setStroke(
                    dp(if (isActive || isBuiltInTab) 2 else 1),
                    cardStroke
                )
            }

            val showLiveWeb = recentsLiveMode && hasSite && !isBuiltInTab
            val prevMountedId = holder.mountedTabId
            if (prevMountedId != null && (!showLiveWeb || prevMountedId != tab.id)) {
                tabManager.tabs.find { it.id == prevMountedId }?.let { tabManager.restoreWebViewToContainer(it) }
                holder.mountedTabId = null
            }
            if (bmp != null && !bmp.isRecycled && hasSite && !isBuiltInTab) {
                holder.previewImage.setImageBitmap(bmp)
                holder.previewImage.visibility = View.VISIBLE
            } else {
                holder.previewImage.setImageDrawable(null)
                holder.previewImage.visibility = View.GONE
            }

            if (showLiveWeb) {
                holder.liveWebHost.visibility = View.VISIBLE
                tabManager.mountWebViewInto(tab, holder.liveWebHost)
                holder.mountedTabId = tab.id
            } else {
                holder.liveWebHost.visibility = View.GONE
            }

            holder.fallbackText.text = safeTitle
            holder.hostLabel.text = when {
                isYtMusicTab && currentMusicTrack != null && currentMusicPlaying -> "${currentMusicTrack.artist} · Playing in background"
                isYtMusicTab && currentMusicTrack != null -> "${currentMusicTrack.artist} · Paused · Tap to resume"
                isYtMusicTab -> "Spotify-Style Ad-Free Music · Tap to open"
                isSaverTab -> "Save Reels, YouTube, X, Audio & Images · Tap to open"
                isExamTab -> "SSC · UPSC · RRB · IBPS Photo & Signature · Tap to open"
                tab.showingHome && hasSite -> "$host · Tap to resume"
                else -> host
            }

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
            if (showLiveWeb) {
                // In Live Mode, tapping inside the card interacts with the real website instead of opening full-screen!
                holder.previewFrame.setOnClickListener(null)
                holder.previewFrame.setOnTouchListener(null)
            } else {
                holder.previewFrame.setOnClickListener(selectListener)
            }
            holder.titleView.setOnClickListener(selectListener)
            holder.closeBtn.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onCloseTab(pos)
            }

            // Android Recent-Apps Style Swipe-Up to Close/Delete Tab Card (header-only when Live Mode is ON)
            attachSwipeUpToClose(holder, headerOnly = showLiveWeb)
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun attachSwipeUpToClose(holder: CardHolder, headerOnly: Boolean) {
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

            if (headerOnly) {
                holder.previewFrame.setOnTouchListener(null)
            } else {
                holder.previewFrame.setOnTouchListener(swipeTouchListener)
            }
            holder.titleView.setOnTouchListener(swipeTouchListener)
        }
    }

    // Compact Mini-Thumbnail Filmstrip Adapter below the Big Tab Carousel
    private inner class RecentsMiniStripAdapter(
        private val onMiniTap: (Int) -> Unit
    ) : RecyclerView.Adapter<RecentsMiniStripAdapter.MiniHolder>() {

        inner class MiniHolder(
            val card: FrameLayout,
            val previewImg: ImageView,
            val iconBg: FrameLayout,
            val iconImg: ImageView,
            val iconText: TextView,
            val badgeDot: View
        ) : RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MiniHolder {
            val card = FrameLayout(parent.context).apply {
                clipToOutline = true
                isClickable = true
                isFocusable = true
                layoutParams = RecyclerView.LayoutParams(dp(MINI_CARD_W_DP), dp(MINI_CARD_H_DP)).apply {
                    marginStart = dp(MINI_CARD_SIDE_MARGIN_DP)
                    marginEnd = dp(MINI_CARD_SIDE_MARGIN_DP)
                    topMargin = dp(5)
                    bottomMargin = dp(5)
                }
            }

            val iconBg = FrameLayout(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconText = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                textSize = 12f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val iconImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(8), dp(14), dp(8), dp(14))
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            iconBg.addView(iconText)
            iconBg.addView(iconImg)

            val previewImg = ImageView(parent.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            val badgeDot = View(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(dp(6), dp(6)).apply {
                    gravity = Gravity.TOP or Gravity.END
                    topMargin = dp(3)
                    marginEnd = dp(3)
                }
                visibility = View.GONE
            }

            card.addView(iconBg)
            card.addView(previewImg)
            card.addView(badgeDot)
            return MiniHolder(card, previewImg, iconBg, iconImg, iconText, badgeDot)
        }

        override fun getItemCount(): Int = tabManager.tabs.size

        override fun onBindViewHolder(holder: MiniHolder, position: Int) {
            val tab = tabManager.tabs[position]
            val isFocused = position == focusedRecentsIndex
            val isYtMusicTab = BrowserStore.isYtMusicUrl(tab.url)
            val isSaverTab = BrowserStore.isTurboSaverUrl(tab.url)
            val isExamTab = BrowserStore.isExamStudioUrl(tab.url)
            val isBuiltInTab = isYtMusicTab || isSaverTab || isExamTab
            val hasSite = tab.url.isNotBlank() && tab.url != "about:blank"
            val isSeparateProfile = !tab.isIncognito && !isBuiltInTab && safeProfileName(tab.profileId) != "default"
            val accentColor = when {
                isYtMusicTab -> Color.parseColor("#FF2E5B")
                isSaverTab -> Color.parseColor("#38BDF8")
                isExamTab -> Color.parseColor("#34D399")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                isSeparateProfile -> profileColorFor(tab.profileId)
                else -> ContextCompat.getColor(this@MainActivity, R.color.tb_accent)
            }
            val brandColor = when {
                isYtMusicTab -> Color.parseColor("#FF0033")
                isSaverTab -> Color.parseColor("#0EA5E9")
                isExamTab -> Color.parseColor("#10B981")
                tab.isIncognito -> ContextCompat.getColor(this@MainActivity, R.color.tb_incognito)
                hasSite -> FaviconLoader.brandColorFor(tab.url)
                else -> Color.parseColor("#1E293B")
            }

            holder.card.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(8).toFloat()
                setColor(brandColor)
                setStroke(
                    dp(if (isFocused) 2 else 1),
                    if (isFocused) accentColor else Color.parseColor("#475569")
                )
            }
            holder.card.alpha = if (isFocused) 1f else 0.58f
            holder.card.scaleX = if (isFocused) 1.12f else 0.92f
            holder.card.scaleY = if (isFocused) 1.12f else 0.92f

            val bmp = tab.previewBitmap
            if (isBuiltInTab) {
                val appIcon = when {
                    isYtMusicTab -> R.drawable.ic_youtube_music
                    isSaverTab -> R.drawable.ic_turbo_saver
                    else -> R.drawable.ic_exam_studio
                }
                holder.previewImg.setImageDrawable(null)
                holder.previewImg.visibility = View.GONE
                holder.iconBg.visibility = View.VISIBLE
                holder.iconBg.setBackgroundColor(brandColor)
                holder.iconImg.setImageResource(appIcon)
                holder.iconImg.visibility = View.VISIBLE
                holder.iconText.visibility = View.GONE
            } else if (bmp != null && !bmp.isRecycled && hasSite) {
                holder.previewImg.setImageBitmap(bmp)
                holder.previewImg.visibility = View.VISIBLE
                holder.iconBg.visibility = View.GONE
            } else {
                holder.previewImg.setImageDrawable(null)
                holder.previewImg.visibility = View.GONE
                holder.iconBg.visibility = View.VISIBLE
                val safeTitle = if (tab.title == "about:blank" || tab.title.isBlank()) {
                    if (hasSite) FaviconLoader.hostOf(tab.url) else if (tab.isIncognito) "P" else "H"
                } else tab.title
                holder.iconText.text = when {
                    tab.isIncognito -> "P"
                    else -> safeTitle.trim().firstOrNull()?.uppercase() ?: "T"
                }
                val knownIcon = tab.faviconBitmap ?: FaviconLoader.getCached(tab.url)
                if (knownIcon != null && !knownIcon.isRecycled && hasSite) {
                    holder.iconBg.setBackgroundColor(Color.parseColor("#0F172A"))
                    holder.iconImg.setImageBitmap(knownIcon)
                    holder.iconImg.visibility = View.VISIBLE
                    holder.iconText.visibility = View.GONE
                } else {
                    holder.iconBg.setBackgroundColor(brandColor)
                    holder.iconImg.setImageDrawable(null)
                    holder.iconImg.visibility = View.GONE
                    holder.iconText.visibility = View.VISIBLE
                }
            }

            if (tab.isIncognito || isSeparateProfile) {
                holder.badgeDot.visibility = View.VISIBLE
                holder.badgeDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentColor)
                    setStroke(dp(1), Color.parseColor("#0F172A"))
                }
            } else {
                holder.badgeDot.visibility = View.GONE
            }

            holder.card.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onMiniTap(pos)
            }
        }
    }

    companion object {
        private const val REQUEST_NOTIFICATIONS = 2001
        private const val HOLD_OPEN_TABS_MS = 250L
        private const val HOLD_VISUAL_DELAY_MS = 60L
        private const val APP_DRAG_HOLD_MS = 250L
        private const val RECENTS_LIVE_REFRESH_MS = 900L
        private const val MINI_CARD_W_DP = 38
        private const val MINI_CARD_H_DP = 54
        private const val MINI_CARD_SIDE_MARGIN_DP = 3
        private const val MINI_ITEM_STRIDE_DP = MINI_CARD_W_DP + MINI_CARD_SIDE_MARGIN_DP * 2
        private const val KEY_SESSION_UNLOCKED = "session_unlocked"
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private const val DESKTOP_VIEWPORT_JS =
            "(function(){try{var d=document,h=d.head||d.getElementsByTagName('head')[0];if(!h)return;var m=d.querySelector('meta[name=\"viewport\"]');if(!m){m=d.createElement('meta');m.name='viewport';h.appendChild(m);}var w=Math.max(window.screen&&window.screen.width?window.screen.width:360,320);var s=(w/1280).toFixed(3);m.setAttribute('content','width=1280, initial-scale='+s+', minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes');}catch(e){}})();"
    }
}
