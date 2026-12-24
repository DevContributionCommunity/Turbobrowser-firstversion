package com.turbobrowser.app

import android.app.Activity
import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Full-screen glass Turbo Saver built-in app overlay.
 * Lets users paste links from YouTube, Instagram Reels, X, Pinterest, Facebook,
 * or direct media URLs and download directly to phone Downloads/TurboSaver/.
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

    private var uiBuilt = false
    private var activeTab: SaverTab = SaverTab.SAVE
    private var isResolving = false
    private var currentResult: SaverResolveResult? = null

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

        // Top nav: Save | Downloads (count) + Close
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
        contentContainer.removeAllViews()
        if (activeTab == SaverTab.SAVE) {
            renderSaveTab()
        } else {
            renderDownloadsTab()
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
            text = "Save YouTube, Reels, X, Pinterest, Audio & Images straight to phone"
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
            hint = "Paste link (YouTube, Reel, X, MP4, JPG)..."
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
            val clr = TextView(activity).apply {
                text = "✕"
                textSize = 14f
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(8), dp(4), dp(6), dp(4))
                setOnClickListener {
                    urlInput.setText("")
                    currentResult = null
                    renderContent()
                }
            }
            inputRow.addView(clr)
        }
        inputCard.addView(inputRow)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val pasteBtn = TextView(activity).apply {
            text = "Paste Link"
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
        }

        val fetchBtn = TextView(activity).apply {
            text = if (isResolving) "Fetching..." else "Fetch Media"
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
        }

        btnRow.addView(pasteBtn)
        btnRow.addView(fetchBtn)
        inputCard.addView(btnRow)
        contentContainer.addView(inputCard)

        // Loading Indicator
        if (isResolving) {
            val loadingCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))
                background = glassCardBg()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
            }
            loadingCard.addView(ProgressBar(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(12) }
            })
            loadingCard.addView(TextView(activity).apply {
                text = "Analyzing link & finding best HD quality..."
                textSize = 13f
                setTextColor(Color.WHITE)
            })
            contentContainer.addView(loadingCard)
            return
        }

        // Result Card
        val res = currentResult
        if (res != null) {
            renderResultCard(res)
        } else {
            // Supported platforms info chips
            val infoCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = glassCardBg()
            }
            infoCard.addView(TextView(activity).apply {
                text = "Supported Platforms"
                textSize = 13f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            })
            infoCard.addView(TextView(activity).apply {
                text = "• YouTube Videos, Shorts & Audio (M4A)\n• Instagram Reels & Cover Photos\n• X / Twitter, Facebook, Pinterest & Reddit\n• Direct MP4, MP3, M4A, JPG, PNG & PDF links\n\nAll files save directly to Downloads/TurboSaver/"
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
        meta.addView(TextView(activity).apply {
            text = res.platform.uppercase()
            textSize = 10f
            setTextColor(accentColor)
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

        res.options.forEach { opt ->
            val dlBtn = TextView(activity).apply {
                text = "⬇  ${opt.label}"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(if (opt.isAudio) Color.parseColor("#8B5CF6") else accentColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    val savedName = TurboSaverEngine.enqueueDownload(activity, res.title, res.platform, opt)
                    if (savedName != null) {
                        store.addSavedDownload(
                            SavedDownloadItem(
                                id = "dl_${System.currentTimeMillis()}",
                                title = res.title,
                                platform = res.platform,
                                fileName = savedName,
                                sourceUrl = res.sourceUrl,
                                sizeLabel = opt.extension.uppercase(),
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        updateTabsUi()
                        Toast.makeText(activity, "Downloading to Downloads/TurboSaver/$savedName", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(activity, "Download failed — check storage/network permission", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            card.addView(dlBtn)
        }

        if (!res.fallbackMessage.isNullOrBlank()) {
            card.addView(TextView(activity).apply {
                text = res.fallbackMessage
                textSize = 12f
                setTextColor(Color.parseColor("#FDE68A"))
                setPadding(dp(4), dp(4), dp(4), dp(8))
            })
        }

        if (res.sourceUrl.startsWith("http")) {
            card.addView(TextView(activity).apply {
                text = "Open in TurboBrowser"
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
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
                setOnClickListener {
                    closeOverlay()
                    onOpenInBrowser(res.sourceUrl)
                }
            })
        }

        contentContainer.addView(card)
    }

    private fun renderDownloadsTab() {
        val list = store.getSavedDownloads()
        val openFolderBtn = TextView(activity).apply {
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
        }
        contentContainer.addView(openFolderBtn)

        if (list.isEmpty()) {
            contentContainer.addView(TextView(activity).apply {
                text = "No saved files yet.\nPaste a link in the Save tab to download HD video, audio, or images."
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
        isResolving = true
        currentResult = null
        renderContent()
        TurboSaverEngine.resolveLink(clean) { result ->
            isResolving = false
            currentResult = result
            if (isOpen && activeTab == SaverTab.SAVE) {
                renderContent()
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
