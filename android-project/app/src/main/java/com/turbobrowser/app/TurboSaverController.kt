package com.turbobrowser.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen glass Turbo Saver built-in app overlay.
 * - Multi-client extraction (YouTube InnerTube ANDROID_VR/IOS/TV + Piped/Invidious + Instagram Embed + headless Chromium sniffer).
 * - Built-in chunked HTTP Range downloader + lossless Android MediaMuxer HD Video+Audio merger!
 * - Live in-app progress bar, real error messages, and direct Scoped Storage save to Downloads/TurboSaver/.
 */
class TurboSaverController(
    private val activity: Activity,
    private val store: BrowserStore,
    private val overlayRoot: FrameLayout,
    private val hasWallpaperProvider: () -> Boolean,
    private val onOpenInBrowser: (url: String) -> Unit,
    private val onVisibilityChanged: () -> Unit
) {

    enum class SaverTab { SAVE, DOWNLOADS }

    var isOpen: Boolean = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private var uiBuilt = false
    private var activeTab: SaverTab = SaverTab.SAVE
    private var isResolving = false
    private var statusMessage = "Finding full HD video & audio stream..."
    private var currentResult: SaverResolveResult? = null

    // Live in-app download state
    private var activeDownloadProgress: SaverDownloadProgress? = null
    private var activeDownloadCancel: AtomicBoolean? = null
    private var lastDownloadError: String? = null
    private var lastCompletedItem: Triple<String, String, String>? = null // (fileName, savedUri, mimeType)

    // Live progress card views (updated smoothly without rebuilding the whole screen)
    private var progressCardView: LinearLayout? = null
    private var progressStageText: TextView? = null
    private var progressBarView: ProgressBar? = null
    private var progressBytesText: TextView? = null

    // Headless sniffer state
    private var sniffWebView: WebView? = null
    private var sniffPollRunnable: Runnable? = null
    private var sniffTimeoutRunnable: Runnable? = null
    private var sniffStageRunnable: Runnable? = null
    private var activeResolveToken = 0

    private lateinit var tabSaveBtn: LinearLayout
    private lateinit var tabDownloadsBtn: LinearLayout
    private lateinit var tabSaveText: TextView
    private lateinit var tabDownloadsText: TextView
    private lateinit var contentContainer: LinearLayout
    private lateinit var urlInput: EditText

    private val accentColor = Color.parseColor("#0EA5E9")

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    fun openOverlay() {
        ensureUiBuilt()
        isOpen = true
        applyGlassTheme()
        overlayRoot.alpha = 0f
        overlayRoot.visibility = View.VISIBLE
        overlayRoot.bringToFront()
        overlayRoot.animate().alpha(1f).setDuration(160).start()
        updateTabsUi()
        renderContent()
        onVisibilityChanged()
    }

    fun closeOverlay() {
        if (!isOpen) return
        cancelSniffer()
        hideKeyboard()
        overlayRoot.animate().alpha(0f).setDuration(130).withEndAction {
            overlayRoot.visibility = View.GONE
            isOpen = false
            onVisibilityChanged()
        }.start()
    }

    fun handleBack(): Boolean {
        if (!isOpen) return false
        closeOverlay()
        return true
    }

    fun refreshTheme() {
        if (!uiBuilt) return
        applyGlassTheme()
        renderContent()
    }

    private fun applyGlassTheme() {
        val hasWp = hasWallpaperProvider()
        overlayRoot.setBackgroundColor(
            if (hasWp) Color.parseColor("#42050912") else Color.parseColor("#F5070A10")
        )
    }

    private fun ensureUiBuilt() {
        if (uiBuilt) return
        uiBuilt = true
        overlayRoot.removeAllViews()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(26), dp(14), dp(16))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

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
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) }
        }

        val savePair = buildTab(R.drawable.ic_saver_download, "Save") {
            activeTab = SaverTab.SAVE
            updateTabsUi()
            renderContent()
        }
        tabSaveBtn = savePair.first
        tabSaveText = savePair.second

        val dlPair = buildTab(R.drawable.ic_exam_doc, "Saved") {
            hideKeyboard()
            activeTab = SaverTab.DOWNLOADS
            updateTabsUi()
            renderContent()
        }
        tabDownloadsBtn = dlPair.first
        tabDownloadsText = dlPair.second

        tabsPill.addView(tabSaveBtn)
        tabsPill.addView(tabDownloadsBtn)

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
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

        val scroll = ScrollView(activity).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        contentContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(24))
        }
        scroll.addView(contentContainer)
        root.addView(scroll)

        overlayRoot.addView(root)
    }

    private fun buildTab(iconRes: Int, label: String, onClick: () -> Unit): Pair<LinearLayout, TextView> {
        val tab = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }
        val icon = ImageView(activity).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
        }
        val txt = TextView(activity).apply {
            text = label
            textSize = 12.5f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        tab.addView(icon)
        tab.addView(txt)
        return tab to txt
    }

    private fun updateTabsUi() {
        val count = store.getSavedDownloads().size
        tabDownloadsText.text = if (count > 0) "Saved ($count)" else "Saved"

        fun style(btn: LinearLayout, txt: TextView, selected: Boolean) {
            btn.background = if (selected) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(accentColor)
                }
            } else null
            txt.setTextColor(if (selected) Color.WHITE else Color.parseColor("#CBD5E1"))
        }
        style(tabSaveBtn, tabSaveText, activeTab == SaverTab.SAVE)
        style(tabDownloadsBtn, tabDownloadsText, activeTab == SaverTab.DOWNLOADS)
    }

    private fun glassCardBg(strokeColor: Int = Color.parseColor("#38FFFFFF")): GradientDrawable {
        val hasWp = hasWallpaperProvider()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(if (hasWp) Color.parseColor("#700E1523") else Color.parseColor("#EB111827"))
            setStroke(dp(1), strokeColor)
        }
    }

    private fun renderContent() {
        progressCardView = null
        progressStageText = null
        progressBarView = null
        progressBytesText = null
        contentContainer.removeAllViews()

        // Always show live download progress banner at top if a download is running
        activeDownloadProgress?.let { prog ->
            contentContainer.addView(buildProgressCard(prog))
        }

        if (activeTab == SaverTab.SAVE) {
            renderSaveTab()
        } else {
            renderDownloadsTab()
        }
    }

    private fun buildProgressCard(prog: SaverDownloadProgress): LinearLayout {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = glassCardBg(Color.parseColor("#880EA5E9"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val topRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(activity).apply {
            text = prog.title
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        val stageTv = TextView(activity).apply {
            text = prog.stage
            textSize = 11f
            setTextColor(Color.parseColor("#7DD3FC"))
        }
        titleCol.addView(stageTv)

        val cancelBtn = TextView(activity).apply {
            text = "Cancel"
            textSize = 11f
            setTextColor(Color.parseColor("#FCA5A5"))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(Color.parseColor("#33EF4444"))
            }
            setOnClickListener {
                activeDownloadCancel?.set(true)
            }
        }
        topRow.addView(titleCol)
        topRow.addView(cancelBtn)
        card.addView(topRow)

        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = prog.percent < 0
            if (prog.percent >= 0) progress = prog.percent
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply { topMargin = dp(8); bottomMargin = dp(4) }
        }
        card.addView(bar)

        val bytesTv = TextView(activity).apply {
            text = formatProgressLine(prog)
            textSize = 10.5f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        card.addView(bytesTv)

        progressCardView = card
        progressStageText = stageTv
        progressBarView = bar
        progressBytesText = bytesTv
        return card
    }

    private fun updateLiveProgressCard(prog: SaverDownloadProgress) {
        if (!isOpen) return
        if (progressCardView == null) {
            renderContent()
            return
        }
        progressStageText?.text = prog.stage
        progressBarView?.apply {
            if (prog.percent < 0) {
                isIndeterminate = true
            } else {
                isIndeterminate = false
                progress = prog.percent
            }
        }
        progressBytesText?.text = formatProgressLine(prog)
    }

    private fun formatProgressLine(prog: SaverDownloadProgress): String {
        val dl = TurboSaverEngine.approxSizeLabel(prog.downloadedBytes).removePrefix(" · ")
        val tot = TurboSaverEngine.approxSizeLabel(prog.totalBytes).removePrefix(" · ")
        val pctStr = if (prog.percent >= 0) "${prog.percent}%" else "..."
        return when {
            dl.isNotBlank() && tot.isNotBlank() -> "$pctStr · $dl / $tot"
            dl.isNotBlank() -> "$pctStr · $dl"
            else -> pctStr
        }
    }

    private fun renderSaveTab() {
        // Hero Header
        val hero = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = glassCardBg(Color.parseColor("#550EA5E9"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        hero.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_turbo_saver)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
        })
        val heroCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        heroCol.addView(TextView(activity).apply {
            text = "Turbo Saver"
            textSize = 17f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        heroCol.addView(TextView(activity).apply {
            text = "Direct HD Video (MP4 + Audio) & Full Audio (M4A) · Built-in fast engine"
            textSize = 11.5f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        hero.addView(heroCol)
        contentContainer.addView(hero)

        // Paste URL Input Card
        val inputCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = glassCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val inputRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#55070B14"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
        }

        val prevText = if (::urlInput.isInitialized) urlInput.text?.toString().orEmpty() else currentResult?.sourceUrl.orEmpty()
        urlInput = EditText(activity).apply {
            hint = "Paste YouTube, Instagram Reel, X or MP4 link..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            setText(prevText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setOnEditorActionListener { _, actionId, event ->
                val go = actionId == EditorInfo.IME_ACTION_GO ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                if (go) {
                    triggerResolve(text.toString())
                    true
                } else false
            }
        }
        inputRow.addView(urlInput)

        if (prevText.isNotBlank()) {
            inputRow.addView(TextView(activity).apply {
                text = "✕"
                textSize = 14f
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(8), dp(4), dp(6), dp(4))
                setOnClickListener {
                    cancelSniffer()
                    isResolving = false
                    lastDownloadError = null
                    lastCompletedItem = null
                    urlInput.setText("")
                    currentResult = null
                    renderContent()
                }
            })
        }
        inputCard.addView(inputRow)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        btnRow.addView(TextView(activity).apply {
            text = "Paste & Fetch"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#33FFFFFF"))
                setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString().orEmpty().trim()
                if (clip.isBlank()) {
                    Toast.makeText(activity, "Clipboard is empty — copy a link first", Toast.LENGTH_SHORT).show()
                } else {
                    urlInput.setText(clip)
                    triggerResolve(clip)
                }
            }
        })

        btnRow.addView(TextView(activity).apply {
            text = if (isResolving) "Fetching..." else "Fetch Video"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { triggerResolve(urlInput.text.toString()) }
        })

        inputCard.addView(btnRow)
        contentContainer.addView(inputCard)

        // Show last download success card with 1-tap Play / Open button
        lastCompletedItem?.let { (fileName, savedUri, mime) ->
            val okCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(11), dp(12), dp(11))
                background = glassCardBg(Color.parseColor("#8810B981"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            val okCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            okCol.addView(TextView(activity).apply {
                text = "Saved to Downloads/TurboSaver/"
                textSize = 11.5f
                setTextColor(Color.parseColor("#6EE7B7"))
                setTypeface(typeface, Typeface.BOLD)
            })
            okCol.addView(TextView(activity).apply {
                text = fileName
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
            })
            okCard.addView(okCol)
            okCard.addView(TextView(activity).apply {
                text = "Play"
                textSize = 12f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#10B981"))
                }
                setOnClickListener { openSavedFile(savedUri, mime) }
            })
            contentContainer.addView(okCard)
        }

        // Show exact last download error message if any
        lastDownloadError?.let { err ->
            val errCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(11), dp(14), dp(11))
                background = glassCardBg(Color.parseColor("#88EF4444"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            errCard.addView(TextView(activity).apply {
                text = "Download Error: $err"
                textSize = 12f
                setTextColor(Color.parseColor("#FCA5A5"))
            })
            contentContainer.addView(errCard)
        }

        // Loading Indicator
        if (isResolving) {
            val loadingCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = glassCardBg(Color.parseColor("#550EA5E9"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            loadingCard.addView(ProgressBar(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(12) }
            })
            val txtCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            txtCol.addView(TextView(activity).apply {
                text = statusMessage
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })
            txtCol.addView(TextView(activity).apply {
                text = "Finding direct full MP4 + Audio / M4A streams"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
            })
            loadingCard.addView(txtCol)
            contentContainer.addView(loadingCard)
            return
        }

        val res = currentResult
        if (res != null) {
            renderResultCard(res)
        } else {
            val infoCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = glassCardBg()
            }
            infoCard.addView(TextView(activity).apply {
                text = "Supported Full Downloads"
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            })
            infoCard.addView(TextView(activity).apply {
                text = "• YouTube Full HD Video (MP4 merged with Audio!) & Full Audio (M4A)\n• Instagram Reels, Videos & HD Photos\n• X / Twitter, Facebook, Pinterest, TikTok & Reddit\n• Direct MP4, MP3, M4A, JPG, PNG & PDF links\n\nLive progress bar · Saves straight to Downloads/TurboSaver/"
                textSize = 12f
                setLineSpacing(dp(3).toFloat(), 1f)
                setTextColor(Color.parseColor("#CBD5E1"))
            })
            contentContainer.addView(infoCard)
        }
    }

    private fun renderResultCard(res: SaverResolveResult) {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = glassCardBg(Color.parseColor("#550EA5E9"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val artFrame = FrameLayout(activity).apply {
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginEnd = dp(12) }
        }
        val thumb = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        artFrame.addView(thumb)
        YouTubeMusicEngine.loadThumbnail(res.thumbnailUrl, thumb, R.drawable.ic_turbo_saver)

        val meta = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val mediaCount = res.options.count { !it.isThumbnail }
        meta.addView(TextView(activity).apply {
            text = if (mediaCount > 0) "${res.platform.uppercase()} · READY TO DOWNLOAD" else res.platform.uppercase()
            textSize = 10f
            setTextColor(if (mediaCount > 0) Color.parseColor("#34D399") else Color.parseColor("#FDE68A"))
            setTypeface(typeface, Typeface.BOLD)
        })
        meta.addView(TextView(activity).apply {
            text = res.title
            textSize = 14f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        })

        header.addView(artFrame)
        header.addView(meta)
        card.addView(header)

        val sortedOptions = res.options.sortedBy { opt ->
            when {
                !opt.isAudio && !opt.isThumbnail -> 0
                opt.isAudio -> 1
                else -> 2
            }
        }

        sortedOptions.forEach { opt ->
            val bgColor = when {
                opt.isThumbnail -> Color.parseColor("#2AFFFFFF")
                opt.isAudio -> Color.parseColor("#8B5CF6")
                else -> accentColor
            }
            card.addView(TextView(activity).apply {
                text = "⬇  ${opt.label}"
                textSize = if (opt.isThumbnail) 12f else 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(14), dp(if (opt.isThumbnail) 9 else 12), dp(14), dp(if (opt.isThumbnail) 9 else 12))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(bgColor)
                    if (opt.isThumbnail) setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    startInAppDownload(res.title, res.platform, opt)
                }
            })
        }

        if (!res.fallbackMessage.isNullOrBlank()) {
            card.addView(TextView(activity).apply {
                text = res.fallbackMessage
                textSize = 12f
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(dp(4), dp(4), dp(4), dp(8))
            })
        }

        if (mediaCount == 0 && res.sourceUrl.startsWith("http")) {
            val actionRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            }
            actionRow.addView(TextView(activity).apply {
                text = "Retry Deep Scan"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(accentColor)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
                setOnClickListener {
                    isResolving = true
                    statusMessage = "Deep-scanning stream inside engine..."
                    renderContent()
                    startHeadlessSniffer(res, activeResolveToken, forceMainPageFirst = true)
                }
            })
            actionRow.addView(TextView(activity).apply {
                text = if (res.platform == "Instagram") "Login to ${res.platform}" else "Open Link"
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#33FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#44FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    closeOverlay()
                    onOpenInBrowser(res.sourceUrl)
                }
            })
            card.addView(actionRow)
        }

        contentContainer.addView(card)
    }

    private fun startInAppDownload(title: String, platform: String, opt: SaverMediaOption) {
        if (activeDownloadProgress != null) {
            Toast.makeText(activity, "Wait for current download or tap Cancel first", Toast.LENGTH_SHORT).show()
            return
        }
        lastDownloadError = null
        lastCompletedItem = null
        val cancelFlag = AtomicBoolean(false)
        activeDownloadCancel = cancelFlag
        activeDownloadProgress = SaverDownloadProgress(title, "Starting download...", 0, 0L, opt.expectedBytes)
        renderContent()

        TurboSaverEngine.downloadOptionInApp(
            context = activity,
            title = title,
            platform = platform,
            option = opt,
            cancelFlag = cancelFlag,
            onProgress = { prog ->
                activeDownloadProgress = prog
                updateLiveProgressCard(prog)
            },
            onComplete = { result ->
                activeDownloadProgress = null
                activeDownloadCancel = null
                if (result.success) {
                    val sizeStr = TurboSaverEngine.approxSizeLabel(result.sizeBytes).removePrefix(" · ").ifBlank { opt.extension.uppercase() }
                    store.addSavedDownload(
                        SavedDownloadItem(
                            id = "dl_${System.currentTimeMillis()}",
                            title = title,
                            platform = platform,
                            fileName = result.fileName,
                            sourceUrl = result.savedUri,
                            sizeLabel = sizeStr,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    lastCompletedItem = Triple(result.fileName, result.savedUri, opt.mimeType)
                    updateTabsUi()
                    Toast.makeText(activity, "Saved: ${result.fileName} ($sizeStr)", Toast.LENGTH_LONG).show()
                } else {
                    lastDownloadError = result.errorMessage.ifBlank { "Download failed." }
                    Toast.makeText(activity, lastDownloadError, Toast.LENGTH_LONG).show()
                }
                if (isOpen) renderContent()
            }
        )
    }

    private fun openSavedFile(uriStr: String, mime: String) {
        try {
            val uri = Uri.parse(uriStr)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {
            try {
                activity.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
            } catch (_: Exception) {
                Toast.makeText(activity, "Open Files → Downloads → TurboSaver", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderDownloadsTab() {
        val list = store.getSavedDownloads()
        contentContainer.addView(TextView(activity).apply {
            text = "Open Phone Downloads Folder"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener {
                try {
                    activity.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                } catch (_: Exception) {
                    Toast.makeText(activity, "Open Files app → Downloads → TurboSaver", Toast.LENGTH_SHORT).show()
                }
            }
        })

        if (list.isEmpty()) {
            contentContainer.addView(TextView(activity).apply {
                text = "No saved files yet.\nPaste a link in the Save tab to download full video, audio, or images."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(20), dp(36), dp(20), dp(20))
            })
            return
        }

        list.forEach { item ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(10), dp(12))
                background = glassCardBg()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (item.sourceUrl.startsWith("content://") || item.sourceUrl.startsWith("file://")) {
                        val mime = when {
                            item.fileName.endsWith(".mp4", true) -> "video/mp4"
                            item.fileName.endsWith(".webm", true) -> "video/webm"
                            item.fileName.endsWith(".m4a", true) -> "audio/mp4"
                            item.fileName.endsWith(".mp3", true) -> "audio/mpeg"
                            item.fileName.endsWith(".jpg", true) || item.fileName.endsWith(".jpeg", true) -> "image/jpeg"
                            item.fileName.endsWith(".png", true) -> "image/png"
                            else -> "*/*"
                        }
                        openSavedFile(item.sourceUrl, mime)
                    } else {
                        try {
                            activity.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                        } catch (_: Exception) {
                            Toast.makeText(activity, "Files → Downloads → TurboSaver", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            val meta = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            meta.addView(TextView(activity).apply {
                text = item.title
                textSize = 13.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })
            meta.addView(TextView(activity).apply {
                text = "${item.platform} · ${item.sizeLabel} · ${item.fileName}"
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })
            val delBtn = ImageButton(activity).apply {
                setImageResource(R.drawable.ic_nav_close)
                setColorFilter(Color.parseColor("#CBD5E1"))
                background = null
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                setOnClickListener {
                    store.removeSavedDownload(item.id)
                    updateTabsUi()
                    renderContent()
                }
            }
            row.addView(meta)
            row.addView(delBtn)
            contentContainer.addView(row)
        }
    }

    private fun triggerResolve(raw: String) {
        val clean = raw.trim()
        if (clean.isBlank()) {
            Toast.makeText(activity, "Paste a link first", Toast.LENGTH_SHORT).show()
            return
        }
        hideKeyboard()
        cancelSniffer()
        lastDownloadError = null
        lastCompletedItem = null
        val token = ++activeResolveToken
        isResolving = true
        statusMessage = "Analyzing link & extracting full video/audio..."
        currentResult = null
        renderContent()

        TurboSaverEngine.resolveLink(clean) { result ->
            if (token != activeResolveToken) return@resolveLink
            val hasFullMedia = result.options.any { !it.isThumbnail }
            if (hasFullMedia || !result.needsBrowserExtraction) {
                isResolving = false
                currentResult = result
                if (isOpen && activeTab == SaverTab.SAVE) renderContent()
            } else {
                statusMessage = "Loading ${result.platform} stream directly..."
                if (isOpen && activeTab == SaverTab.SAVE) renderContent()
                startHeadlessSniffer(result, token, forceMainPageFirst = false)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startHeadlessSniffer(
        baseResult: SaverResolveResult,
        token: Int,
        forceMainPageFirst: Boolean
    ) {
        cancelSniffer()
        if (token != activeResolveToken) return

        val foundVideos = LinkedHashSet<String>()
        val foundAudios = LinkedHashSet<String>()
        val foundImages = LinkedHashSet<String>()
        val capturedHeaders = LinkedHashMap<String, String>()
        var capturedTitle = baseResult.title
        var capturedThumb = baseResult.thumbnailUrl
        var finished = false
        var triedSecondStage = false

        val isYouTube = baseResult.platform == "YouTube"
        val isInstagram = baseResult.platform == "Instagram"

        val startUrl = when {
            forceMainPageFirst -> baseResult.sourceUrl
            baseResult.preferredSniffUrl.isNotBlank() -> baseResult.preferredSniffUrl
            else -> baseResult.sourceUrl
        }
        val activeUa = if (isInstagram) TurboSaverEngine.DESKTOP_UA else TurboSaverEngine.MOBILE_UA
        capturedHeaders["User-Agent"] = activeUa
        capturedHeaders["Referer"] = if (isInstagram) "https://www.instagram.com/" else if (isYouTube) "https://m.youtube.com/" else baseResult.sourceUrl

        fun recordCandidateUrl(raw: String) {
            if (raw.isBlank() || raw.startsWith("blob:") || raw.startsWith("data:")) return
            val lower = raw.lowercase()
            if (isYouTube && lower.contains("googlevideo.com/videoplayback")) {
                val full = TurboSaverEngine.cleanStreamUrl(raw)
                when {
                    lower.contains("mime=audio") || lower.contains("mime%3daudio") -> {
                        if (foundAudios.size < 3) foundAudios.add(full)
                    }
                    lower.contains("mime=video") || lower.contains("mime%3dvideo") -> {
                        if (foundVideos.size < 3) foundVideos.add(full)
                    }
                }
                return
            }
            val looksVideo = (lower.contains(".mp4") || lower.contains("cdninstagram.com/v/") ||
                lower.contains("video.twimg.com") || lower.contains("v.redd.it") ||
                (lower.contains("fbcdn.net") && (lower.contains("mp4") || lower.contains("video")))) &&
                !lower.contains(".mp4.jpg") && !lower.contains("static.cdninstagram")
            if (looksVideo) {
                val full = TurboSaverEngine.cleanStreamUrl(raw)
                if (foundVideos.size < 4) foundVideos.add(full)
            }
        }

        fun finishSniff() {
            if (finished || token != activeResolveToken) return
            finished = true
            mainHandler.post {
                cancelSniffer()
                val cookie = TurboSaverEngine.getSafeCookie(if (isInstagram) "https://www.instagram.com" else if (isYouTube) "https://www.youtube.com" else baseResult.sourceUrl)
                if (cookie.isNotBlank()) capturedHeaders["Cookie"] = cookie

                val finalOptions = mutableListOf<SaverMediaOption>()
                val seen = HashSet<String>()

                foundVideos.forEachIndexed { idx, vUrl ->
                    if (seen.add(vUrl)) {
                        val isYtMuxed = isYouTube && (vUrl.contains("itag=18") || vUrl.contains("itag=22") || vUrl.contains("itag%3D18") || vUrl.contains("itag%3D22"))
                        val qLabel = when {
                            isYouTube && (vUrl.contains("itag=22") || vUrl.contains("itag%3D22")) -> "Full Video 720p HD (MP4 + Audio)"
                            isYouTube && (vUrl.contains("itag=18") || vUrl.contains("itag%3D18")) -> "Full Video 360p (MP4 + Audio)"
                            isYouTube -> if (idx == 0) "Video Stream (MP4)" else "Video Stream ${idx + 1} (MP4)"
                            idx == 0 -> "Download Full Video (MP4 HD)"
                            else -> "Download Video Option ${idx + 1} (MP4)"
                        }
                        val isWebm = vUrl.lowercase().contains("video/webm") || vUrl.lowercase().contains(".webm")
                        finalOptions.add(
                            SaverMediaOption(
                                label = if (isYtMuxed) qLabel else qLabel.replace("MP4", if (isWebm) "WEBM" else "MP4"),
                                url = vUrl,
                                extension = if (isWebm) "webm" else "mp4",
                                mimeType = if (isWebm) "video/webm" else "video/mp4",
                                headers = capturedHeaders.toMap(),
                                allowCookieFallback = !isYouTube
                            )
                        )
                    }
                }

                foundAudios.forEachIndexed { idx, aUrl ->
                    if (seen.add(aUrl) && idx == 0) {
                        val isWebm = aUrl.lowercase().contains("audio/webm") || aUrl.lowercase().contains("mime%3daudio%2fwebm")
                        finalOptions.add(
                            SaverMediaOption(
                                label = if (isWebm) "Full Audio Only (WEBM)" else "Full Audio Only (M4A)",
                                url = aUrl,
                                extension = if (isWebm) "webm" else "m4a",
                                mimeType = if (isWebm) "audio/webm" else "audio/mp4",
                                isAudio = true,
                                headers = capturedHeaders.toMap(),
                                allowCookieFallback = !isYouTube
                            )
                        )
                    }
                }

                baseResult.options.filter { !it.isThumbnail }.forEach { opt ->
                    if (seen.add(opt.url)) finalOptions.add(opt)
                }

                val coverUrl = foundImages.firstOrNull().orEmpty().ifBlank { capturedThumb }
                if (coverUrl.startsWith("http") && seen.add(coverUrl)) {
                    finalOptions.add(
                        SaverMediaOption(
                            label = if (finalOptions.isEmpty()) "Save Image / Cover (JPG)" else "Save Thumbnail / Cover (JPG)",
                            url = coverUrl,
                            extension = "jpg",
                            mimeType = "image/jpeg",
                            isThumbnail = finalOptions.isNotEmpty(),
                            headers = capturedHeaders.toMap(),
                            allowCookieFallback = true
                        )
                    )
                } else {
                    baseResult.options.filter { it.isThumbnail }.forEach { opt ->
                        if (seen.add(opt.url)) finalOptions.add(opt)
                    }
                }

                val hasRealStream = finalOptions.any { !it.isThumbnail }
                val msg = if (!hasRealStream) {
                    if (isInstagram) {
                        "Ye Instagram Reel private ya login-locked hai. Ek baar 'Login to Instagram' se sign in karo, phir wapas Fetch Video dabao to full MP4 download ho jayega."
                    } else if (isYouTube) {
                        "YouTube ne is video ka direct stream temporarily block kiya hai. 'Retry Deep Scan' ya 'Open Link' try karein."
                    } else {
                        "${baseResult.platform} ne direct video link hide kiya hai. 'Retry Deep Scan' dabao ya ek baar login karke try karo."
                    }
                } else null

                isResolving = false
                currentResult = baseResult.copy(
                    title = capturedTitle,
                    thumbnailUrl = capturedThumb.ifBlank { coverUrl },
                    options = finalOptions,
                    fallbackMessage = msg,
                    needsBrowserExtraction = false
                )
                if (isOpen && activeTab == SaverTab.SAVE) renderContent()
            }
        }

        val wv = WebView(activity).apply {
            alpha = 0f
            isClickable = false
            isFocusable = false
            layoutParams = FrameLayout.LayoutParams(1, 1)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.userAgentString = activeUa
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    request?.url?.toString()?.let { u ->
                        mainHandler.post { recordCandidateUrl(u) }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onLoadResource(view: WebView?, url: String?) {
                    super.onLoadResource(view, url)
                    if (url != null) recordCandidateUrl(url)
                }
            }
        }

        sniffWebView = wv
        overlayRoot.addView(wv)
        wv.loadUrl(startUrl)

        val jsProbe = """
            (function(){
              var out = {videos:[], audios:[], images:[], title:""};
              try {
                out.title = document.title || "";
                var vids = document.querySelectorAll('video');
                for (var i = 0; i < vids.length; i++) {
                  var v = vids[i];
                  v.muted = true;
                  v.volume = 0;
                  if (v.src && v.src.indexOf('http') === 0) out.videos.push(v.src);
                  if (v.currentSrc && v.currentSrc.indexOf('http') === 0) out.videos.push(v.currentSrc);
                  var sources = v.querySelectorAll('source');
                  for (var j = 0; j < sources.length; j++) {
                    if (sources[j].src && sources[j].src.indexOf('http') === 0) out.videos.push(sources[j].src);
                  }
                  if (v.paused) { try { v.play().catch(function(){}); } catch(e){} }
                }
                var playBtn = document.querySelector('.EmbeddedMediaPlayButton, [aria-label="Play"], .ytp-large-play-button, button[aria-label*="Play"]');
                if (playBtn && vids.length === 0) { try { playBtn.click(); } catch(e){} }

                if (window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.streamingData) {
                  var sd = window.ytInitialPlayerResponse.streamingData;
                  if (window.ytInitialPlayerResponse.videoDetails && window.ytInitialPlayerResponse.videoDetails.title) {
                    out.title = window.ytInitialPlayerResponse.videoDetails.title;
                  }
                  var fmts = sd.formats || [];
                  for (var f = 0; f < fmts.length; f++) {
                    if (fmts[f].url) out.videos.push(fmts[f].url);
                  }
                  var afmts = sd.adaptiveFormats || [];
                  for (var a = 0; a < afmts.length; a++) {
                    var mt = (afmts[a].mimeType || '').toLowerCase();
                    if (afmts[a].url && mt.indexOf('audio/mp4') === 0) out.audios.push(afmts[a].url);
                    else if (afmts[a].url && mt.indexOf('video/mp4') === 0 && afmts[a].height && afmts[a].height <= 720) out.videos.push(afmts[a].url);
                  }
                }

                var ogv = document.querySelector('meta[property="og:video"], meta[property="og:video:secure_url"]');
                if (ogv && ogv.content && ogv.content.indexOf('http') === 0) out.videos.push(ogv.content);
                var ogi = document.querySelector('meta[property="og:image"]');
                if (ogi && ogi.content && ogi.content.indexOf('http') === 0) out.images.push(ogi.content);

                var html = document.documentElement.innerHTML || "";
                var regexes = [
                  /"video_url"\s*:\s*"(https:[^"]+)"/g,
                  /"playable_url_quality_hd"\s*:\s*"(https:[^"]+)"/g,
                  /"playable_url"\s*:\s*"(https:[^"]+)"/g,
                  /"browser_native_hd_url"\s*:\s*"(https:[^"]+)"/g
                ];
                for (var r = 0; r < regexes.length; r++) {
                  var m;
                  while ((m = regexes[r].exec(html)) !== null && out.videos.length < 6) {
                    var u = m[1].replace(/\\u0026/g, '&').replace(/\\\//g, '/').replace(/\\u003d/g, '=');
                    if (u.indexOf('http') === 0) out.videos.push(u);
                  }
                }
              } catch(e){}
              return JSON.stringify(out);
            })();
        """.trimIndent()

        val poll = object : Runnable {
            override fun run() {
                if (finished || token != activeResolveToken) return
                val activeWv = sniffWebView ?: return
                activeWv.evaluateJavascript(jsProbe) { rawJson ->
                    if (finished || token != activeResolveToken) return@evaluateJavascript
                    try {
                        if (!rawJson.isNullOrBlank() && rawJson != "null") {
                            val unwrapped = org.json.JSONTokener(rawJson).nextValue()?.toString().orEmpty()
                            val obj = JSONObject(unwrapped)
                            val t = obj.optString("title", "").trim()
                            if (t.isNotBlank() && !t.equals("Instagram", true) && !t.equals("YouTube", true)) {
                                capturedTitle = t.take(110)
                            }
                            val vids = obj.optJSONArray("videos") ?: JSONArray()
                            for (i in 0 until vids.length()) {
                                val u = vids.optString(i, "")
                                if (u.startsWith("http")) recordCandidateUrl(u)
                            }
                            val auds = obj.optJSONArray("audios") ?: JSONArray()
                            for (i in 0 until auds.length()) {
                                val u = auds.optString(i, "")
                                if (u.startsWith("http")) foundAudios.add(TurboSaverEngine.cleanStreamUrl(u))
                            }
                            val imgs = obj.optJSONArray("images") ?: JSONArray()
                            for (i in 0 until imgs.length()) {
                                val u = imgs.optString(i, "")
                                if (u.startsWith("http")) {
                                    foundImages.add(u)
                                    if (capturedThumb.isBlank()) capturedThumb = u
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }

                    val gotEnough = when {
                        isYouTube -> (foundVideos.isNotEmpty() && foundAudios.isNotEmpty()) ||
                            foundVideos.any { it.contains("itag=18") || it.contains("itag=22") }
                        else -> foundVideos.isNotEmpty()
                    }
                    if (gotEnough) {
                        finishSniff()
                    } else {
                        mainHandler.postDelayed(this, 750)
                    }
                }
            }
        }
        sniffPollRunnable = poll
        mainHandler.postDelayed(poll, 1400)

        if (isInstagram && !forceMainPageFirst && startUrl != baseResult.sourceUrl) {
            val stage2 = Runnable {
                if (finished || token != activeResolveToken || triedSecondStage) return@Runnable
                if (foundVideos.isEmpty()) {
                    triedSecondStage = true
                    statusMessage = "Checking Instagram stream with saved session..."
                    if (isOpen && activeTab == SaverTab.SAVE) renderContent()
                    sniffWebView?.loadUrl(baseResult.sourceUrl)
                }
            }
            sniffStageRunnable = stage2
            mainHandler.postDelayed(stage2, 5500)
        }

        val timeout = Runnable {
            if (!finished && token == activeResolveToken) finishSniff()
        }
        sniffTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, 13000)
    }

    private fun cancelSniffer() {
        sniffPollRunnable?.let { mainHandler.removeCallbacks(it) }
        sniffTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        sniffStageRunnable?.let { mainHandler.removeCallbacks(it) }
        sniffPollRunnable = null
        sniffTimeoutRunnable = null
        sniffStageRunnable = null
        val wv = sniffWebView
        sniffWebView = null
        if (wv != null) {
            try {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                overlayRoot.removeView(wv)
                wv.destroy()
            } catch (_: Exception) {
            }
        }
    }

    private fun hideKeyboard() {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlayRoot.windowToken, 0)
        } catch (_: Exception) {
        }
    }
}
