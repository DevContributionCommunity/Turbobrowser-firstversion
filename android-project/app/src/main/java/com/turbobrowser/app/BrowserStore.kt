package com.turbobrowser.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QuickSite(
    val id: String,
    val name: String,
    val url: String,
    val profileId: String = "default",
    val profileLabel: String = ""
)

data class SavedEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

class BrowserStore(context: Context) {
    private val prefs = context.getSharedPreferences("turbobrowser_store", Context.MODE_PRIVATE)

    var searchEngineUrl: String
        get() = prefs.getString("search_engine", "https://www.google.com/search?q=") ?: "https://www.google.com/search?q="
        set(value) = prefs.edit().putString("search_engine", value).apply()

    var adBlockEnabled: Boolean
        get() = prefs.getBoolean("ad_block", true)
        set(value) = prefs.edit().putBoolean("ad_block", value).apply()

    var popupBlockEnabled: Boolean
        get() = prefs.getBoolean("popup_block", true)
        set(value) = prefs.edit().putBoolean("popup_block", value).apply()

    var backgroundPlayEnabled: Boolean
        get() = prefs.getBoolean("background_play", true)
        set(value) = prefs.edit().putBoolean("background_play", value).apply()

    var desktopMode: Boolean
        get() = prefs.getBoolean("desktop_mode", false)
        set(value) = prefs.edit().putBoolean("desktop_mode", value).apply()

    fun nextAccountNumber(): Int {
        val next = prefs.getInt("account_seq", 1) + 1
        prefs.edit().putInt("account_seq", next).apply()
        return next
    }

    fun getQuickSites(): MutableList<QuickSite> {
        val raw = prefs.getString("quick_sites", null)
        if (raw.isNullOrBlank()) {
            val defaults = mutableListOf(
                QuickSite("1", "Google", "https://www.google.com"),
                QuickSite("2", "YouTube", "https://m.youtube.com"),
                QuickSite("3", "Wikipedia", "https://www.wikipedia.org"),
                QuickSite("4", "GitHub", "https://github.com"),
                QuickSite("5", "DuckDuckGo", "https://duckduckgo.com"),
                QuickSite("6", "Reddit", "https://www.reddit.com")
            )
            saveQuickSites(defaults)
            return defaults
        }
        val list = mutableListOf<QuickSite>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                QuickSite(
                    id = obj.optString("id", i.toString()),
                    name = obj.optString("name"),
                    url = obj.optString("url"),
                    profileId = obj.optString("profileId", "default").ifBlank { "default" },
                    profileLabel = obj.optString("profileLabel", "")
                )
            )
        }
        return list
    }

    fun saveQuickSites(sites: List<QuickSite>) {
        val arr = JSONArray()
        for (site in sites) {
            arr.put(
                JSONObject()
                    .put("id", site.id)
                    .put("name", site.name)
                    .put("url", site.url)
                    .put("profileId", site.profileId)
                    .put("profileLabel", site.profileLabel)
            )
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
        val trimmed = if (list.size > 120) list.subList(0, 120) else list
        writeEntries("history", trimmed)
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
            result.add(
                SavedEntry(
                    title = obj.optString("title"),
                    url = obj.optString("url"),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            )
        }
        return result
    }

    private fun writeEntries(key: String, list: List<SavedEntry>) {
        val arr = JSONArray()
        for (entry in list) {
            arr.put(
                JSONObject()
                    .put("title", entry.title)
                    .put("url", entry.url)
                    .put("timestamp", entry.timestamp)
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
