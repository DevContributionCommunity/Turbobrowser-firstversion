package com.turbobrowser.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Monitors user-selected external apps (e.g. Instagram, WhatsApp) in foreground
 * and displays TurboBrowser's 3x3 Pattern Lock overlay when opened.
 */
class AppLockService : Service() {

    private lateinit var store: BrowserStore
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var overlayView: FrameLayout? = null
    private var overlayPackage: String? = null
    private var lastObservedPackage: String? = null
    private val unlockedPackages = mutableSetOf<String>()

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                unlockedPackages.clear()
                hideOverlay()
            }
        }
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = BrowserStore(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Exception) {
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        handler.removeCallbacks(pollRunnable)
        handler.post(pollRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        hideOverlay()
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkForegroundApp() {
        if (!store.externalAppLockEnabled || !store.hasAppLockPattern()) {
            stopSelf()
            return
        }
        if (!AppLockPermissions.hasUsageAccess(this) || !AppLockPermissions.hasOverlayPermission(this)) {
            hideOverlay()
            return
        }

        val locked = store.getLockedPackages()
        if (locked.isEmpty()) {
            hideOverlay()
            return
        }

        val fgPkg = queryForegroundPackage() ?: return
        if (fgPkg == packageName || isTransientSystemPackage(fgPkg)) {
            return
        }

        val previous = lastObservedPackage
        if (previous != null && previous != fgPkg) {
            // Re-arm lock when user leaves a previously unlocked app
            unlockedPackages.remove(previous)
        }
        lastObservedPackage = fgPkg

        if (locked.contains(fgPkg)) {
            if (!unlockedPackages.contains(fgPkg)) {
                if (overlayPackage != fgPkg) {
                    showOverlayFor(fgPkg)
                }
            }
        } else if (overlayView != null) {
            hideOverlay()
        }
    }

    private fun isTransientSystemPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "android" ||
            lower == "com.android.systemui" ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("latin")
    }

    private fun queryForegroundPackage(): String? {
        return try {
            val usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val begin = end - 3500L
            val events = usm.queryEvents(begin, end)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            var latestTime = 0L

            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isForeground = event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                if (isForeground && event.timeStamp >= latestTime && !event.packageName.isNullOrBlank()) {
                    latestTime = event.timeStamp
                    latestPkg = event.packageName
                }
            }
            if (latestPkg != null) return latestPkg

            // Fallback: keep current known foreground app rather than misreporting
            lastObservedPackage
        } catch (_: Exception) {
            null
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showOverlayFor(targetPkg: String) {
        hideOverlay()
        if (!AppLockPermissions.hasOverlayPermission(this)) return

        val pm = packageManager
        val appLabel = try {
            val info = pm.getApplicationInfo(targetPkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            targetPkg
        }
        val appIcon = try {
            pm.getApplicationIcon(targetPkg)
        } catch (_: Exception) {
            null
        }

        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    sendUserHome()
                    hideOverlay()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#0B0F17"))
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(72), dp(28), dp(42))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val iconView = ImageView(this).apply {
            if (appIcon != null) setImageDrawable(appIcon) else setImageResource(R.drawable.ic_launcher_turbo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
        }

        val titleView = TextView(this).apply {
            text = "$appLabel Locked"
            textSize = 22f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#F1F5F9"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }

        val subtitleView = TextView(this).apply {
            text = "Draw your ${getString(R.string.app_name)} 3×3 pattern"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val patternView = PatternLockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(292), dp(292))
        }

        patternView.onPatternComplete = { pattern ->
            if (store.verifyAppLockPattern(pattern)) {
                unlockedPackages.add(targetPkg)
                patternView.showSuccess(160L)
                handler.postDelayed({ hideOverlay() }, 160L)
            } else {
                subtitleView.text = "Wrong pattern — try again"
                subtitleView.setTextColor(Color.parseColor("#F87171"))
                patternView.showError()
            }
        }

        val homeBtn = Button(this).apply {
            text = "Go Home"
            isAllCaps = false
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
            setPadding(dp(24), dp(0), dp(24), dp(0))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(42)
            )
            setOnClickListener {
                sendUserHome()
                hideOverlay()
            }
        }

        content.addView(iconView)
        content.addView(titleView)
        content.addView(subtitleView)
        content.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
        content.addView(patternView)
        content.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) })
        content.addView(homeBtn)
        root.addView(content)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager.addView(root, params)
            root.requestFocus()
            overlayView = root
            overlayPackage = targetPkg
        } catch (_: Exception) {
            overlayView = null
            overlayPackage = null
        }
    }

    private fun hideOverlay() {
        val view = overlayView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        overlayPackage = null
    }

    private fun sendUserHome() {
        try {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(home)
        } catch (_: Exception) {
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Lock Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps pattern lock active on selected apps"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AppLockService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_turbo)
            .setContentTitle("${getString(R.string.app_name)} App Lock")
            .setContentText("Protecting your selected apps")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pause", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "turbobrowser_applock"
        private const val NOTIFICATION_ID = 2042
        private const val POLL_INTERVAL_MS = 450L
        private const val ACTION_STOP = "com.turbobrowser.app.ACTION_STOP_APPLOCK"

        fun start(context: Context) {
            try {
                val intent = Intent(context, AppLockService::class.java)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, AppLockService::class.java))
            } catch (_: Exception) {
            }
        }

        fun syncState(context: Context, store: BrowserStore) {
            val shouldRun = store.externalAppLockEnabled &&
                store.hasAppLockPattern() &&
                store.getLockedPackages().isNotEmpty() &&
                AppLockPermissions.allRequiredGranted(context)
            if (shouldRun) {
                start(context)
            } else {
                stop(context)
            }
        }
    }
}
