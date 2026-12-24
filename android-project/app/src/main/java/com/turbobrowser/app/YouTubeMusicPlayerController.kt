package com.turbobrowser.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import java.io.ByteArrayInputStream
import kotlin.random.Random

/**
 * Built-in Spotify-style YouTube Music app overlay inside TurboBrowser.
 * - Top Nav strictly contains 3 items: Search, Likes (with live count), and Feed.
 * - Pulls real live YouTube music data with zero API key needed.
 * - Plays pure ad-free background audio via a dedicated headless Chromium WebView
 *   guarded by AdBlockEngine + youtubeAdKillerJs + backgroundKeepAliveJs.
 */
class YouTubeMusicPlayerController(
    private val activity: Activity,
    private val store: BrowserStore,
    private val overlayRoot: FrameLayout,
    private val audioHost: FrameLayout,
    private val miniPlayerContainer: FrameLayout,
    private val hasWallpaperProvider: () -> Boolean,
    private val onVisibilityChanged: () -> Unit,
    private val onTrackStateChanged: (track: MusicTrack?, isPlaying: Boolean) -> Unit,
    private val onRequestNotificationPermission: () -> Unit
) {

    enum class MusicTab { FEED, SEARCH, LIKES }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioWebView: WebView? = null
    private var uiBuilt = false
    private var lastNotifiedVideoId: String = ""
    private var lastNotifiedPlaying: Boolean = false

    var isOpen: Boolean = false
        private set
    var isNowPlayingOpen: Boolean = false
        private set
    var isPlaying: Boolean = false
        private set
    var isBuffering: Boolean = false
        private set

    private var activeTab: MusicTab = MusicTab.FEED
    private var activeMood: String = YouTubeMusicEngine.feedMoods.first().first
    private var feedTracks: List<MusicTrack> = emptyList()
    private var searchTracks: List<MusicTrack> = emptyList()
    private var lastSearchQuery: String = ""
    private var isLoadingFeed = false
    private var isLoadingSearch = false
    private var feedError: String? = null
    private var searchError: String? = null

    private var queue: MutableList<MusicTrack> = mutableListOf()
    private var queueIndex: Int = -1
    var currentTrack: MusicTrack? = null
        private set
    private var currentSec: Int = 0
    private var durationSec: Int = 0
    private var shuffleEnabled = false
    private var repeatMode = 0 // 0=Off, 1=All, 2=One
    private var lastEndedVideoId: String = ""
    private var isUserSeeking = false
    private var hasLoadedInitialFeed = false

    // Overlay views
    private lateinit var tabSearchBtn: LinearLayout
    private lateinit var tabLikesBtn: LinearLayout
    private lateinit var tabFeedBtn: LinearLayout
    private lateinit var tabLikesText: TextView
    private lateinit var tabSearchText: TextView
    private lateinit var tabFeedText: TextView
    private lateinit var searchBarContainer: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var moodStripScroll: HorizontalScrollView
    private lateinit var moodStripContainer: LinearLayout
    private lateinit var listScroll: ScrollView
    private lateinit var listContainer: LinearLayout
    private lateinit var loadingBar: ProgressBar
    private lateinit var emptyStateText: TextView

    // In-app bottom mini player bar
    private lateinit var inAppBar: LinearLayout
    private lateinit var inAppProgress: ProgressBar
    private lateinit var inAppThumb: ImageView
    private lateinit var inAppTitle: TextView
    private lateinit var inAppArtist: TextView
    private lateinit var inAppLikeBtn: ImageButton
    private lateinit var inAppPlayBtn: ImageButton
    private lateinit var inAppNextBtn: ImageButton

    // Full-screen Spotify-style Now Playing sheet
    private lateinit var nowPlayingSheet: FrameLayout
    private lateinit var npArt: ImageView
    private lateinit var npTitle: TextView
    private lateinit var npArtist: TextView
    private lateinit var npLikeBtn: ImageButton
    private lateinit var npLikeCountLabel: TextView
    private lateinit var npSeekBar: SeekBar
    private lateinit var npCurrentTime: TextView
    private lateinit var npTotalTime: TextView
    private lateinit var npShuffleBtn: ImageButton
    private lateinit var npPrevBtn: ImageButton
    private lateinit var npPlayBtn: ImageButton
    private lateinit var npNextBtn: ImageButton
    private lateinit var npRepeatBtn: ImageButton
    private lateinit var npRepeatOneBadge: TextView
    private lateinit var npStatusPill: TextView

    // Floating Mini-Player (outside overlay, above TurboBrowser bottom dock)
    private var extMiniBuilt = false
    private lateinit var extProgress: ProgressBar
    private lateinit var extThumb: ImageView
    private lateinit var extTitle: TextView
    private lateinit var extArtist: TextView
    private lateinit var extPlayBtn: ImageButton
    private lateinit var extNextBtn: ImageButton

    private val accentColor: Int
        get() = Color.parseColor("#FF2E5B")

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    fun openOverlay(initialTab: MusicTab? = null) {
        ensureUiBuilt()
        if (initialTab != null) activeTab = initialTab
        isOpen = true
        applyGlassTheme()
        overlayRoot.alpha = 0f
        overlayRoot.visibility = View.VISIBLE
        overlayRoot.bringToFront()
        overlayRoot.animate().alpha(1f).setDuration(160).start()
        updateTopNavUi()
        updatePlaybackViews()
        renderActiveTab()
        onVisibilityChanged()

        if (!hasLoadedInitialFeed) {
            hasLoadedInitialFeed = true
            fetchFeed(activeMood)
        }
    }

    fun closeOverlay() {
        if (!isOpen) return
        hideKeyboard()
        if (isNowPlayingOpen) {
            closeNowPlayingSheet()
        }
        overlayRoot.animate().alpha(0f).setDuration(130).withEndAction {
            overlayRoot.visibility = View.GONE
            isOpen = false
            updateExternalMiniPlayer()
            onVisibilityChanged()
        }.start()
    }

    fun handleBack(): Boolean {
        if (!isOpen) return false
        if (isNowPlayingOpen) {
            closeNowPlayingSheet()
            return true
        }
        closeOverlay()
        return true
    }

    fun onHostPause() {
        // Keep audioWebView alive so playback continues uninterrupted when screen turns off or app goes to background
        if (currentTrack != null && isPlaying) {
            try {
                audioWebView?.onResume()
                audioWebView?.resumeTimers()
            } catch (_: Exception) {
            }
        }
    }

    fun onHostResume() {
        try {
            audioWebView?.onResume()
            audioWebView?.resumeTimers()
        } catch (_: Exception) {
        }
    }

    fun onHostDestroy() {
        try {
            audioWebView?.stopLoading()
            audioWebView?.destroy()
        } catch (_: Exception) {
        }
        audioWebView = null
        mainHandler.removeCallbacksAndMessages(null)
    }

    fun mediaTogglePlayPause() {
        mainHandler.post { togglePlayPause() }
    }

    fun mediaNext() {
        mainHandler.post { playNext() }
    }

    fun mediaPrev() {
        mainHandler.post { playPrev() }
    }

    fun stopPlayback() {
        mainHandler.post { stopAndDismiss() }
    }

    private fun emitTrackState(force: Boolean = false) {
        val vid = currentTrack?.videoId.orEmpty()
        if (force || vid != lastNotifiedVideoId || isPlaying != lastNotifiedPlaying) {
            lastNotifiedVideoId = vid
            lastNotifiedPlaying = isPlaying
            onTrackStateChanged(currentTrack, isPlaying)
        }
    }

    fun refreshTheme() {
        if (!uiBuilt) return
        applyGlassTheme()
        updateExternalMiniPlayer()
    }

    private fun applyGlassTheme() {
        val hasWp = hasWallpaperProvider()
        overlayRoot.setBackgroundColor(
            if (hasWp) Color.parseColor("#42050912") else Color.parseColor("#F5070A10")
        )
        nowPlayingSheet.setBackgroundColor(
            if (hasWp) Color.parseColor("#D9070B14") else Color.parseColor("#FA070A10")
        )
        inAppBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(if (hasWp) Color.parseColor("#C20F172A") else Color.parseColor("#F2111827"))
            setStroke(dp(1), Color.parseColor("#38FFFFFF"))
        }
        searchBarContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(if (hasWp) Color.parseColor("#750E1523") else Color.parseColor("#E6161F31"))
            setStroke(dp(1), Color.parseColor("#38FFFFFF"))
        }
    }

    private fun ensureUiBuilt() {
        if (uiBuilt) return
        uiBuilt = true
        overlayRoot.removeAllViews()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(14), dp(26), dp(14), dp(14))
        }

        // Top Navigation Bar — strictly 3 main items: Search, Likes (with count), Feed (+ compact close)
        val topNavRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { bottomMargin = dp(12) }
        }

        val tabsPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#7A0E1523"))
                setStroke(dp(1), Color.parseColor("#36FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginEnd = dp(8)
            }
        }

        val searchTabPair = buildTopTab(R.drawable.ic_nav_search, "Search") {
            switchTab(MusicTab.SEARCH)
            searchInput.requestFocus()
            showKeyboard(searchInput)
        }
        tabSearchBtn = searchTabPair.first
        tabSearchText = searchTabPair.second

        val likesTabPair = buildTopTab(R.drawable.ic_music_heart_filled, "Likes ${store.getLikedTrackCount()}") {
            hideKeyboard()
            switchTab(MusicTab.LIKES)
        }
        tabLikesBtn = likesTabPair.first
        tabLikesText = likesTabPair.second

        val feedTabPair = buildTopTab(R.drawable.ic_music_note, "Feed") {
            hideKeyboard()
            switchTab(MusicTab.FEED)
        }
        tabFeedBtn = feedTabPair.first
        tabFeedText = feedTabPair.second

        tabsPill.addView(tabSearchBtn)
        tabsPill.addView(tabLikesBtn)
        tabsPill.addView(tabFeedBtn)

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = "Minimize YouTube Music"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#7A0E1523"))
                setStroke(dp(1), Color.parseColor("#36FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { closeOverlay() }
        }

        topNavRow.addView(tabsPill)
        topNavRow.addView(closeBtn)
        root.addView(topNavRow)

        // Search Bar (shown on Search tab)
        searchBarContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { bottomMargin = dp(10) }
            visibility = View.GONE
        }

        val searchIcon = ImageView(activity).apply {
            setImageResource(R.drawable.ic_nav_search)
            setColorFilter(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(10) }
        }

        searchInput = EditText(activity).apply {
            hint = "Search songs, artists on YouTube..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, actionId, event ->
                val enter = actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                if (enter) {
                    performSearch(text.toString())
                    true
                } else {
                    false
                }
            }
        }

        val searchGoBtn = TextView(activity).apply {
            text = "Go"
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            setOnClickListener { performSearch(searchInput.text.toString()) }
        }

        searchBarContainer.addView(searchIcon)
        searchBarContainer.addView(searchInput)
        searchBarContainer.addView(searchGoBtn)
        root.addView(searchBarContainer)

        // Mood Pills Strip (shown on Feed tab)
        moodStripScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        moodStripContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        moodStripScroll.addView(moodStripContainer)
        root.addView(moodStripScroll)

        // Slim loading indicator
        loadingBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply { bottomMargin = dp(6) }
            visibility = View.GONE
        }
        root.addView(loadingBar)

        // Content List
        val contentFrame = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        listScroll = ScrollView(activity).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(16))
        }
        listScroll.addView(listContainer)

        emptyStateText = TextView(activity).apply {
            textSize = 13.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(24), dp(40), dp(24), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER }
            visibility = View.GONE
        }

        contentFrame.addView(listScroll)
        contentFrame.addView(emptyStateText)
        root.addView(contentFrame)

        // In-App Spotify-Style Persistent Mini Playback Bar
        inAppBar = buildInAppPlaybackBar()
        root.addView(inAppBar)

        overlayRoot.addView(root)

        // Full-Screen Spotify-Style Now Playing Sheet
        nowPlayingSheet = buildNowPlayingSheet()
        nowPlayingSheet.visibility = View.GONE
        overlayRoot.addView(nowPlayingSheet)
    }

    private fun buildTopTab(iconRes: Int, label: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val tab = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }
        val icon = ImageView(activity).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(5) }
        }
        val text = TextView(activity).apply {
            text = label
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        tab.addView(icon)
        tab.addView(text)
        return tab to text
    }

    private fun buildInAppPlaybackBar(): LinearLayout {
        val outer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            visibility = View.GONE
            setOnClickListener { openNowPlayingSheet() }
        }

        inAppProgress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2)
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) }
        }
        inAppThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(inAppThumb)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        inAppTitle = TextView(activity).apply {
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        inAppArtist = TextView(activity).apply {
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        meta.addView(inAppTitle)
        meta.addView(inAppArtist)

        inAppLikeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_heart)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            setOnClickListener { currentTrack?.let { toggleLike(it) } }
        }

        inAppPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(4) }
            setOnClickListener { togglePlayPause() }
        }

        inAppNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(2) }
            setOnClickListener { playNext() }
        }

        row.addView(artFrame)
        row.addView(meta)
        row.addView(inAppLikeBtn)
        row.addView(inAppPlayBtn)
        row.addView(inAppNextBtn)

        outer.addView(inAppProgress)
        outer.addView(row)
        return outer
    }

    private fun buildNowPlayingSheet(): FrameLayout {
        val sheet = FrameLayout(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
            isFocusable = true
        }

        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(32), dp(24), dp(28))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar of Now Playing
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(20) }
        }

        val downBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setOnClickListener { closeNowPlayingSheet() }
        }

        val playingLabelCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        playingLabelCol.addView(TextView(activity).apply {
            text = "NOW PLAYING · AD-FREE"
            textSize = 10.5f
            letterSpacing = 0.08f
            setTextColor(Color.parseColor("#CBD5E1"))
            setTypeface(typeface, Typeface.BOLD)
        })
        npStatusPill = TextView(activity).apply {
            text = "YouTube Music Audio"
            textSize = 11.5f
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
        }
        playingLabelCol.addView(npStatusPill)

        npLikeCountLabel = TextView(activity).apply {
            text = "♥ ${store.getLikedTrackCount()}"
            textSize = 12f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#2AFFFFFF"))
            }
            setOnClickListener {
                closeNowPlayingSheet()
                switchTab(MusicTab.LIKES)
            }
        }

        header.addView(downBtn)
        header.addView(playingLabelCol)
        header.addView(npLikeCountLabel)
        col.addView(header)

        col.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        })

        // Large Spotify-Style Square Album Artwork
        val artCard = FrameLayout(activity).apply {
            clipToOutline = true
            elevation = dp(16).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#111827"))
                setStroke(dp(1), Color.parseColor("#38FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(278), dp(278)).apply {
                bottomMargin = dp(26)
            }
        }
        npArt = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artCard.addView(npArt)
        col.addView(artCard)

        // Title + Artist + Like Button
        val infoRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        npTitle = TextView(activity).apply {
            text = "Pick a song"
            textSize = 20f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        npArtist = TextView(activity).apply {
            text = "YouTube Music"
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        titleCol.addView(npTitle)
        titleCol.addView(npArtist)

        npLikeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_heart)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginStart = dp(10) }
            setOnClickListener { currentTrack?.let { toggleLike(it) } }
        }

        infoRow.addView(titleCol)
        infoRow.addView(npLikeBtn)
        col.addView(infoRow)

        // Interactive SeekBar
        npSeekBar = SeekBar(activity).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
            thumb.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        npCurrentTime.text = YouTubeMusicEngine.formatTime(progress)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = true
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    isUserSeeking = false
                    val sec = seekBar?.progress ?: 0
                    currentSec = sec
                    seekAudioTo(sec)
                }
            })
        }
        col.addView(npSeekBar)

        val timeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(20)
            }
        }
        npCurrentTime = TextView(activity).apply {
            text = "0:00"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        npTotalTime = TextView(activity).apply {
            text = "0:00"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        timeRow.addView(npCurrentTime)
        timeRow.addView(npTotalTime)
        col.addView(timeRow)

        // Spotify-Style Controls Row
        val controls = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        npShuffleBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_shuffle)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            setOnClickListener {
                shuffleEnabled = !shuffleEnabled
                updatePlaybackViews()
                Toast.makeText(activity, if (shuffleEnabled) "Shuffle ON" else "Shuffle OFF", Toast.LENGTH_SHORT).show()
            }
        }

        npPrevBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_prev)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(12)
                marginEnd = dp(14)
            }
            setOnClickListener { playPrev() }
        }

        npPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(70), dp(70))
            setOnClickListener { togglePlayPause() }
        }

        npNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                marginStart = dp(14)
                marginEnd = dp(12)
            }
            setOnClickListener { playNext() }
        }

        val repeatWrap = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }
        npRepeatBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_repeat)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setOnClickListener {
                repeatMode = (repeatMode + 1) % 3
                updatePlaybackViews()
                val label = when (repeatMode) {
                    1 -> "Repeat All"
                    2 -> "Repeat One"
                    else -> "Repeat OFF"
                }
                Toast.makeText(activity, label, Toast.LENGTH_SHORT).show()
            }
        }
        npRepeatOneBadge = TextView(activity).apply {
            text = "1"
            textSize = 9f
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(4)
                marginEnd = dp(4)
            }
            visibility = View.GONE
        }
        repeatWrap.addView(npRepeatBtn)
        repeatWrap.addView(npRepeatOneBadge)

        controls.addView(npShuffleBtn)
        controls.addView(npPrevBtn)
        controls.addView(npPlayBtn)
        controls.addView(npNextBtn)
        controls.addView(repeatWrap)
        col.addView(controls)

        col.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        })

        sheet.addView(col)
        return sheet
    }

    private fun openNowPlayingSheet() {
        if (currentTrack == null) return
        hideKeyboard()
        isNowPlayingOpen = true
        updatePlaybackViews()
        nowPlayingSheet.alpha = 0f
        nowPlayingSheet.translationY = dp(40).toFloat()
        nowPlayingSheet.visibility = View.VISIBLE
        nowPlayingSheet.bringToFront()
        nowPlayingSheet.animate().alpha(1f).translationY(0f).setDuration(180).start()
    }

    private fun closeNowPlayingSheet() {
        if (!isNowPlayingOpen) return
        nowPlayingSheet.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(140).withEndAction {
            nowPlayingSheet.visibility = View.GONE
            isNowPlayingOpen = false
        }.start()
    }

    private fun switchTab(tab: MusicTab) {
        activeTab = tab
        updateTopNavUi()
        renderActiveTab()
        if (tab == MusicTab.FEED && feedTracks.isEmpty() && !isLoadingFeed) {
            fetchFeed(activeMood)
        }
    }

    private fun updateTopNavUi() {
        val likeCount = store.getLikedTrackCount()
        tabLikesText.text = if (likeCount > 0) "Likes $likeCount" else "Likes"
        npLikeCountLabel.text = "♥ $likeCount"

        fun styleTab(btn: LinearLayout, text: TextView, selected: Boolean) {
            btn.background = if (selected) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(accentColor)
                }
            } else null
            text.setTextColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
        }

        styleTab(tabSearchBtn, tabSearchText, activeTab == MusicTab.SEARCH)
        styleTab(tabLikesBtn, tabLikesText, activeTab == MusicTab.LIKES)
        styleTab(tabFeedBtn, tabFeedText, activeTab == MusicTab.FEED)

        searchBarContainer.visibility = if (activeTab == MusicTab.SEARCH) View.VISIBLE else View.GONE
        moodStripScroll.visibility = if (activeTab == MusicTab.FEED) View.VISIBLE else View.GONE
        if (activeTab == MusicTab.FEED) renderMoodPills()
    }

    private fun renderMoodPills() {
        moodStripContainer.removeAllViews()
        YouTubeMusicEngine.feedMoods.forEach { (label, _) ->
            val selected = label == activeMood
            val pill = TextView(activity).apply {
                text = label
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (selected) Color.WHITE else Color.parseColor("#E2E8F0"))
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(if (selected) accentColor else Color.parseColor("#660E1523"))
                    setStroke(dp(1), if (selected) accentColor else Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    if (activeMood != label || feedTracks.isEmpty()) {
                        activeMood = label
                        renderMoodPills()
                        fetchFeed(label)
                    }
                }
            }
            moodStripContainer.addView(pill)
        }
    }

    private fun fetchFeed(mood: String) {
        isLoadingFeed = true
        feedError = null
        if (activeTab == MusicTab.FEED) renderActiveTab()
        YouTubeMusicEngine.loadFeed(mood) { tracks, err ->
            isLoadingFeed = false
            feedTracks = tracks
            feedError = err
            if (activeTab == MusicTab.FEED) renderActiveTab()
        }
    }

    private fun performSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        hideKeyboard()
        lastSearchQuery = clean
        isLoadingSearch = true
        searchError = null
        if (activeTab == MusicTab.SEARCH) renderActiveTab()
        YouTubeMusicEngine.searchTracks(clean) { tracks, err ->
            isLoadingSearch = false
            searchTracks = tracks
            searchError = err
            if (activeTab == MusicTab.SEARCH) renderActiveTab()
        }
    }

    private fun renderActiveTab() {
        listContainer.removeAllViews()
        when (activeTab) {
            MusicTab.FEED -> {
                loadingBar.visibility = if (isLoadingFeed) View.VISIBLE else View.GONE
                if (isLoadingFeed && feedTracks.isEmpty()) {
                    showEmpty("Loading $activeMood music from YouTube...")
                    return
                }
                if (feedTracks.isEmpty()) {
                    showEmpty(feedError ?: "Tap a mood above to load music")
                    return
                }
                hideEmpty()
                val recent = store.getRecentMusicTracks().take(6)
                if (recent.isNotEmpty() && activeMood == "Trending") {
                    addSectionHeader("Recently Played")
                    recent.forEachIndexed { idx, track ->
                        listContainer.addView(buildTrackRow(track, recent, idx))
                    }
                }
                addSectionHeader("$activeMood · Real YouTube Music")
                feedTracks.forEachIndexed { idx, track ->
                    listContainer.addView(buildTrackRow(track, feedTracks, idx))
                }
            }

            MusicTab.SEARCH -> {
                loadingBar.visibility = if (isLoadingSearch) View.VISIBLE else View.GONE
                if (isLoadingSearch) {
                    showEmpty("Searching YouTube for \"$lastSearchQuery\"...")
                    return
                }
                if (searchTracks.isEmpty()) {
                    val hint = if (lastSearchQuery.isBlank()) {
                        "Search any song, singer, or mood\nAd-free Spotify-style audio from real YouTube"
                    } else {
                        searchError ?: "No songs found for \"$lastSearchQuery\""
                    }
                    showEmpty(hint)
                    return
                }
                hideEmpty()
                addSectionHeader("Results · \"${lastSearchQuery}\" (${searchTracks.size})")
                searchTracks.forEachIndexed { idx, track ->
                    listContainer.addView(buildTrackRow(track, searchTracks, idx))
                }
            }

            MusicTab.LIKES -> {
                loadingBar.visibility = View.GONE
                val liked = store.getLikedTracks()
                if (liked.isEmpty()) {
                    showEmpty("No liked songs yet.\nTap the heart ♥ on any song to save it here.")
                    return
                }
                hideEmpty()
                addSectionHeader("Liked Songs (${liked.size})")
                liked.forEachIndexed { idx, track ->
                    listContainer.addView(buildTrackRow(track, liked, idx))
                }
            }
        }
    }

    private fun showEmpty(text: String) {
        emptyStateText.text = text
        emptyStateText.visibility = View.VISIBLE
    }

    private fun hideEmpty() {
        emptyStateText.visibility = View.GONE
    }

    private fun addSectionHeader(label: String) {
        listContainer.addView(TextView(activity).apply {
            text = label
            textSize = 12.5f
            setTextColor(Color.parseColor("#E2E8F0"))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        })
    }

    private fun buildTrackRow(track: MusicTrack, sourceList: List<MusicTrack>, index: Int): View {
        val isCurrent = currentTrack?.videoId == track.videoId
        val hasWp = hasWallpaperProvider()

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(9), dp(8), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(15).toFloat()
                setColor(
                    when {
                        isCurrent -> Color.parseColor("#59FF2E5B")
                        hasWp -> Color.parseColor("#660E1523")
                        else -> Color.parseColor("#E6111827")
                    }
                )
                setStroke(
                    dp(1),
                    if (isCurrent) accentColor else Color.parseColor("#2BFFFFFF")
                )
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                playTrackFromList(sourceList, index, openSheet = false)
            }
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginEnd = dp(12) }
        }
        val thumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(thumb)
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, thumb)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        meta.addView(TextView(activity).apply {
            text = track.title
            textSize = 13.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (isCurrent) Color.WHITE else Color.parseColor("#F1F5F9"))
            setTypeface(typeface, Typeface.BOLD)
        })
        meta.addView(TextView(activity).apply {
            text = if (track.duration.isNotBlank()) "${track.artist} · ${track.duration}" else track.artist
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        })

        val liked = store.isTrackLiked(track.videoId)
        val heartBtn = ImageButton(activity).apply {
            setImageResource(if (liked) R.drawable.ic_music_heart_filled else R.drawable.ic_music_heart)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            contentDescription = "Like song"
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            setOnClickListener { toggleLike(track) }
        }

        row.addView(artFrame)
        row.addView(meta)
        row.addView(heartBtn)
        return row
    }

    private fun toggleLike(track: MusicTrack) {
        val nowLiked = store.toggleLikedTrack(track)
        updateTopNavUi()
        updatePlaybackViews()
        renderActiveTab()
        Toast.makeText(
            activity,
            if (nowLiked) "Added to Likes" else "Removed from Likes",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun playTrackFromList(source: List<MusicTrack>, index: Int, openSheet: Boolean) {
        if (source.isEmpty() || index !in source.indices) return
        queue = source.toMutableList()
        queueIndex = index
        playCurrentTrack()
        if (openSheet) openNowPlayingSheet()
    }

    private fun playCurrentTrack() {
        val track = queue.getOrNull(queueIndex) ?: return
        currentTrack = track
        lastEndedVideoId = ""
        currentSec = 0
        durationSec = YouTubeMusicEngine.parseDurationSeconds(track.duration)
        isBuffering = true
        isPlaying = true
        store.recordRecentMusicTrack(track)

        ensureAudioWebView()
        val watchUrl = "https://m.youtube.com/watch?v=${track.videoId}"
        audioWebView?.loadUrl(watchUrl)
        onRequestNotificationPermission()

        updatePlaybackViews()
        updateExternalMiniPlayer()
        renderActiveTab()
        emitTrackState(force = true)
    }

    private fun playNext() {
        if (queue.isEmpty()) return
        queueIndex = when {
            shuffleEnabled && queue.size > 1 -> {
                var candidate = Random.nextInt(queue.size)
                if (candidate == queueIndex) candidate = (candidate + 1) % queue.size
                candidate
            }
            queueIndex + 1 < queue.size -> queueIndex + 1
            repeatMode == 1 -> 0
            else -> {
                isPlaying = false
                updatePlaybackViews()
                return
            }
        }
        playCurrentTrack()
    }

    private fun playPrev() {
        if (queue.isEmpty()) return
        if (currentSec > 4) {
            seekAudioTo(0)
            currentSec = 0
            updatePlaybackViews()
            return
        }
        queueIndex = if (queueIndex - 1 >= 0) queueIndex - 1 else queue.size - 1
        playCurrentTrack()
    }

    private fun togglePlayPause() {
        if (currentTrack == null) {
            if (feedTracks.isNotEmpty()) playTrackFromList(feedTracks, 0, openSheet = false)
            return
        }
        val targetPlay = !isPlaying
        isPlaying = targetPlay
        audioWebView?.evaluateJavascript(
            if (targetPlay) {
                "(function(){window.__tbUserPaused=false;var v=document.querySelector('video');if(v){v.muted=false;v.play().catch(function(){});}})();"
            } else {
                "(function(){window.__tbUserPaused=true;var v=document.querySelector('video');if(v){v.pause();}})();"
            },
            null
        )
        updatePlaybackViews()
        updateExternalMiniPlayer()
        emitTrackState(force = true)
    }

    private fun seekAudioTo(seconds: Int) {
        audioWebView?.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v&&isFinite(v.duration)){v.currentTime=${seconds.coerceAtLeast(0)};}})();",
            null
        )
    }

    private fun updatePlaybackViews() {
        val track = currentTrack
        if (!uiBuilt) return
        if (track == null) {
            inAppBar.visibility = View.GONE
            return
        }
        inAppBar.visibility = View.VISIBLE
        inAppTitle.text = track.title
        inAppArtist.text = track.artist
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, inAppThumb)

        val liked = store.isTrackLiked(track.videoId)
        val heartRes = if (liked) R.drawable.ic_music_heart_filled else R.drawable.ic_music_heart
        inAppLikeBtn.setImageResource(heartRes)
        npLikeBtn.setImageResource(heartRes)

        val playRes = if (isPlaying) R.drawable.ic_music_pause else R.drawable.ic_music_play
        inAppPlayBtn.setImageResource(playRes)
        npPlayBtn.setImageResource(playRes)

        npTitle.text = track.title
        npArtist.text = track.artist
        npStatusPill.text = when {
            isBuffering -> "Buffering ad-free audio..."
            isPlaying -> "Playing · Ad-Free Audio"
            else -> "Paused"
        }
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, npArt)

        val safeDur = durationSec.coerceAtLeast(1)
        val safeCur = currentSec.coerceIn(0, safeDur)
        inAppProgress.max = safeDur
        inAppProgress.progress = safeCur

        if (!isUserSeeking) {
            npSeekBar.max = safeDur
            npSeekBar.progress = safeCur
            npCurrentTime.text = YouTubeMusicEngine.formatTime(safeCur)
        }
        npTotalTime.text = YouTubeMusicEngine.formatTime(durationSec)

        npShuffleBtn.setColorFilter(if (shuffleEnabled) accentColor else Color.parseColor("#CBD5E1"))
        npRepeatBtn.setColorFilter(if (repeatMode > 0) accentColor else Color.parseColor("#CBD5E1"))
        npRepeatOneBadge.visibility = if (repeatMode == 2) View.VISIBLE else View.GONE
    }

    private fun ensureExternalMiniPlayerBuilt() {
        if (extMiniBuilt) return
        extMiniBuilt = true
        miniPlayerContainer.removeAllViews()

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(12)
                marginEnd = dp(12)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#DE0E1523"))
                setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            elevation = dp(10).toFloat()
            setOnClickListener { openOverlay() }
        }

        extProgress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(2)
            )
            progressDrawable.setColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN)
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(6), dp(7))
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(9).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) }
        }
        extThumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageResource(R.drawable.ic_youtube_music)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(extThumb)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        extTitle = TextView(activity).apply {
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        extArtist = TextView(activity).apply {
            textSize = 10.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        meta.addView(extTitle)
        meta.addView(extArtist)

        extPlayBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_play)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            setOnClickListener { togglePlayPause() }
        }

        extNextBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_music_next)
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener { playNext() }
        }

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.parseColor("#CBD5E1"))
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
            setOnClickListener { stopAndDismiss() }
        }

        row.addView(artFrame)
        row.addView(meta)
        row.addView(extPlayBtn)
        row.addView(extNextBtn)
        row.addView(closeBtn)

        card.addView(extProgress)
        card.addView(row)
        miniPlayerContainer.addView(card)
    }

    fun updateExternalMiniPlayer() {
        val track = currentTrack
        val shouldShow = !isOpen && track != null
        if (!shouldShow) {
            miniPlayerContainer.visibility = View.GONE
            return
        }
        ensureExternalMiniPlayerBuilt()
        miniPlayerContainer.visibility = View.VISIBLE
        extTitle.text = track!!.title
        extArtist.text = track.artist
        YouTubeMusicEngine.loadThumbnail(track.thumbnailUrl, extThumb)
        extPlayBtn.setImageResource(if (isPlaying) R.drawable.ic_music_pause else R.drawable.ic_music_play)
        val safeDur = durationSec.coerceAtLeast(1)
        extProgress.max = safeDur
        extProgress.progress = currentSec.coerceIn(0, safeDur)
    }

    private fun stopAndDismiss() {
        isPlaying = false
        isBuffering = false
        currentTrack = null
        currentSec = 0
        durationSec = 0
        audioWebView?.loadUrl("about:blank")
        miniPlayerContainer.visibility = View.GONE
        if (uiBuilt) updatePlaybackViews()
        emitTrackState(force = true)
    }

    /**
     * Custom WebView subclass that keeps Chromium reporting VISIBLE even when the
     * Activity pauses or the phone screen turns OFF, preventing YouTube audio suspension.
     */
    private inner class BackgroundAudioWebView(ctx: Context) : WebView(ctx) {
        override fun onWindowVisibilityChanged(visibility: Int) {
            if (currentTrack != null && isPlaying) {
                super.onWindowVisibilityChanged(View.VISIBLE)
            } else {
                super.onWindowVisibilityChanged(visibility)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureAudioWebView() {
        if (audioWebView != null) return
        val wv = BackgroundAudioWebView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(dp(1), dp(1))
            alpha = 0.01f
            visibility = View.VISIBLE
            setBackgroundColor(Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
            }
            addJavascriptInterface(MusicBridge(), "TurboMusicBridge")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (store.adBlockEnabled && AdBlockEngine.shouldBlock(request)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    injectAudioController(view)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    injectAudioController(view)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    injectAudioController(view)
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            wv.settings.offscreenPreRaster = false
        }
        audioHost.removeAllViews()
        audioHost.addView(wv)
        audioWebView = wv
    }

    private fun injectAudioController(view: WebView?) {
        if (view == null) return
        view.evaluateJavascript(AdBlockEngine.youtubeAdKillerJs, null)
        view.evaluateJavascript(AdBlockEngine.cosmeticFilterJs, null)
        view.evaluateJavascript(AdBlockEngine.backgroundKeepAliveJs, null)
        view.evaluateJavascript(AUDIO_CONTROLLER_JS, null)
    }

    private inner class MusicBridge {
        @JavascriptInterface
        fun onState(curSec: Int, durSec: Int, playing: Boolean, buffering: Boolean) {
            mainHandler.post {
                if (currentTrack == null) return@post
                if (!isUserSeeking) currentSec = curSec.coerceAtLeast(0)
                if (durSec > 0) durationSec = durSec
                isPlaying = playing
                isBuffering = buffering
                updatePlaybackViews()
                updateExternalMiniPlayer()
                emitTrackState()
            }
        }

        @JavascriptInterface
        fun onTrackEnded() {
            mainHandler.post {
                val vid = currentTrack?.videoId ?: return@post
                if (lastEndedVideoId == vid) return@post
                lastEndedVideoId = vid
                if (repeatMode == 2) {
                    lastEndedVideoId = ""
                    currentSec = 0
                    seekAudioTo(0)
                    audioWebView?.evaluateJavascript(
                        "(function(){var v=document.querySelector('video');if(v){v.muted=false;v.play().catch(function(){});}})();",
                        null
                    )
                } else {
                    playNext()
                }
            }
        }
    }

    private fun showKeyboard(view: View) {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        } catch (_: Exception) {
        }
    }

    private fun hideKeyboard() {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlayRoot.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val AUDIO_CONTROLLER_JS = """
            (function() {
                if (window.__tbMusicBridgeApplied) return;
                window.__tbMusicBridgeApplied = true;
                var sentEnded = false;
                var lastHref = location.href;

                try {
                    window.addEventListener('pagehide', function(e) { e.stopImmediatePropagation(); }, true);
                    window.addEventListener('freeze', function(e) { e.stopImmediatePropagation(); }, true);
                    document.addEventListener('webkitvisibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                } catch (e) {}

                function tryStartVideo(v) {
                    if (!v) return;
                    try {
                        var player = document.querySelector('.html5-video-player, #movie_player');
                        var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                        if (!isAd) {
                            v.muted = false;
                            v.volume = 1.0;
                            if (v.paused && !window.__tbUserPaused) {
                                var playBtn = document.querySelector('.ytp-large-play-button, button[aria-label="Play"]');
                                if (playBtn) { try { playBtn.click(); } catch (e) {} }
                                v.play().catch(function() {});
                            }
                        }
                    } catch (e) {}
                }

                // Dismiss annoying mobile YouTube popups (Open app / Sign in / Consent)
                function dismissPopups() {
                    try {
                        var selectors = [
                            'ytm-mealbar-promo-renderer button',
                            'button[aria-label="Dismiss"]',
                            'button[aria-label="Close"]',
                            '.ytm-promo-renderer-dismiss-button'
                        ];
                        for (var i = 0; i < selectors.length; i++) {
                            var el = document.querySelector(selectors[i]);
                            if (el && el.offsetParent !== null) {
                                el.click();
                            }
                        }
                    } catch (e) {}
                }

                setInterval(function() {
                    if (location.href !== lastHref) {
                        lastHref = location.href;
                        sentEnded = false;
                    }
                    dismissPopups();
                    var v = document.querySelector('video');
                    if (!v) {
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onState(0, 0, true, true);
                        }
                        return;
                    }
                    if (!v.__tbEndHook) {
                        v.__tbEndHook = true;
                        v.addEventListener('ended', function() {
                            var player = document.querySelector('.html5-video-player, #movie_player');
                            var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                            if (!isAd && !sentEnded && window.TurboMusicBridge) {
                                sentEnded = true;
                                window.TurboMusicBridge.onTrackEnded();
                            }
                        });
                    }
                    var player = document.querySelector('.html5-video-player, #movie_player');
                    var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                    if (isAd) {
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onState(0, 0, true, true);
                        }
                        return;
                    }
                    tryStartVideo(v);
                    var cur = isFinite(v.currentTime) ? Math.floor(v.currentTime) : 0;
                    var dur = isFinite(v.duration) && v.duration > 0 ? Math.floor(v.duration) : 0;
                    var playing = !v.paused && !v.ended;
                    var buffering = v.readyState < 3 && playing;
                    if (dur > 2 && cur >= dur - 1 && !sentEnded && !v.paused) {
                        sentEnded = true;
                        if (window.TurboMusicBridge) {
                            window.TurboMusicBridge.onTrackEnded();
                        }
                        return;
                    }
                    if (window.TurboMusicBridge) {
                        window.TurboMusicBridge.onState(cur, dur, playing, buffering);
                    }
                }, 480);
            })();
        """
    }
}
