package com.turbobrowser.app

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * Full-screen dark manager for External App Lock:
 * - Master ON/OFF toggle
 * - Live Permission checklist (clicking opens real Android Settings pages)
 * - Searchable list of installed launchable apps with real icons & lock toggles
 */
class AppLockManagerDialog(
    private val activity: Activity,
    private val store: BrowserStore,
    private val onNeedPatternSetup: () -> Unit,
    private val onPermissionLaunch: () -> Unit
) {
    private data class AppEntry(
        val packageName: String,
        val label: String,
        val icon: Drawable
    )

    private var dialog: Dialog? = null
    private var usageStatusView: TextView? = null
    private var overlayStatusView: TextView? = null
    private var batteryStatusView: TextView? = null
    private var restrictedHelpCard: LinearLayout? = null
    private var masterSwitch: Switch? = null
    private var appsContainer: LinearLayout? = null
    private var countView: TextView? = null
    private var searchQuery: String = ""
    private var allApps: List<AppEntry> = emptyList()

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    fun isShowing(): Boolean = dialog?.isShowing == true

    fun show() {
        val bgColor = ContextCompat.getColor(activity, R.color.tb_background)
        val surfaceColor = ContextCompat.getColor(activity, R.color.tb_surface)
        val borderColor = ContextCompat.getColor(activity, R.color.tb_border)
        val accentColor = ContextCompat.getColor(activity, R.color.tb_accent)
        val textPrimary = ContextCompat.getColor(activity, R.color.tb_text_primary)
        val textSecondary = ContextCompat.getColor(activity, R.color.tb_text_secondary)

        val d = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        dialog = d

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(18), dp(22), dp(18), dp(16))
        }

        // Header
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        val titleStack = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleStack.addView(TextView(activity).apply {
            text = "App Lock (Other Apps)"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        countView = TextView(activity).apply {
            textSize = 12f
            setTextColor(textSecondary)
        }
        titleStack.addView(countView)

        val closeBtn = ImageButton(activity).apply {
            setImageResource(R.drawable.ic_nav_close)
            setColorFilter(textPrimary)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(surfaceColor)
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            contentDescription = "Close"
            setOnClickListener { d.dismiss() }
        }

        header.addView(titleStack)
        header.addView(closeBtn)
        root.addView(header)

        // Scrollable Body
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(24))
        }

        // Master Switch Card
        val masterCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        val masterText = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        masterText.addView(TextView(activity).apply {
            text = "Protect Selected Apps"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        masterText.addView(TextView(activity).apply {
            text = "Uses your same 3×3 TurboBrowser pattern"
            textSize = 11.5f
            setTextColor(textSecondary)
        })

        val toggle = Switch(activity).apply {
            isChecked = store.externalAppLockEnabled
            setOnCheckedChangeListener { _, checked ->
                if (checked && !store.hasAppLockPattern()) {
                    isChecked = false
                    Toast.makeText(activity, "Set a 3×3 pattern first", Toast.LENGTH_SHORT).show()
                    d.dismiss()
                    onNeedPatternSetup()
                    return@setOnCheckedChangeListener
                }
                if (checked && !AppLockPermissions.allRequiredGranted(activity)) {
                    isChecked = false
                    Toast.makeText(
                        activity,
                        "Allow Usage Access & Display Over Apps below first",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnCheckedChangeListener
                }
                store.externalAppLockEnabled = checked
                AppLockService.syncState(activity, store)
                Toast.makeText(
                    activity,
                    if (checked) "App Lock ON for selected apps" else "App Lock paused",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        masterSwitch = toggle
        masterCard.addView(masterText)
        masterCard.addView(toggle)
        body.addView(masterCard)

        // Auto Re-Lock Behavior Card
        val relockCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        relockCard.addView(TextView(activity).apply {
            text = "When to Ask Password Again"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        val relockDesc = TextView(activity).apply {
            textSize = 11f
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
        }
        relockCard.addView(relockDesc)

        val modeRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val modeOptions = listOf(
            BrowserStore.RELOCK_SMART_2S to "2s",
            BrowserStore.RELOCK_SMART_30S to "30s",
            BrowserStore.RELOCK_SMART_2M to "2m",
            BrowserStore.RELOCK_EVERY_SWITCH to "Always",
            BrowserStore.RELOCK_EXIT_ONLY to "Exit"
        )
        val modeChips = mutableListOf<Pair<String, TextView>>()
        fun updateRelockChips() {
            val active = store.externalAppLockRelockMode
            relockDesc.text = when (active) {
                BrowserStore.RELOCK_SMART_2S -> "Locks on close/reopen, or after 2s away"
                BrowserStore.RELOCK_SMART_30S -> "Locks on close/reopen, or after 30s away"
                BrowserStore.RELOCK_SMART_2M -> "Locks on close/reopen, or after 2 min away"
                BrowserStore.RELOCK_EVERY_SWITCH -> "Asks password every time you leave and return"
                else -> "Locks immediately on close or Home relaunch"
            }
            modeChips.forEach { (key, chip) ->
                val selected = key == active
                chip.setTextColor(if (selected) Color.WHITE else textSecondary)
                chip.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(if (selected) accentColor else Color.parseColor("#182132"))
                    setStroke(dp(1), if (selected) accentColor else borderColor)
                }
            }
        }
        modeOptions.forEachIndexed { idx, (key, label) ->
            val chip = TextView(activity).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(2), dp(8), dp(2), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < modeOptions.lastIndex) marginEnd = dp(5)
                }
                setOnClickListener {
                    store.externalAppLockRelockMode = key
                    updateRelockChips()
                    AppLockService.syncState(activity, store)
                }
            }
            modeChips.add(key to chip)
            modeRow.addView(chip)
        }
        updateRelockChips()
        relockCard.addView(modeRow)
        body.addView(relockCard)

        // Permissions Section
        body.addView(TextView(activity).apply {
            text = "Required Phone Permissions (tap to open Settings)"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
                bottomMargin = dp(8)
            }
        })

        val usagePair = buildPermissionCard(
            title = "1. Usage Access",
            subtitle = "Detects when Instagram / WhatsApp opens",
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary
        ) {
            onPermissionLaunch()
            AppLockPermissions.openUsageAccessSettings(activity)
        }
        usageStatusView = usagePair.second
        body.addView(usagePair.first)

        val overlayPair = buildPermissionCard(
            title = "2. Display Over Other Apps",
            subtitle = "Shows 3×3 pattern screen over locked apps",
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary
        ) {
            onPermissionLaunch()
            AppLockPermissions.openOverlaySettings(activity)
        }
        overlayStatusView = overlayPair.second
        body.addView(overlayPair.first)

        val batteryPair = buildPermissionCard(
            title = "3. Battery (Unrestricted)",
            subtitle = "Optional · Stops phone from pausing App Lock",
            surfaceColor = surfaceColor,
            borderColor = borderColor,
            textPrimary = textPrimary,
            textSecondary = textSecondary
        ) {
            onPermissionLaunch()
            AppLockPermissions.openBatterySettings(activity)
        }
        batteryStatusView = batteryPair.second
        body.addView(batteryPair.first)

        // Android 13/14/15 Sideload Restricted Settings 1-Tap Helper Card
        val helpCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#1A3B82F6"))
                setStroke(dp(1), Color.parseColor("#553B82F6"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
            setOnClickListener {
                onPermissionLaunch()
                AppLockPermissions.openAppInfoSettings(activity)
            }
        }
        val helpText = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        helpText.addView(TextView(activity).apply {
            text = "Seeing \"Access denied\"?"
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#93C5FD"))
        })
        helpText.addView(TextView(activity).apply {
            text = "Tap here → App Info → ⋮ (top right) → Allow restricted settings"
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        val helpBtn = TextView(activity).apply {
            text = "App Info →"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(accentColor)
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        helpCard.addView(helpText)
        helpCard.addView(helpBtn)
        restrictedHelpCard = helpCard
        body.addView(helpCard)

        // Installed Apps Header + Search
        body.addView(TextView(activity).apply {
            text = "Select Apps to Lock"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
        })

        val searchBox = EditText(activity).apply {
            hint = "Search installed apps (e.g. Instagram, WhatsApp)"
            setTextColor(textPrimary)
            setHintTextColor(textSecondary)
            textSize = 13.5f
            isSingleLine = true
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { bottomMargin = dp(12) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    searchQuery = s?.toString().orEmpty()
                    renderAppList(surfaceColor, borderColor, accentColor, textPrimary, textSecondary)
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        body.addView(searchBox)

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        appsContainer = container
        body.addView(container)

        scroll.addView(body)
        root.addView(scroll)

        // Bottom Action Row: Re-lock All Apps + Done
        val footerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }

        val lockNowBtn = Button(activity).apply {
            text = "Lock All Now"
            isAllCaps = false
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                marginEnd = dp(10)
            }
            setOnClickListener {
                AppLockService.lockAllNow(activity)
                Toast.makeText(activity, "All selected apps locked again", Toast.LENGTH_SHORT).show()
            }
        }

        val doneBtn = Button(activity).apply {
            text = "Done"
            isAllCaps = false
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(accentColor)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            setOnClickListener {
                AppLockService.syncState(activity, store)
                d.dismiss()
            }
        }
        footerRow.addView(lockNowBtn)
        footerRow.addView(doneBtn)
        root.addView(footerRow)

        d.setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        refreshPermissions()
        loadInstalledAppsAsync {
            renderAppList(surfaceColor, borderColor, accentColor, textPrimary, textSecondary)
        }
        d.show()
    }

    fun refreshPermissions() {
        val usageOk = AppLockPermissions.hasUsageAccess(activity)
        val overlayOk = AppLockPermissions.hasOverlayPermission(activity)
        val batteryOk = AppLockPermissions.isIgnoringBatteryOptimizations(activity)

        applyStatusBadge(usageStatusView, usageOk, required = true)
        applyStatusBadge(overlayStatusView, overlayOk, required = true)
        applyStatusBadge(batteryStatusView, batteryOk, required = false)
        restrictedHelpCard?.visibility = if (usageOk && overlayOk) View.GONE else View.VISIBLE

        masterSwitch?.isChecked = store.externalAppLockEnabled && usageOk && overlayOk && store.hasAppLockPattern()
        updateCountSubtitle()
    }

    private fun applyStatusBadge(view: TextView?, granted: Boolean, required: Boolean) {
        view ?: return
        if (granted) {
            view.text = "Allowed ✓"
            view.setTextColor(Color.parseColor("#34D399"))
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#1F10B981"))
            }
        } else {
            view.text = if (required) "Allow →" else "Open →"
            view.setTextColor(Color.parseColor("#FBBF24"))
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#24F59E0B"))
            }
        }
    }

    private fun buildPermissionCard(
        title: String,
        subtitle: String,
        surfaceColor: Int,
        borderColor: Int,
        textPrimary: Int,
        textSecondary: Int,
        onClick: () -> Unit
    ): Pair<LinearLayout, TextView> {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }
        }

        val info = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        info.addView(TextView(activity).apply {
            text = title
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        info.addView(TextView(activity).apply {
            text = subtitle
            textSize = 11.5f
            setTextColor(textSecondary)
        })

        val badge = TextView(activity).apply {
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        card.addView(info)
        card.addView(badge)
        return Pair(card, badge)
    }

    private fun loadInstalledAppsAsync(onDone: () -> Unit) {
        val container = appsContainer
        container?.removeAllViews()
        container?.addView(TextView(activity).apply {
            text = "Loading installed apps..."
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(activity, R.color.tb_text_secondary))
            setPadding(0, dp(24), 0, dp(24))
        })

        Thread {
            val pm = activity.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val seen = mutableSetOf<String>()
            val items = mutableListOf<AppEntry>()

            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == activity.packageName || !seen.add(pkg)) continue
                val label = try {
                    ri.loadLabel(pm).toString()
                } catch (_: Exception) {
                    pkg
                }
                val icon = try {
                    ri.loadIcon(pm)
                } catch (_: Exception) {
                    ContextCompat.getDrawable(activity, R.drawable.ic_launcher_turbo) ?: continue
                }
                items.add(AppEntry(pkg, label, icon))
            }

            val locked = store.getLockedPackages()
            items.sortWith(compareByDescending<AppEntry> { locked.contains(it.packageName) }.thenBy { it.label.lowercase() })

            activity.runOnUiThread {
                allApps = items
                updateCountSubtitle()
                onDone()
            }
        }.start()
    }

    private fun updateCountSubtitle() {
        val count = store.getLockedPackages().size
        countView?.text = if (count == 0) {
            "No external apps locked yet"
        } else {
            "$count app${if (count == 1) "" else "s"} selected to lock"
        }
    }

    private fun renderAppList(
        surfaceColor: Int,
        borderColor: Int,
        accentColor: Int,
        textPrimary: Int,
        textSecondary: Int
    ) {
        val container = appsContainer ?: return
        container.removeAllViews()

        val q = searchQuery.trim().lowercase()
        val locked = store.getLockedPackages()
        val filtered = if (q.isEmpty()) allApps else allApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }

        if (filtered.isEmpty()) {
            container.addView(TextView(activity).apply {
                text = "No matching apps found."
                textSize = 12.5f
                gravity = Gravity.CENTER
                setTextColor(textSecondary)
                setPadding(0, dp(24), 0, dp(24))
            })
            return
        }

        for (app in filtered) {
            val isLocked = locked.contains(app.packageName)
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14).toFloat()
                    setColor(surfaceColor)
                    setStroke(dp(1), if (isLocked) accentColor else borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }

            val icon = ImageView(activity).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            }

            val info = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(12)
                    marginEnd = dp(8)
                }
            }
            info.addView(TextView(activity).apply {
                text = app.label
                textSize = 14f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(textPrimary)
            })
            info.addView(TextView(activity).apply {
                text = app.packageName
                textSize = 10.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textSecondary)
            })

            val appSwitch = Switch(activity).apply {
                isChecked = isLocked
                setOnCheckedChangeListener { _, checked ->
                    val current = store.getLockedPackages()
                    if (checked) current.add(app.packageName) else current.remove(app.packageName)
                    store.saveLockedPackages(current)
                    row.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(surfaceColor)
                        setStroke(dp(1), if (checked) accentColor else borderColor)
                    }
                    updateCountSubtitle()
                    AppLockService.syncState(activity, store)
                }
            }

            row.setOnClickListener { appSwitch.isChecked = !appSwitch.isChecked }
            row.addView(icon)
            row.addView(info)
            row.addView(appSwitch)
            container.addView(row)
        }
    }
}
