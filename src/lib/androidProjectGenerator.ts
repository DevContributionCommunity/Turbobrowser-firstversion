import JSZip from 'jszip';
import type { BrowserConfig, GeneratedFile, QuickSite } from '../types/browser';
import { sanitizePackageId, SEARCH_ENGINES } from './browserUtils';

function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function escapeKotlinString(value: string): string {
  return value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
}

export function generateAndroidProjectFiles(
  config: BrowserConfig,
  sites: QuickSite[]
): GeneratedFile[] {
  const appName = config.appName.trim() || 'TurboBrowser';
  const pkg = sanitizePackageId(config.packageId);
  const pkgPath = pkg.replace(/\./g, '/');
  const accent = /^#[0-9A-Fa-f]{6}$/.test(config.accentColor) ? config.accentColor : '#3B82F6';
  const searchEngineBase = SEARCH_ENGINES[config.searchEngine].baseUrl;

  const sitesKotlinBlock = sites
    .map(
      (s, i) =>
        `                QuickSite("${i + 1}", "${escapeKotlinString(s.name)}", "${escapeKotlinString(s.url)}")`
    )
    .join(',\n');

  const workflowYaml = `name: Build ${appName} APK

on:
  push:
    branches: [ "main", "master" ]
  workflow_dispatch:

jobs:
  build-apk:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Setup Gradle 8.7
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'

      - name: Build Debug APK
        working-directory: android-project
        run: gradle assembleDebug --no-daemon

      - name: Upload ${appName} APK
        uses: actions/upload-artifact@v4
        with:
          name: ${appName.replace(/[^a-zA-Z0-9_-]/g, '') || 'TurboBrowser'}-debug-apk
          path: android-project/app/build/outputs/apk/debug/app-debug.apk
          retention-days: 30
`;

  const settingsGradle = `pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "${escapeKotlinString(appName)}"
include(":app")
`;

  const rootGradle = `plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
`;

  const gradleProperties = `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
`;

  const appGradle = `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "${pkg}"
    compileSdk = 34

    defaultConfig {
        applicationId = "${pkg}"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.webkit:webkit:1.11.0")
}
`;

  const manifestXml = `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
        android:allowBackup="true"
        android:icon="@drawable/ic_launcher_turbo"
        android:roundIcon="@drawable/ic_launcher_turbo"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.TurboBrowser"
        android:usesCleartextTraffic="true"
        android:hardwareAccelerated="true">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|screenLayout"
            android:windowSoftInputMode="adjustResize"
            android:launchMode="singleTask">

            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="http" />
                <data android:scheme="https" />
            </intent-filter>
        </activity>
    </application>
</manifest>
`;

  const stringsXml = `<resources>
    <string name="app_name">${escapeXml(appName)}</string>
    <string name="url_hint">Search or type website URL</string>
    <string name="home_title">Quick Sites</string>
    <string name="add_site">Add Site</string>
</resources>
`;

  const colorsXml = `<resources>
    <color name="tb_background">#0B0F17</color>
    <color name="tb_surface">#131A26</color>
    <color name="tb_surface_elevated">#1B2434</color>
    <color name="tb_border">#243044</color>
    <color name="tb_text_primary">#F1F5F9</color>
    <color name="tb_text_secondary">#94A3B8</color>
    <color name="tb_accent">${accent}</color>
    <color name="tb_incognito">#7C3AED</color>
    <color name="tb_danger">#EF4444</color>
</resources>
`;

  const themesXml = `<resources>
    <style name="Theme.TurboBrowser" parent="Theme.Material3.Dark.NoActionBar">
        <item name="colorPrimary">@color/tb_accent</item>
        <item name="colorOnPrimary">#FFFFFF</item>
        <item name="android:windowBackground">@color/tb_background</item>
        <item name="android:statusBarColor">@color/tb_surface</item>
        <item name="android:navigationBarColor">@color/tb_surface</item>
    </style>
</resources>
`;

  const iconXml = `<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#0B0F17"
        android:pathData="M0,0h108v108h-108z" />
    <path
        android:fillColor="${accent}"
        android:pathData="M24,34 L84,34 L77,46 L60,46 L48,80 L36,80 L48,46 L24,46 Z" />
    <path
        android:fillColor="#38BDF8"
        android:pathData="M56,54 L82,54 L66,76 L58,76 L69,62 L52,62 Z" />
</vector>
`;

  const layoutXml = `<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/tb_background"
    android:orientation="vertical">

    <LinearLayout
        android:id="@+id/topBar"
        android:layout_width="match_parent"
        android:layout_height="56dp"
        android:background="@color/tb_surface"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="10dp"
        android:paddingEnd="10dp">

        <ImageButton
            android:id="@+id/btnHome"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Home"
            android:src="@android:drawable/ic_menu_compass"
            android:tint="@color/tb_text_primary" />

        <EditText
            android:id="@+id/urlInput"
            android:layout_width="0dp"
            android:layout_height="40dp"
            android:layout_marginStart="6dp"
            android:layout_marginEnd="6dp"
            android:layout_weight="1"
            android:background="@color/tb_surface_elevated"
            android:hint="@string/url_hint"
            android:imeOptions="actionGo"
            android:inputType="textUri"
            android:maxLines="1"
            android:paddingStart="12dp"
            android:paddingEnd="12dp"
            android:singleLine="true"
            android:textColor="@color/tb_text_primary"
            android:textColorHint="@color/tb_text_secondary"
            android:textSize="14sp" />

        <ImageButton
            android:id="@+id/btnBookmark"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Bookmark"
            android:src="@android:drawable/btn_star_big_off"
            android:tint="@color/tb_text_secondary" />

        <ImageButton
            android:id="@+id/btnReload"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Refresh"
            android:src="@android:drawable/ic_popup_sync"
            android:tint="@color/tb_text_primary" />
    </LinearLayout>

    <ProgressBar
        android:id="@+id/pageProgress"
        style="@android:style/Widget.ProgressBar.Horizontal"
        android:layout_width="match_parent"
        android:layout_height="3dp"
        android:max="100"
        android:progressTint="@color/tb_accent"
        android:visibility="gone" />

    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

        <FrameLayout
            android:id="@+id/webViewContainer"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone" />

        <ScrollView
            android:id="@+id/homeScreen"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:fillViewport="true">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="20dp">

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="12dp"
                    android:text="@string/app_name"
                    android:textColor="@color/tb_text_primary"
                    android:textSize="26sp"
                    android:textStyle="bold" />

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="4dp"
                    android:text="Native Multi-Tab WebView Browser"
                    android:textColor="@color/tb_text_secondary"
                    android:textSize="13sp" />

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="24dp"
                    android:gravity="center_vertical"
                    android:orientation="horizontal">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="@string/home_title"
                        android:textColor="@color/tb_text_primary"
                        android:textSize="16sp"
                        android:textStyle="bold" />

                    <Button
                        android:id="@+id/btnAddSite"
                        android:layout_width="wrap_content"
                        android:layout_height="40dp"
                        android:text="+ Add Site"
                        android:textAllCaps="false"
                        android:textSize="13sp" />
                </LinearLayout>

                <LinearLayout
                    android:id="@+id/quickSitesContainer"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="12dp"
                    android:orientation="vertical" />
            </LinearLayout>
        </ScrollView>
    </FrameLayout>

    <LinearLayout
        android:id="@+id/bottomBar"
        android:layout_width="match_parent"
        android:layout_height="56dp"
        android:background="@color/tb_surface"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="4dp"
        android:paddingEnd="4dp">

        <ImageButton
            android:id="@+id/btnBack"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Back"
            android:src="@android:drawable/ic_media_previous"
            android:tint="@color/tb_text_primary" />

        <ImageButton
            android:id="@+id/btnForward"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Forward"
            android:src="@android:drawable/ic_media_next"
            android:tint="@color/tb_text_primary" />

        <ImageButton
            android:id="@+id/btnNewTab"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="New Tab"
            android:src="@android:drawable/ic_input_add"
            android:tint="@color/tb_accent" />

        <Button
            android:id="@+id/btnTabs"
            style="?attr/borderlessButtonStyle"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:text="1"
            android:textColor="@color/tb_text_primary"
            android:textSize="15sp"
            android:textStyle="bold" />

        <ImageButton
            android:id="@+id/btnMenu"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:contentDescription="Menu"
            android:src="@android:drawable/ic_menu_more"
            android:tint="@color/tb_text_primary" />
    </LinearLayout>
</LinearLayout>
`;

  const browserStoreKt = `package ${pkg}

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QuickSite(
    val id: String,
    val name: String,
    val url: String
)

data class SavedEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

class BrowserStore(context: Context) {
    private val prefs = context.getSharedPreferences("turbobrowser_store", Context.MODE_PRIVATE)

    var searchEngineUrl: String
        get() = prefs.getString("search_engine", "${escapeKotlinString(searchEngineBase)}") ?: "${escapeKotlinString(searchEngineBase)}"
        set(value) = prefs.edit().putString("search_engine", value).apply()

    var adBlockEnabled: Boolean
        get() = prefs.getBoolean("ad_block", ${config.adBlockEnabled})
        set(value) = prefs.edit().putBoolean("ad_block", value).apply()

    var desktopMode: Boolean
        get() = prefs.getBoolean("desktop_mode", ${config.desktopModeDefault})
        set(value) = prefs.edit().putBoolean("desktop_mode", value).apply()

    fun getQuickSites(): MutableList<QuickSite> {
        val raw = prefs.getString("quick_sites", null)
        if (raw.isNullOrBlank()) {
            val defaults = mutableListOf(
${sitesKotlinBlock || '                QuickSite("1", "Google", "https://www.google.com")'}
            )
            saveQuickSites(defaults)
            return defaults
        }
        val list = mutableListOf<QuickSite>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(QuickSite(obj.optString("id", i.toString()), obj.optString("name"), obj.optString("url")))
        }
        return list
    }

    fun saveQuickSites(sites: List<QuickSite>) {
        val arr = JSONArray()
        for (site in sites) {
            arr.put(JSONObject().put("id", site.id).put("name", site.name).put("url", site.url))
        }
        prefs.edit().putString("quick_sites", arr.toString()).apply()
    }

    fun getBookmarks(): MutableList<SavedEntry> = readEntries("bookmarks")

    fun toggleBookmark(title: String, url: String): Boolean {
        val list = getBookmarks()
        val existingIndex = list.indexOfFirst { it.url == url }
        val isNowSaved = if (existingIndex >= 0) {
            list.removeAt(existingIndex)
            false
        } else {
            list.add(0, SavedEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
            true
        }
        writeEntries("bookmarks", list)
        return isNowSaved
    }

    fun isBookmarked(url: String): Boolean = getBookmarks().any { it.url == url }

    fun getHistory(): MutableList<SavedEntry> = readEntries("history")

    fun addHistory(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        val list = getHistory()
        list.removeAll { it.url == url }
        list.add(0, SavedEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        writeEntries("history", if (list.size > 120) list.subList(0, 120) else list)
    }

    fun clearHistory() {
        prefs.edit().remove("history").apply()
    }

    private fun readEntries(key: String): MutableList<SavedEntry> {
        val raw = prefs.getString(key, null) ?: return mutableListOf()
        val arr = JSONArray(raw)
        val result = mutableListOf<SavedEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(SavedEntry(obj.optString("title"), obj.optString("url"), obj.optLong("timestamp", 0L)))
        }
        return result
    }

    private fun writeEntries(key: String, list: List<SavedEntry>) {
        val arr = JSONArray()
        for (entry in list) {
            arr.put(JSONObject().put("title", entry.title).put("url", entry.url).put("timestamp", entry.timestamp))
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
`;

  const tabManagerKt = `package ${pkg}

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
        if (switchToTab || activeIndex == -1) switchTo(tabs.lastIndex)
        if (initialUrl.isNotBlank()) webView.loadUrl(initialUrl)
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
`;

  const mainActivityKt = `package ${pkg}

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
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

    private val adHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "ads.pubmatic.com",
        "taboola.com",
        "outbrain.com",
        "popads.net"
    )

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
            override fun handleOnBackPressed() { handleBackAction() }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingUrl = intent.dataString
        if (!incomingUrl.isNullOrBlank()) {
            tabManager.createTab(initialUrl = incomingUrl, isIncognito = false, switchToTab = true)
            syncUi()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(isIncognito: Boolean): WebView {
        val webView = WebView(this)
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

        // Keeps target="_blank" and window.open() links INSIDE ${appName}!
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true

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
                } catch (_: Exception) { true }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (!store.adBlockEnabled) return super.shouldInterceptRequest(view, request)
                val host = request?.url?.host?.lowercase() ?: return super.shouldInterceptRequest(view, request)
                if (adHosts.any { host == it || host.endsWith(".$it") }) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val tab = tabManager.tabs.find { it.webView === view }
                if (tab != null && !url.isNullOrBlank()) tab.url = url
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
                    if (!tab.isIncognito) store.addHistory(tab.title, tab.url)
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
                if (tab != null && !title.isNullOrBlank()) tab.title = title
            }

            // Intercepts every new tab request so Chrome NEVER hijacks links!
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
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
            if (active.url.isBlank()) return@setOnClickListener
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
            } else false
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
        for (site in store.getQuickSites()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.tb_surface))
                setPadding(32, 24, 24, 24)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 16 }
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
                    store.saveQuickSites(store.getQuickSites().filterNot { it.id == site.id })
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
        val nameInput = EditText(this).apply { hint = "Website name" }
        val urlField = EditText(this).apply { hint = "https://example.com" }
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
            "$prefix\${tab.title}$activeMark"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Open Tabs (\${tabManager.tabs.size})")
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
        val adStatus = if (store.adBlockEnabled) "ON" else "OFF"
        val desktopStatus = if (store.desktopMode) "ON" else "OFF"
        val options = arrayOf("Bookmarks", "History", "New Private Tab", "Ad Blocker: $adStatus", "Desktop Site: $desktopStatus", "Add Website Shortcut")
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.app_name))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showEntriesDialog("Bookmarks", store.getBookmarks(), false)
                    1 -> showEntriesDialog("History", store.getHistory(), true)
                    2 -> { tabManager.createTab(isIncognito = true, switchToTab = true); syncUi() }
                    3 -> { store.adBlockEnabled = !store.adBlockEnabled; Toast.makeText(this, "Ad Blocker updated", Toast.LENGTH_SHORT).show() }
                    4 -> { store.desktopMode = !store.desktopMode; Toast.makeText(this, "Desktop mode updated", Toast.LENGTH_SHORT).show() }
                    5 -> showAddSiteDialog()
                }
            }
            .show()
    }

    private fun showEntriesDialog(title: String, entries: List<SavedEntry>, isHistory: Boolean) {
        if (entries.isEmpty()) {
            AlertDialog.Builder(this).setTitle(title).setMessage("No items saved yet.").setPositiveButton("OK", null).show()
            return
        }
        val labels = entries.map { "\${it.title}\\n\${it.url}" }.toTypedArray()
        val builder = AlertDialog.Builder(this).setTitle(title).setItems(labels) { _, which -> navigateActiveTab(entries[which].url) }.setPositiveButton("Close", null)
        if (isHistory) builder.setNeutralButton("Clear All") { _, _ -> store.clearHistory() }
        builder.show()
    }
}
`;

  const readmeMd = `# ${appName} — Android APK Project

Package ID: \`${pkg}\`

## Build APK automatically with GitHub Actions
1. Push all files from this ZIP into a GitHub repository.
2. Open the **Actions** tab on GitHub.
3. Run or wait for **Build ${appName} APK**.
4. Download the **${appName.replace(/[^a-zA-Z0-9_-]/g, '') || 'TurboBrowser'}-debug-apk** artifact.
5. Unzip and install \`app-debug.apk\` on your Android phone.

## Key Native Features
- Zero iframes — every tab runs inside a real \`android.webkit.WebView\`
- \`onCreateWindow()\` keeps all \`target="_blank"\` links inside ${appName} (never Chrome)
- Multi-tab switcher, private/incognito tabs, bookmarks, history, desktop site toggle
- Built-in host-based ad/tracker blocker
- ${sites.length} pre-configured Speed Dial quick sites
`;

  const proguardRules = `# ${appName} ProGuard rules
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
`;

  return [
    {
      path: '.github/workflows/build-apk.yml',
      language: 'yaml',
      label: 'build-apk.yml',
      summary: 'GitHub Actions cloud workflow that compiles the real APK automatically on push.',
      content: workflowYaml,
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/MainActivity.kt`,
      language: 'kotlin',
      label: 'MainActivity.kt',
      summary: 'Core Android browser engine with WebChromeClient.onCreateWindow new-tab interception.',
      content: mainActivityKt,
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/TabManager.kt`,
      language: 'kotlin',
      label: 'TabManager.kt',
      summary: 'Native multi-tab manager holding real WebView instances inside a FrameLayout stack.',
      content: tabManagerKt,
    },
    {
      path: `android-project/app/src/main/java/${pkgPath}/BrowserStore.kt`,
      language: 'kotlin',
      label: 'BrowserStore.kt',
      summary: `Persistent local store pre-seeded with your ${sites.length} Quick Sites, History, and Bookmarks.`,
      content: browserStoreKt,
    },
    {
      path: 'android-project/app/src/main/res/layout/activity_main.xml',
      language: 'xml',
      label: 'activity_main.xml',
      summary: 'Smart URL bar, progress indicator, WebView frame, Speed Dial home, and bottom thumb bar.',
      content: layoutXml,
    },
    {
      path: 'android-project/app/src/main/AndroidManifest.xml',
      language: 'xml',
      label: 'AndroidManifest.xml',
      summary: 'Network permissions, singleTask launch mode, and HTTP/HTTPS VIEW intent filter.',
      content: manifestXml,
    },
    {
      path: 'android-project/app/build.gradle.kts',
      language: 'gradle',
      label: 'app/build.gradle.kts',
      summary: `Android SDK 34 app build file configured for ${pkg}.`,
      content: appGradle,
    },
    {
      path: 'android-project/app/src/main/res/values/strings.xml',
      language: 'xml',
      label: 'strings.xml',
      summary: `Sets the installed Android app name to "${appName}".`,
      content: stringsXml,
    },
    {
      path: 'android-project/app/src/main/res/values/colors.xml',
      language: 'xml',
      label: 'colors.xml',
      summary: `Applies custom accent color (${accent}) and Obsidian Dark tokens.`,
      content: colorsXml,
    },
    {
      path: 'android-project/app/src/main/res/values/themes.xml',
      language: 'xml',
      label: 'themes.xml',
      summary: 'Material 3 dark browser theme configuration.',
      content: themesXml,
    },
    {
      path: 'android-project/app/src/main/res/drawable/ic_launcher_turbo.xml',
      language: 'xml',
      label: 'ic_launcher_turbo.xml',
      summary: 'Adaptive vector launcher icon tinted with your brand accent.',
      content: iconXml,
    },
    {
      path: 'android-project/settings.gradle.kts',
      language: 'gradle',
      label: 'settings.gradle.kts',
      summary: 'Gradle project name and repository configuration.',
      content: settingsGradle,
    },
    {
      path: 'android-project/build.gradle.kts',
      language: 'gradle',
      label: 'build.gradle.kts',
      summary: 'Root Android Gradle Plugin & Kotlin plugin versions.',
      content: rootGradle,
    },
    {
      path: 'android-project/gradle.properties',
      language: 'properties',
      label: 'gradle.properties',
      summary: 'AndroidX, Kotlin style, and JVM build memory flags.',
      content: gradleProperties,
    },
    {
      path: 'android-project/app/proguard-rules.pro',
      language: 'properties',
      label: 'proguard-rules.pro',
      summary: 'Release optimization keep rules.',
      content: proguardRules,
    },
    {
      path: 'README.md',
      language: 'markdown',
      label: 'README.md',
      summary: 'Quick-start instructions for building the APK on GitHub Actions.',
      content: readmeMd,
    },
  ];
}

export async function downloadAndroidProjectZip(
  config: BrowserConfig,
  sites: QuickSite[]
): Promise<string> {
  const files = generateAndroidProjectFiles(config, sites);
  const zip = new JSZip();
  for (const file of files) {
    zip.file(file.path, file.content);
  }
  const blob = await zip.generateAsync({ type: 'blob' });
  const safeName = (config.appName.trim() || 'TurboBrowser').replace(/[^a-zA-Z0-9_-]/g, '');
  const filename = `${safeName || 'TurboBrowser'}-android-apk-project.zip`;

  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return filename;
}
