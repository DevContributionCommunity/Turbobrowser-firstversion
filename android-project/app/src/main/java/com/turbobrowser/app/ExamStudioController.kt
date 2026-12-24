package com.turbobrowser.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * Full-screen glass Exam Studio built-in app for Indian Government Exam forms.
 * - Photo tab: upload any image, set exact KB/MB + JPG/JPEG/PNG/WEBP + optional W×H px & Name/DOP strip.
 * - Sign tab: draw smooth live signature OR upload paper photo & auto-whiten background, exact KB/MB & format.
 * - Presets tab: 1-tap specs for SSC, UPSC, Railway RRB, IBPS/SBI, NEET/JEE, Police, PAN & Certificates.
 * 100% offline inside TurboBrowser — saves straight to Pictures/TurboExamStudio/.
 */
class ExamStudioController(
    private val activity: Activity,
    private val store: BrowserStore,
    private val overlayRoot: FrameLayout,
    private val hasWallpaperProvider: () -> Boolean,
    private val onPickImage: (purpose: String) -> Unit,
    private val onVisibilityChanged: () -> Unit
) {

    enum class ExamTab { PHOTO, SIGN, PRESETS }

    var isOpen: Boolean = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val accentColor = Color.parseColor("#10B981")

    private var uiBuilt = false
    private var activeTab: ExamTab = ExamTab.PHOTO

    // Shared settings state
    private var selectedFormat: ExamImageFormat = ExamImageFormat.JPG
    private var targetSizeValue: String = "50"
    private var targetUnitIsMb: Boolean = false
    private var targetWidthText: String = "200"
    private var targetHeightText: String = "230"
    private var stampNameText: String = ""
    private var stampDateText: String = ""
    private var activePresetTip: String = "Pick any photo or choose a govt exam preset"

    // Photo state
    private var sourcePhotoBitmap: Bitmap? = null
    private var sourcePhotoBytes: Long = 0L
    private var lastPhotoOutput: CompressedOutput? = null

    // Signature state
    private var signModeDraw: Boolean = true
    private var signInkColor: Int = Color.BLACK
    private var signStrokeWidth: Float = 8f
    private var signPadView: SignaturePadView? = null
    private var sourceSignPhoto: Bitmap? = null
    private var autoWhitenSign: Boolean = true
    private var signFormat: ExamImageFormat = ExamImageFormat.JPG
    private var signTargetKb: String = "20"
    private var signWidthText: String = "140"
    private var signHeightText: String = "60"
    private var lastSignOutput: CompressedOutput? = null

    // Views
    private lateinit var tabPhotoBtn: LinearLayout
    private lateinit var tabSignBtn: LinearLayout
    private lateinit var tabPresetsBtn: LinearLayout
    private lateinit var tabPhotoText: TextView
    private lateinit var tabSignText: TextView
    private lateinit var tabPresetsText: TextView
    private lateinit var contentContainer: LinearLayout

    // Live input refs (read before switching/generating)
    private var photoSizeInput: EditText? = null
    private var photoWInput: EditText? = null
    private var photoHInput: EditText? = null
    private var photoNameInput: EditText? = null
    private var photoDateInput: EditText? = null
    private var signSizeInput: EditText? = null
    private var signWInput: EditText? = null
    private var signHInput: EditText? = null

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    fun openOverlay(initialTab: ExamTab? = null) {
        ensureUiBuilt()
        if (initialTab != null) activeTab = initialTab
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
        captureInputs()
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

    fun onImagePicked(uri: Uri, purpose: String) {
        executor.execute {
            try {
                val rawBytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@execute
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                var sample = 1
                val maxDim = 2200
                while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return@execute

                mainHandler.post {
                    if (purpose == PURPOSE_SIGN) {
                        sourceSignPhoto = bmp
                        signModeDraw = false
                        lastSignOutput = null
                        activeTab = ExamTab.SIGN
                    } else {
                        sourcePhotoBitmap = bmp
                        sourcePhotoBytes = rawBytes.size.toLong()
                        lastPhotoOutput = null
                        activeTab = ExamTab.PHOTO
                    }
                    if (isOpen) {
                        updateTabsUi()
                        renderContent()
                    }
                    Toast.makeText(activity, "Image loaded (${bmp.width}×${bmp.height}px)", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                mainHandler.post {
                    Toast.makeText(activity, "Could not read selected image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun applyGlassTheme() {
        overlayRoot.setBackgroundColor(
            if (hasWallpaperProvider()) Color.parseColor("#42050912") else Color.parseColor("#F5070A10")
        )
    }

    private fun glassCardBg(strokeColor: Int = Color.parseColor("#38FFFFFF")): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(if (hasWallpaperProvider()) Color.parseColor("#700E1523") else Color.parseColor("#EB111827"))
            setStroke(dp(1), strokeColor)
        }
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

        // Top nav: Photo | Sign | Presets + Close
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

        val photoPair = buildTab(R.drawable.ic_exam_photo, "Photo") {
            captureInputs()
            activeTab = ExamTab.PHOTO
            updateTabsUi()
            renderContent()
        }
        tabPhotoBtn = photoPair.first
        tabPhotoText = photoPair.second

        val signPair = buildTab(R.drawable.ic_exam_pen, "Sign") {
            captureInputs()
            activeTab = ExamTab.SIGN
            updateTabsUi()
            renderContent()
        }
        tabSignBtn = signPair.first
        tabSignText = signPair.second

        val presetPair = buildTab(R.drawable.ic_exam_doc, "Presets") {
            captureInputs()
            hideKeyboard()
            activeTab = ExamTab.PRESETS
            updateTabsUi()
            renderContent()
        }
        tabPresetsBtn = presetPair.first
        tabPresetsText = presetPair.second

        tabsPill.addView(tabPhotoBtn)
        tabsPill.addView(tabSignBtn)
        tabsPill.addView(tabPresetsBtn)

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
            setPadding(0, dp(2), 0, dp(26))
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
            layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(5) }
        }
        val txt = TextView(activity).apply {
            text = label
            textSize = 12f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        }
        tab.addView(icon)
        tab.addView(txt)
        return tab to txt
    }

    private fun updateTabsUi() {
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
        style(tabPhotoBtn, tabPhotoText, activeTab == ExamTab.PHOTO)
        style(tabSignBtn, tabSignText, activeTab == ExamTab.SIGN)
        style(tabPresetsBtn, tabPresetsText, activeTab == ExamTab.PRESETS)
    }

    private fun captureInputs() {
        photoSizeInput?.let { targetSizeValue = it.text.toString().trim() }
        photoWInput?.let { targetWidthText = it.text.toString().trim() }
        photoHInput?.let { targetHeightText = it.text.toString().trim() }
        photoNameInput?.let { stampNameText = it.text.toString() }
        photoDateInput?.let { stampDateText = it.text.toString() }
        signSizeInput?.let { signTargetKb = it.text.toString().trim() }
        signWInput?.let { signWidthText = it.text.toString().trim() }
        signHInput?.let { signHeightText = it.text.toString().trim() }
    }

    private fun renderContent() {
        contentContainer.removeAllViews()
        when (activeTab) {
            ExamTab.PHOTO -> renderPhotoTab()
            ExamTab.SIGN -> renderSignTab()
            ExamTab.PRESETS -> renderPresetsTab()
        }
    }

    private fun renderPhotoTab() {
        // Upload / Preview card
        val previewCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = glassCardBg(Color.parseColor("#5510B981"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        val src = sourcePhotoBitmap
        if (src != null) {
            val out = lastPhotoOutput
            val img = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                if (out != null) {
                    val bmp = BitmapFactory.decodeByteArray(out.bytes, 0, out.bytes.size)
                    setImageBitmap(bmp)
                } else {
                    setImageBitmap(src)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(12).toFloat()
                    setColor(Color.parseColor("#FFFFFF"))
                }
                setPadding(dp(4), dp(4), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(190)
                ).apply { bottomMargin = dp(10) }
            }
            previewCard.addView(img)
            val statText = if (out != null) {
                "Original: ${ExamStudioEngine.formatBytes(sourcePhotoBytes)} (${src.width}×${src.height})\nFinal: ${ExamStudioEngine.formatBytes(out.bytes.size.toLong())} · ${out.width}×${out.height}px · ${out.format.label}"
            } else {
                "Loaded: ${ExamStudioEngine.formatBytes(sourcePhotoBytes)} · ${src.width}×${src.height}px"
            }
            previewCard.addView(TextView(activity).apply {
                text = statText
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (out != null) Color.parseColor("#6EE7B7") else Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            })
        } else {
            previewCard.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_exam_studio)
                layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply { bottomMargin = dp(8) }
            })
            previewCard.addView(TextView(activity).apply {
                text = "Govt Exam Photo & Doc Compressor"
                textSize = 15.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })
            previewCard.addView(TextView(activity).apply {
                text = activePresetTip
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4); bottomMargin = dp(12) }
            })
        }

        previewCard.addView(buildActionButton(if (src != null) "Change Photo / Document" else "Pick Photo from Gallery", Color.parseColor("#33FFFFFF"), true) {
            captureInputs()
            onPickImage(PURPOSE_PHOTO)
        })
        contentContainer.addView(previewCard)

        // Format + Target KB/MB Card
        val configCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = glassCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        configCard.addView(sectionLabel("Output Format"))
        configCard.addView(buildFormatStrip(selectedFormat) { fmt ->
            captureInputs()
            selectedFormat = fmt
            lastPhotoOutput = null
            renderContent()
        })

        configCard.addView(sectionLabel("Target Max File Size (KB / MB)"))
        val sizeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        photoSizeInput = buildStyledEditText(targetSizeValue, "e.g. 50", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) }
        }
        val kbPill = buildToggleChip("KB", !targetUnitIsMb) {
            captureInputs()
            targetUnitIsMb = false
            lastPhotoOutput = null
            renderContent()
        }
        val mbPill = buildToggleChip("MB", targetUnitIsMb) {
            captureInputs()
            targetUnitIsMb = true
            lastPhotoOutput = null
            renderContent()
        }
        sizeRow.addView(photoSizeInput)
        sizeRow.addView(kbPill)
        sizeRow.addView(mbPill)
        configCard.addView(sizeRow)

        // Quick KB / MB chips
        val quickSizes = listOf("20 KB", "50 KB", "100 KB", "200 KB", "500 KB", "1 MB", "2 MB")
        configCard.addView(buildChipScroll(quickSizes) { label ->
            captureInputs()
            if (label.endsWith("MB")) {
                targetUnitIsMb = true
                targetSizeValue = label.removeSuffix("MB").trim()
            } else {
                targetUnitIsMb = false
                targetSizeValue = label.removeSuffix("KB").trim()
            }
            lastPhotoOutput = null
            renderContent()
        })

        configCard.addView(sectionLabel("Dimensions px (optional · leave blank for original ratio)"))
        val dimRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        photoWInput = buildStyledEditText(targetWidthText, "Width (200)", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) }
        }
        photoHInput = buildStyledEditText(targetHeightText, "Height (230)", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        }
        dimRow.addView(photoWInput)
        dimRow.addView(photoHInput)
        configCard.addView(dimRow)

        configCard.addView(sectionLabel("Optional Name + Date of Photo Strip (SSC / RRB / Police)"))
        val stampRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        photoNameInput = buildStyledEditText(stampNameText, "Full Name", numeric = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) }
        }
        photoDateInput = buildStyledEditText(stampDateText, "DD-MM-YYYY", numeric = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        }
        stampRow.addView(photoNameInput)
        stampRow.addView(photoDateInput)
        configCard.addView(stampRow)
        contentContainer.addView(configCard)

        // Compress + Save Actions
        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val previewBtn = buildActionButton("Compress & Preview", Color.parseColor("#0EA5E9"), false) {
            processPhoto(saveAfter = false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val saveBtn = buildActionButton("Save to Gallery", accentColor, false) {
            processPhoto(saveAfter = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnRow.addView(previewBtn)
        btnRow.addView(saveBtn)
        contentContainer.addView(btnRow)
    }

    private fun renderSignTab() {
        // Mode switcher: Draw Live | Upload Paper Photo
        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val drawChip = buildActionButton("Draw Signature", if (signModeDraw) accentColor else Color.parseColor("#33FFFFFF"), !signModeDraw) {
            captureInputs()
            signModeDraw = true
            renderContent()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val uploadChip = buildActionButton("Upload Paper Photo", if (!signModeDraw) accentColor else Color.parseColor("#33FFFFFF"), signModeDraw) {
            captureInputs()
            signModeDraw = false
            renderContent()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        modeRow.addView(drawChip)
        modeRow.addView(uploadChip)
        contentContainer.addView(modeRow)

        val padCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = glassCardBg(Color.parseColor("#5510B981"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

        if (signModeDraw) {
            val padWrap = FrameLayout(activity).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.WHITE)
                    setStroke(dp(2), Color.parseColor("#CBD5E1"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(200)
                ).apply { bottomMargin = dp(10) }
            }
            val pad = signPadView ?: SignaturePadView(activity)
            pad.inkColor = signInkColor
            pad.strokeWidthPx = signStrokeWidth
            (pad.parent as? FrameLayout)?.removeView(pad)
            padWrap.addView(pad, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            signPadView = pad
            padCard.addView(padWrap)

            // Ink + Stroke + Undo/Clear
            val toolsRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val inks = listOf("Black" to Color.BLACK, "Blue" to Color.parseColor("#1D4ED8"), "Navy" to Color.parseColor("#0F172A"))
            inks.forEach { (label, col) ->
                val selected = signInkColor == col
                toolsRow.addView(TextView(activity).apply {
                    text = label
                    textSize = 11.5f
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(999).toFloat()
                        setColor(if (selected) accentColor else Color.parseColor("#33FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        signInkColor = col
                        signPadView?.inkColor = col
                        renderContent()
                    }
                })
            }
            toolsRow.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
            toolsRow.addView(TextView(activity).apply {
                text = "Undo"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#44FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
                setOnClickListener { signPadView?.undo() }
            })
            toolsRow.addView(TextView(activity).apply {
                text = "Clear"
                textSize = 11.5f
                setTextColor(Color.parseColor("#FCA5A5"))
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#33EF4444"))
                }
                setOnClickListener {
                    signPadView?.clear()
                    lastSignOutput = null
                }
            })
            padCard.addView(toolsRow)
        } else {
            val sp = sourceSignPhoto
            if (sp != null) {
                val preview = ImageView(activity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageBitmap(if (autoWhitenSign) ExamStudioEngine.enhanceSignatureToWhiteBg(sp, signInkColor) else sp)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(12).toFloat()
                        setColor(Color.WHITE)
                    }
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(150)
                    ).apply { bottomMargin = dp(10) }
                }
                padCard.addView(preview)
            } else {
                padCard.addView(TextView(activity).apply {
                    text = "Sign on plain white paper, take a photo & upload here.\nAuto-Clean turns grey shadows pure white!"
                    textSize = 12.5f
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setPadding(dp(12), dp(22), dp(12), dp(18))
                })
            }

            val uploadRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            uploadRow.addView(buildActionButton(if (sp != null) "Change Photo" else "Pick Signature Photo", Color.parseColor("#33FFFFFF"), true) {
                captureInputs()
                onPickImage(PURPOSE_SIGN)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            })
            uploadRow.addView(buildActionButton(if (autoWhitenSign) "White BG: ON" else "White BG: OFF", if (autoWhitenSign) accentColor else Color.parseColor("#33FFFFFF"), !autoWhitenSign) {
                autoWhitenSign = !autoWhitenSign
                lastSignOutput = null
                renderContent()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            padCard.addView(uploadRow)
        }
        contentContainer.addView(padCard)

        // Sign Export Settings Card
        val cfg = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = glassCardBg()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        cfg.addView(sectionLabel("Signature Format"))
        cfg.addView(buildFormatStrip(signFormat) { fmt ->
            captureInputs()
            signFormat = fmt
            renderContent()
        })

        cfg.addView(sectionLabel("Max Size (KB) & Dimensions (px)"))
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        signSizeInput = buildStyledEditText(signTargetKb, "KB (20)", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) }
        }
        signWInput = buildStyledEditText(signWidthText, "W (140)", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) }
        }
        signHInput = buildStyledEditText(signHeightText, "H (60)", numeric = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        }
        row.addView(signSizeInput)
        row.addView(signWInput)
        row.addView(signHInput)
        cfg.addView(row)

        val quickSign = listOf("10 KB · 140×60", "20 KB · 140×60", "30 KB · 200×80", "50 KB · 350×150")
        cfg.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            addView(buildChipScroll(quickSign) { pick ->
                captureInputs()
                when {
                    pick.startsWith("10") -> { signTargetKb = "10"; signWidthText = "140"; signHeightText = "60" }
                    pick.startsWith("20") -> { signTargetKb = "20"; signWidthText = "140"; signHeightText = "60" }
                    pick.startsWith("30") -> { signTargetKb = "30"; signWidthText = "200"; signHeightText = "80" }
                    else -> { signTargetKb = "50"; signWidthText = "350"; signHeightText = "150" }
                }
                renderContent()
            })
        })
        contentContainer.addView(cfg)

        lastSignOutput?.let { out ->
            contentContainer.addView(TextView(activity).apply {
                text = "Last Saved: ${out.savedFileName ?: "signature"} · ${ExamStudioEngine.formatBytes(out.bytes.size.toLong())} · ${out.width}×${out.height}px ${out.format.label}"
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#6EE7B7"))
                setPadding(dp(8), 0, dp(8), dp(10))
            })
        }

        contentContainer.addView(buildActionButton("Save Signature to Gallery", accentColor, false) {
            processSignature()
        })
    }

    private fun renderPresetsTab() {
        contentContainer.addView(TextView(activity).apply {
            text = "Tap any Indian Govt Exam preset to auto-fill exact size, KB & format"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(4), 0, dp(4), dp(10))
        })

        ExamStudioEngine.presets.forEach { preset ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(12), dp(12))
                background = glassCardBg()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                isClickable = true
                isFocusable = true
                setOnClickListener { applyPreset(preset) }
            }

            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(activity).apply {
                text = preset.title
                textSize = 14f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })
            val dimLabel = if (preset.widthPx > 0) "${preset.widthPx}×${preset.heightPx}px" else "Original Ratio"
            info.addView(TextView(activity).apply {
                text = "$dimLabel · ${preset.minKb}–${preset.maxKb} KB · ${preset.format.label}\n${preset.tip}"
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2) }
            })

            val badgeColor = when (preset.category) {
                "Sign" -> Color.parseColor("#38BDF8")
                "Doc" -> Color.parseColor("#F59E0B")
                else -> accentColor
            }
            val badge = TextView(activity).apply {
                text = preset.category.uppercase()
                textSize = 10f
                setTextColor(badgeColor)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.argb(38, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor)))
                    setStroke(dp(1), badgeColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            }

            card.addView(info)
            card.addView(badge)
            contentContainer.addView(card)
        }
    }

    private fun applyPreset(preset: ExamPreset) {
        if (preset.category == "Sign") {
            signFormat = preset.format
            signTargetKb = preset.maxKb.toString()
            signWidthText = preset.widthPx.toString()
            signHeightText = preset.heightPx.toString()
            activeTab = ExamTab.SIGN
        } else {
            selectedFormat = preset.format
            targetUnitIsMb = false
            targetSizeValue = preset.maxKb.toString()
            targetWidthText = if (preset.widthPx > 0) preset.widthPx.toString() else ""
            targetHeightText = if (preset.heightPx > 0) preset.heightPx.toString() else ""
            activePresetTip = "${preset.title} (${preset.minKb}–${preset.maxKb} KB · ${preset.format.label})"
            lastPhotoOutput = null
            activeTab = ExamTab.PHOTO
        }
        updateTabsUi()
        renderContent()
        Toast.makeText(activity, "${preset.title} preset applied", Toast.LENGTH_SHORT).show()
    }

    private fun processPhoto(saveAfter: Boolean) {
        captureInputs()
        val src = sourcePhotoBitmap
        if (src == null) {
            Toast.makeText(activity, "Pick a photo from Gallery first", Toast.LENGTH_SHORT).show()
            return
        }
        hideKeyboard()
        val sizeVal = targetSizeValue.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 50.0
        val targetBytes = if (targetUnitIsMb) {
            (sizeVal * 1024.0 * 1024.0).toLong()
        } else {
            (sizeVal * 1024.0).toLong()
        }
        val reqW = targetWidthText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val reqH = targetHeightText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val fmt = selectedFormat
        val nameTxt = stampNameText
        val dateTxt = stampDateText

        executor.execute {
            val stamped = if (nameTxt.isNotBlank() || dateTxt.isNotBlank()) {
                ExamStudioEngine.addNameAndDateStrip(src, nameTxt, dateTxt)
            } else src

            val result = ExamStudioEngine.compressToTargetBytes(
                input = stamped,
                targetBytes = targetBytes,
                format = fmt,
                exactW = reqW,
                exactH = reqH,
                cropCenterForPhoto = reqW > 0 && reqH > 0
            )
            val savedName = if (saveAfter) {
                ExamStudioEngine.saveToGallery(activity, "ExamPhoto", result)
            } else null

            if (savedName != null) {
                store.addSavedExamFile(
                    SavedDownloadItem(
                        id = "ex_${System.currentTimeMillis()}",
                        title = "Exam Photo (${result.width}×${result.height})",
                        platform = fmt.label,
                        fileName = savedName,
                        sourceUrl = "",
                        sizeLabel = ExamStudioEngine.formatBytes(result.bytes.size.toLong()),
                        timestamp = System.currentTimeMillis()
                    )
                )
            }

            mainHandler.post {
                lastPhotoOutput = result.copy(savedFileName = savedName)
                if (isOpen && activeTab == ExamTab.PHOTO) renderContent()
                val msg = if (saveAfter && savedName != null) {
                    "Saved to Gallery: $savedName (${ExamStudioEngine.formatBytes(result.bytes.size.toLong())})"
                } else if (saveAfter) {
                    "Could not save file — check permissions"
                } else {
                    "Ready: ${ExamStudioEngine.formatBytes(result.bytes.size.toLong())} · ${result.width}×${result.height}px"
                }
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun processSignature() {
        captureInputs()
        val rawBmp = if (signModeDraw) {
            signPadView?.exportTrimmedBitmap()
        } else {
            sourceSignPhoto?.let { if (autoWhitenSign) ExamStudioEngine.enhanceSignatureToWhiteBg(it, signInkColor) else it }
        }
        if (rawBmp == null) {
            Toast.makeText(
                activity,
                if (signModeDraw) "Draw your signature first" else "Pick a signature photo first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        hideKeyboard()
        val kb = signTargetKb.toDoubleOrNull()?.coerceAtLeast(4.0) ?: 20.0
        val reqW = signWidthText.toIntOrNull()?.coerceAtLeast(0) ?: 140
        val reqH = signHeightText.toIntOrNull()?.coerceAtLeast(0) ?: 60
        val fmt = signFormat

        executor.execute {
            val result = ExamStudioEngine.compressToTargetBytes(
                input = rawBmp,
                targetBytes = (kb * 1024.0).toLong(),
                format = fmt,
                exactW = reqW,
                exactH = reqH,
                cropCenterForPhoto = false
            )
            val savedName = ExamStudioEngine.saveToGallery(activity, "ExamSign", result)
            if (savedName != null) {
                store.addSavedExamFile(
                    SavedDownloadItem(
                        id = "sig_${System.currentTimeMillis()}",
                        title = "Signature (${result.width}×${result.height})",
                        platform = fmt.label,
                        fileName = savedName,
                        sourceUrl = "",
                        sizeLabel = ExamStudioEngine.formatBytes(result.bytes.size.toLong()),
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
            mainHandler.post {
                lastSignOutput = result.copy(savedFileName = savedName)
                if (isOpen && activeTab == ExamTab.SIGN) renderContent()
                val msg = if (savedName != null) {
                    "Signature saved: $savedName (${ExamStudioEngine.formatBytes(result.bytes.size.toLong())})"
                } else {
                    "Failed to save signature"
                }
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun sectionLabel(text: String): TextView = TextView(activity).apply {
        this.text = text
        textSize = 11.5f
        setTextColor(Color.parseColor("#CBD5E1"))
        setTypeface(typeface, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(4); bottomMargin = dp(6) }
    }

    private fun buildFormatStrip(selected: ExamImageFormat, onSelect: (ExamImageFormat) -> Unit): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            ExamImageFormat.values().forEachIndexed { idx, fmt ->
                val isSel = fmt == selected
                addView(TextView(activity).apply {
                    text = fmt.label
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(10).toFloat()
                        setColor(if (isSel) accentColor else Color.parseColor("#33FFFFFF"))
                        setStroke(dp(1), if (isSel) accentColor else Color.parseColor("#33FFFFFF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < ExamImageFormat.values().lastIndex) marginEnd = dp(6)
                    }
                    setOnClickListener { onSelect(fmt) }
                })
            }
        }
    }

    private fun buildToggleChip(label: String, selected: Boolean, onClick: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(if (selected) accentColor else Color.parseColor("#33FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(44)
            ).apply { marginEnd = dp(6) }
            setOnClickListener { onClick() }
        }

    private fun buildChipScroll(items: List<String>, onClick: (String) -> Unit): HorizontalScrollView {
        val scroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEach { label ->
            row.addView(TextView(activity).apply {
                text = label
                textSize = 11.5f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.parseColor("#441E293B"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(7) }
                setOnClickListener { onClick(label) }
            })
        }
        scroll.addView(row)
        return scroll
    }

    private fun buildStyledEditText(value: String, hintText: String, numeric: Boolean): EditText =
        EditText(activity).apply {
            setText(value)
            hint = hintText
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.WHITE)
            textSize = 13f
            isSingleLine = true
            if (numeric) {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(11).toFloat()
                setColor(Color.parseColor("#55070B14"))
                setStroke(dp(1), Color.parseColor("#33FFFFFF"))
            }
        }

    private fun buildActionButton(label: String, bgColor: Int, bordered: Boolean, onClick: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(bgColor)
                if (bordered) setStroke(dp(1), Color.parseColor("#44FFFFFF"))
            }
            setOnClickListener { onClick() }
        }

    private fun hideKeyboard() {
        try {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlayRoot.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val PURPOSE_PHOTO = "photo"
        const val PURPOSE_SIGN = "sign"
    }
}
