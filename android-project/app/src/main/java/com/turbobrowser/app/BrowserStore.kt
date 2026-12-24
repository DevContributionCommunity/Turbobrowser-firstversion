package com.turbobrowser.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

data class AccountGroup(
    val id: String,
    val name: String,
    val colorHex: String,
    val profileId: String,
    val isOther: Boolean = false
)

data class QuickSite(
    val id: String,
    val name: String,
    val url: String,
    val profileId: String = "default",
    val profileLabel: String = "",
    val groupId: String = "grp-other"
)

data class SavedEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

data class SavedTabState(
    val id: String,
    val title: String,
    val url: String,
    val profileId: String,
    val profileLabel: String,
    val isDesktopMode: Boolean,
    val showingHome: Boolean
)

data class MusicTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val duration: String,
    val thumbnailUrl: String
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

    var recentsLiveMode: Boolean
        get() = prefs.getBoolean("recents_live_mode", false)
        set(value) = prefs.edit().putBoolean("recents_live_mode", value).apply()

    var appLockEnabled: Boolean
        get() = prefs.getBoolean("app_lock_enabled", false)
        set(value) = prefs.edit().putBoolean("app_lock_enabled", value).apply()

    fun hasAppLockPattern(): Boolean =
        !prefs.getString("app_lock_hash", null).isNullOrBlank() &&
            !prefs.getString("app_lock_salt", null).isNullOrBlank()

    fun saveAppLockPattern(pattern: List<Int>) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = hashPattern(saltB64, pattern)
        prefs.edit()
            .putString("app_lock_salt", saltB64)
            .putString("app_lock_hash", hashB64)
            .putBoolean("app_lock_enabled", true)
            .apply()
    }

    fun verifyAppLockPattern(pattern: List<Int>): Boolean {
        val saltB64 = prefs.getString("app_lock_salt", null) ?: return false
        val savedHashB64 = prefs.getString("app_lock_hash", null) ?: return false
        val computedHashB64 = hashPattern(saltB64, pattern)
        val a = Base64.decode(savedHashB64, Base64.NO_WRAP)
        val b = Base64.decode(computedHashB64, Base64.NO_WRAP)
        return MessageDigest.isEqual(a, b)
    }

    fun clearAppLockPattern() {
        prefs.edit()
            .remove("app_lock_salt")
            .remove("app_lock_hash")
            .putBoolean("app_lock_enabled", false)
            .apply()
    }

    private fun hashPattern(saltB64: String, pattern: List<Int>): String {
        val payload = "$saltB64:${pattern.joinToString("-")}".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(payload)
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    var externalAppLockEnabled: Boolean
        get() = prefs.getBoolean("ext_app_lock_enabled", false)
        set(value) = prefs.edit().putBoolean("ext_app_lock_enabled", value).apply()

    var externalAppLockRelockMode: String
        get() = prefs.getString("ext_app_lock_relock_mode", RELOCK_SMART_30S) ?: RELOCK_SMART_30S
        set(value) = prefs.edit().putString("ext_app_lock_relock_mode", value).apply()

    var wallpaperId: String
        get() = prefs.getString("wallpaper_id", WALLPAPER_NONE) ?: WALLPAPER_NONE
        set(value) = prefs.edit().putString("wallpaper_id", value).apply()

    var customWallpaperPath: String
        get() = prefs.getString("custom_wallpaper_path", "") ?: ""
        set(value) = prefs.edit().putString("custom_wallpaper_path", value).apply()

    companion object {
        const val RELOCK_SMART_2S = "smart_2s"
        const val RELOCK_SMART_30S = "smart_30s"
        const val RELOCK_SMART_2M = "smart_2m"
        const val RELOCK_EVERY_SWITCH = "every_switch"
        const val RELOCK_EXIT_ONLY = "exit_only"

        const val WALLPAPER_NONE = "none"
        const val WALLPAPER_SUNSET = "preset_sunset_lake"
        const val WALLPAPER_AURORA = "preset_aurora_peaks"
        const val WALLPAPER_COSMIC = "preset_cosmic_nebula"
        const val WALLPAPER_NEON = "preset_neon_rain"
        const val WALLPAPER_CUSTOM = "custom"

        const val APP_URI_YT_MUSIC = "turboapp://youtube-music"
        const val APP_URI_TURBO_SAVER = "turboapp://turbo-saver"
        const val APP_URI_EXAM_STUDIO = "turboapp://exam-studio"

        fun isYtMusicUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return url.trim().equals(APP_URI_YT_MUSIC, ignoreCase = true)
        }

        fun isTurboSaverUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return url.trim().equals(APP_URI_TURBO_SAVER, ignoreCase = true)
        }

        fun isExamStudioUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return url.trim().equals(APP_URI_EXAM_STUDIO, ignoreCase = true)
        }

        fun isBuiltInAppUrl(url: String?): Boolean =
            isYtMusicUrl(url) || isTurboSaverUrl(url) || isExamStudioUrl(url)
    }

    fun getLockedPackages(): MutableSet<String> {
        val raw = prefs.getString("locked_packages", null) ?: return mutableSetOf()
        val set = mutableSetOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val pkg = arr.optString(i, "")
                if (pkg.isNotBlank()) set.add(pkg)
            }
        } catch (_: Exception) {
        }
        return set
    }

    fun saveLockedPackages(packages: Set<String>) {
        val arr = JSONArray()
        packages.forEach { if (it.isNotBlank()) arr.put(it) }
        prefs.edit().putString("locked_packages", arr.toString()).apply()
    }

    fun toggleLockedPackage(pkg: String): Boolean {
        val set = getLockedPackages()
        val nowLocked = if (set.contains(pkg)) {
            set.remove(pkg)
            false
        } else {
            set.add(pkg)
            true
        }
        saveLockedPackages(set)
        return nowLocked
    }

    fun nextAccountNumber(): Int {
        val next = prefs.getInt("account_seq", 1) + 1
        prefs.edit().putInt("account_seq", next).apply()
        return next
    }

    fun getAccountGroups(): MutableList<AccountGroup> {
        val raw = prefs.getString("account_groups", null)
        if (raw == null) {
            val defaultGroups = defaultAccountGroupsList()
            saveAccountGroups(defaultGroups)
            return defaultGroups
        }
        val list = mutableListOf<AccountGroup>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "grp_$i")
                val isOther = obj.optBoolean("isOther", id == "grp-other")
                list.add(
                    AccountGroup(
                        id = id,
                        name = obj.optString("name", if (isOther) "Other" else "Account"),
                        colorHex = obj.optString("colorHex", "#0EA5E9").ifBlank { "#0EA5E9" },
                        profileId = obj.optString("profileId", if (isOther) "default" else id).ifBlank { if (isOther) "default" else id },
                        isOther = isOther
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun defaultAccountGroupsList(): MutableList<AccountGroup> {
        val defaultGroups = mutableListOf(
                AccountGroup("grp-account-1", "Account 1", "#0EA5E9", "acct_profile_1", false),
                AccountGroup("grp-account-2", "Account 2", "#D946EF", "acct_profile_2", false),
                AccountGroup("grp-account-3", "Account 3", "#22C55E", "acct_profile_3", false),
                AccountGroup("grp-other", "Other", "#F59E0B", "default", true)
            )
        return defaultGroups
    }

    fun saveAccountGroups(groups: List<AccountGroup>) {
        val arr = JSONArray()
        for (grp in groups) {
            arr.put(
                JSONObject()
                    .put("id", grp.id)
                    .put("name", grp.name)
                    .put("colorHex", grp.colorHex)
                    .put("profileId", grp.profileId)
                    .put("isOther", grp.isOther)
            )
        }
        prefs.edit().putString("account_groups", arr.toString()).apply()
    }

    fun getQuickSites(): MutableList<QuickSite> {
        val raw = prefs.getString("quick_sites", null)
        if (raw == null) {
            val defaults = defaultQuickSitesList()
            saveQuickSites(defaults)
            return defaults
        }
        val list = mutableListOf<QuickSite>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val savedProfile = obj.optString("profileId", "default").ifBlank { "default" }
                val savedGroup = obj.optString("groupId", "").ifBlank { "grp-other" }
                list.add(
                    QuickSite(
                        id = obj.optString("id", i.toString()),
                        name = obj.optString("name"),
                        url = obj.optString("url"),
                        profileId = savedProfile,
                        profileLabel = obj.optString("profileLabel", ""),
                        groupId = savedGroup
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    private fun defaultQuickSitesList(): MutableList<QuickSite> {
        val defaults = mutableListOf(
                QuickSite("site-a1-youtube", "YouTube", "https://m.youtube.com", "acct_profile_1", "Account 1", "grp-account-1"),
                QuickSite("site-a1-instagram", "Instagram", "https://www.instagram.com", "acct_profile_1", "Account 1", "grp-account-1"),
                QuickSite("site-a1-facebook", "Facebook", "https://m.facebook.com", "acct_profile_1", "Account 1", "grp-account-1"),
                QuickSite("site-a1-whatsapp", "WhatsApp", "https://web.whatsapp.com", "acct_profile_1", "Account 1", "grp-account-1"),
                QuickSite("site-a1-telegram", "Telegram", "https://web.telegram.org", "acct_profile_1", "Account 1", "grp-account-1"),
                QuickSite("site-a2-github", "GitHub", "https://github.com", "acct_profile_2", "Account 2", "grp-account-2"),
                QuickSite("site-a2-vercel", "Vercel", "https://vercel.com", "acct_profile_2", "Account 2", "grp-account-2"),
                QuickSite("site-a2-netlify", "Netlify", "https://www.netlify.com", "acct_profile_2", "Account 2", "grp-account-2"),
                QuickSite("site-a2-render", "Render", "https://render.com", "acct_profile_2", "Account 2", "grp-account-2"),
                QuickSite("site-a2-aistudio", "AI Studio", "https://aistudio.google.com", "acct_profile_2", "Account 2", "grp-account-2"),
                QuickSite("site-a3-gmail", "Gmail", "https://mail.google.com", "acct_profile_3", "Account 3", "grp-account-3"),
                QuickSite("site-a3-drive", "Drive", "https://drive.google.com", "acct_profile_3", "Account 3", "grp-account-3"),
                QuickSite("site-a3-docs", "Docs", "https://docs.google.com", "acct_profile_3", "Account 3", "grp-account-3"),
                QuickSite("site-a3-calendar", "Calendar", "https://calendar.google.com", "acct_profile_3", "Account 3", "grp-account-3"),
                QuickSite("site-a3-maps", "Maps", "https://maps.google.com", "acct_profile_3", "Account 3", "grp-account-3"),
                QuickSite("site-other-google", "Google", "https://www.google.com", "default", "", "grp-other"),
                QuickSite("site-other-wikipedia", "Wikipedia", "https://www.wikipedia.org", "default", "", "grp-other"),
                QuickSite("site-other-discord", "Discord", "https://discord.com/app", "default", "", "grp-other"),
                QuickSite("site-other-reddit", "Reddit", "https://www.reddit.com", "default", "", "grp-other"),
                QuickSite("site-other-cricbuzz", "Cricbuzz", "https://www.cricbuzz.com", "default", "", "grp-other")
            )
        return defaults
    }

    fun moveSiteInGroup(groupId: String, siteId: String, delta: Int): Boolean {
        val allSites = getQuickSites()
        val groupIndices = allSites.indices.filter { allSites[it].groupId == groupId }
        val localPos = groupIndices.indexOfFirst { allSites[it].id == siteId }
        if (localPos < 0) return false
        val targetLocalPos = localPos + delta
        if (targetLocalPos !in groupIndices.indices) return false
        val fromIdx = groupIndices[localPos]
        val toIdx = groupIndices[targetLocalPos]
        val temp = allSites[fromIdx]
        allSites[fromIdx] = allSites[toIdx]
        allSites[toIdx] = temp
        saveQuickSites(allSites)
        return true
    }

    fun saveGroupSiteOrder(groupId: String, orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        val allSites = getQuickSites()
        val groupIndices = allSites.indices.filter { allSites[it].groupId == groupId }
        if (groupIndices.size <= 1) return
        val byId = groupIndices.map { allSites[it] }.associateBy { it.id }
        val reordered = mutableListOf<QuickSite>()
        for (id in orderedIds) {
            byId[id]?.let { reordered.add(it) }
        }
        // Keep any site that might not be in orderedIds safely at the end
        for (idx in groupIndices) {
            val s = allSites[idx]
            if (reordered.none { it.id == s.id }) {
                reordered.add(s)
            }
        }
        if (reordered.size != groupIndices.size) return
        for (i in groupIndices.indices) {
            allSites[groupIndices[i]] = reordered[i]
        }
        saveQuickSites(allSites)
    }

    fun clearAllSpacesAndApps() {
        saveAccountGroups(emptyList())
        saveQuickSites(emptyList())
    }

    fun restoreDefaultSpacesAndApps() {
        saveAccountGroups(defaultAccountGroupsList())
        saveQuickSites(defaultQuickSitesList())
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
                    .put("groupId", site.groupId)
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

    fun saveOpenTabs(tabs: List<SavedTabState>, activeIndex: Int, flush: Boolean = false) {
        val arr = JSONArray()
        for (t in tabs) {
            arr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("url", t.url)
                    .put("profileId", t.profileId)
                    .put("profileLabel", t.profileLabel)
                    .put("isDesktopMode", t.isDesktopMode)
                    .put("showingHome", t.showingHome)
            )
        }
        val editor = prefs.edit()
            .putString("saved_open_tabs", arr.toString())
            .putInt("saved_active_tab_index", activeIndex.coerceAtLeast(0))
        if (flush) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun loadSavedTabs(): Pair<List<SavedTabState>, Int> {
        val raw = prefs.getString("saved_open_tabs", null) ?: return Pair(emptyList(), 0)
        val savedActive = prefs.getInt("saved_active_tab_index", 0)
        val list = mutableListOf<SavedTabState>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    SavedTabState(
                        id = obj.optString("id", "tab_$i"),
                        title = obj.optString("title", "New Tab"),
                        url = obj.optString("url", ""),
                        profileId = obj.optString("profileId", "default").ifBlank { "default" },
                        profileLabel = obj.optString("profileLabel", ""),
                        isDesktopMode = obj.optBoolean("isDesktopMode", false),
                        showingHome = obj.optBoolean("showingHome", true)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return Pair(list, savedActive.coerceIn(0, (list.size - 1).coerceAtLeast(0)))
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

    fun getLikedTracks(): MutableList<MusicTrack> = readTracks("yt_music_liked")

    fun getLikedTrackCount(): Int = getLikedTracks().size

    fun isTrackLiked(videoId: String): Boolean =
        videoId.isNotBlank() && getLikedTracks().any { it.videoId == videoId }

    fun toggleLikedTrack(track: MusicTrack): Boolean {
        val list = getLikedTracks()
        val idx = list.indexOfFirst { it.videoId == track.videoId }
        val nowLiked = if (idx >= 0) {
            list.removeAt(idx)
            false
        } else {
            list.add(0, track)
            true
        }
        writeTracks("yt_music_liked", list)
        return nowLiked
    }

    fun getRecentMusicTracks(): MutableList<MusicTrack> = readTracks("yt_music_recent")

    fun recordRecentMusicTrack(track: MusicTrack) {
        if (track.videoId.isBlank()) return
        val list = getRecentMusicTracks()
        list.removeAll { it.videoId == track.videoId }
        list.add(0, track)
        val trimmed = if (list.size > 30) list.subList(0, 30) else list
        writeTracks("yt_music_recent", trimmed)
    }

    private fun readTracks(key: String): MutableList<MusicTrack> {
        val raw = prefs.getString(key, null) ?: return mutableListOf()
        val out = mutableListOf<MusicTrack>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val vid = obj.optString("videoId", "")
                if (vid.isNotBlank()) {
                    out.add(
                        MusicTrack(
                            videoId = vid,
                            title = obj.optString("title", "Unknown Song"),
                            artist = obj.optString("artist", "YouTube Music"),
                            duration = obj.optString("duration", ""),
                            thumbnailUrl = obj.optString("thumbnailUrl", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun writeTracks(key: String, tracks: List<MusicTrack>) {
        val arr = JSONArray()
        for (t in tracks) {
            arr.put(
                JSONObject()
                    .put("videoId", t.videoId)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("duration", t.duration)
                    .put("thumbnailUrl", t.thumbnailUrl)
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun getSavedDownloads(): MutableList<SavedDownloadItem> {
        val raw = prefs.getString("turbo_saver_downloads", null) ?: return mutableListOf()
        val out = mutableListOf<SavedDownloadItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    SavedDownloadItem(
                        id = obj.optString("id", "$i"),
                        title = obj.optString("title", "Downloaded file"),
                        platform = obj.optString("platform", "Media"),
                        fileName = obj.optString("fileName", "file"),
                        sourceUrl = obj.optString("sourceUrl", ""),
                        sizeLabel = obj.optString("sizeLabel", ""),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun addSavedDownload(item: SavedDownloadItem) {
        val list = getSavedDownloads()
        list.removeAll { it.id == item.id }
        list.add(0, item)
        val trimmed = if (list.size > 60) list.subList(0, 60) else list
        saveDownloadList(trimmed)
    }

    fun removeSavedDownload(id: String) {
        val list = getSavedDownloads()
        list.removeAll { it.id == id }
        saveDownloadList(list)
    }

    private fun saveDownloadList(list: List<SavedDownloadItem>) {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("platform", item.platform)
                    .put("fileName", item.fileName)
                    .put("sourceUrl", item.sourceUrl)
                    .put("sizeLabel", item.sizeLabel)
                    .put("timestamp", item.timestamp)
            )
        }
        prefs.edit().putString("turbo_saver_downloads", arr.toString()).apply()
    }

    fun getSavedExamFiles(): MutableList<SavedDownloadItem> {
        val raw = prefs.getString("exam_studio_files", null) ?: return mutableListOf()
        val out = mutableListOf<SavedDownloadItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out.add(
                    SavedDownloadItem(
                        id = obj.optString("id", "$i"),
                        title = obj.optString("title", "Exam File"),
                        platform = obj.optString("platform", "Photo"),
                        fileName = obj.optString("fileName", "exam.jpg"),
                        sourceUrl = obj.optString("sourceUrl", ""),
                        sizeLabel = obj.optString("sizeLabel", ""),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun addSavedExamFile(item: SavedDownloadItem) {
        val list = getSavedExamFiles()
        list.removeAll { it.id == item.id }
        list.add(0, item)
        val trimmed = if (list.size > 40) list.subList(0, 40) else list
        val arr = JSONArray()
        for (it in trimmed) {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("platform", it.platform)
                    .put("fileName", it.fileName)
                    .put("sourceUrl", it.sourceUrl)
                    .put("sizeLabel", it.sizeLabel)
                    .put("timestamp", it.timestamp)
            )
        }
        prefs.edit().putString("exam_studio_files", arr.toString()).apply()
    }
}

data class SavedDownloadItem(
    val id: String,
    val title: String,
    val platform: String,
    val fileName: String,
    val sourceUrl: String,
    val sizeLabel: String,
    val timestamp: Long
)
