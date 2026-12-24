package com.turbobrowser.app

import android.webkit.WebResourceRequest

object AdBlockEngine {

    @Volatile
    var blockedCount: Int = 0
        private set

    fun resetCount() {
        blockedCount = 0
    }

    private val blockedHosts = setOf(
        "doubleclick.net",
        "ad.doubleclick.net",
        "static.doubleclick.net",
        "googleads.g.doubleclick.net",
        "pubads.g.doubleclick.net",
        "securepubads.g.doubleclick.net",
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ade.googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.co.in",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "fundingchoicesmessages.google.com",
        "ads.youtube.com",
        "jnn-pa.googleapis.com",
        "adnxs.com",
        "pubmatic.com",
        "ads.pubmatic.com",
        "rubiconproject.com",
        "taboola.com",
        "cdn.taboola.com",
        "outbrain.com",
        "widgets.outbrain.com",
        "outbrainimg.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "adsterra.com",
        "exoclick.com",
        "mgid.com",
        "criteo.com",
        "criteo.net",
        "amazon-adsystem.com",
        "scorecardresearch.com",
        "quantserve.com",
        "moatads.com",
        "advertising.com",
        "adform.net",
        "openx.net",
        "casalemedia.com",
        "media.net",
        "unityads.unity3d.com",
        "applovin.com",
        "ironsrc.com",
        "vungle.com",
        "chartboost.com",
        "inmobi.com",
        "flurry.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "fullstory.com",
        "zedo.com",
        "revcontent.com",
        "adroll.com",
        "smartadserver.com",
        "sharethrough.com",
        "bidswitch.net",
        "yieldmo.com",
        "undertone.com",
        "adcolony.com",
        "tapjoy.com",
        "fyber.com",
        "adsafeprotected.com",
        "2mdn.net",
        "admob.com",
        "imrworldwide.com",
        "statcounter.com",
        "histats.com",
        "clickadu.com",
        "trafficjunky.net",
        "juicyads.com",
        "hilltopads.net",
        "monetag.com",
        "yllix.com",
        "ads.tiktok.com",
        "analytics.tiktok.com",
        "bat.bing.com",
        "bidvertiser.com",
        "adsystem.com",
        "adservice.google",
        "adsco.re",
        "a-ads.com",
        "coinzilla.com",
        "pushwoosh.com",
        "onesignal.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/adserver/",
        "/popunder",
        "/banner_ad",
        "/doubleclick/",
        "doubleclick.net",
        "/api/stats/ads",
        "/api/stats/atr",
        "/ptracking",
        "/get_midroll_info",
        "/pcs/activeview",
        "/ad_status",
        "/adclick",
        "/adview",
        "/youtubei/v1/log_event",
        "adformat=",
        "&oad="
    )

    fun isYouTubeHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("youtube.com") || lower.contains("youtu.be")
    }

    fun shouldBlock(request: WebResourceRequest?): Boolean {
        if (request == null || request.isForMainFrame) return false
        val uri = request.url ?: return false
        val host = uri.host?.lowercase() ?: return false

        val hostBlocked = blockedHosts.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
        if (hostBlocked) {
            blockedCount += 1
            return true
        }

        val fullUrl = uri.toString().lowercase()
        // Never break legitimate YouTube video streams; only block tagged ad requests
        if (host.endsWith("googlevideo.com")) {
            if (fullUrl.contains("adformat=") || fullUrl.contains("&oad=") || fullUrl.contains("&ctier=l")) {
                blockedCount += 1
                return true
            }
            return false
        }

        if (blockedPathKeywords.any { fullUrl.contains(it) }) {
            blockedCount += 1
            return true
        }
        return false
    }

    val cosmeticFilterJs: String = """
        (function() {
            if (window.__tbCosmeticApplied) return;
            window.__tbCosmeticApplied = true;
            var css = [
                '.adsbygoogle',
                'ins.adsbygoogle',
                '[id^="google_ads_"]',
                '[id^="div-gpt-ad"]',
                '.ad-banner',
                '.ad-container',
                '.ad-slot',
                '.sponsored-content',
                '.taboola-widget',
                '.outbrain-widget',
                '[data-ad-slot]',
                'iframe[src*="doubleclick"]',
                'iframe[src*="googlesyndication"]',
                'iframe[src*="adservice"]',
                'ytd-ad-slot-renderer',
                'ytd-display-ad-renderer',
                'ytd-promoted-sparkles-web-renderer',
                'ytd-in-feed-ad-layout-renderer',
                'ytd-banner-promo-renderer',
                'ytd-player-legacy-desktop-watch-ads-renderer',
                'ytd-action-companion-ad-renderer',
                'ytd-companion-slot-renderer',
                'ytd-merch-shelf-renderer',
                'ytm-promoted-sparkles-web-renderer',
                'ytm-promoted-video-renderer',
                'ytm-companion-ad-renderer',
                'ytm-companion-slot-renderer',
                'ytm-statement-banner-renderer',
                'ytm-ad-slot-renderer',
                'ad-slot-renderer',
                'ytd-enforcement-message-view-model',
                '.ytp-ad-overlay-container',
                '.ytp-ad-message-container',
                '.ytp-ad-module',
                '.ytp-ad-image-overlay',
                'ytm-mealbar-promo-renderer',
                '.promoted-sparkles-text-search-root-container'
            ].join(',') + '{ display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }';
            var style = document.createElement('style');
            style.type = 'text/css';
            style.appendChild(document.createTextNode(css));
            (document.head || document.documentElement).appendChild(style);
        })();
    """.trimIndent()

    /**
     * Strong YouTube ad shield:
     * 1) Strips adPlacements/playerAds/adSlots from /youtubei/v1/player fetch responses and JSON.parse
     * 2) Instantly fast-forwards & skips any pre-roll / mid-roll video ads that slip through
     * 3) Dismisses anti-adblock / enforcement popups cleanly
     */
    val youtubeAdKillerJs: String = """
        (function() {
            if (window.__tbYtShieldApplied) return;
            window.__tbYtShieldApplied = true;

            function stripAdsObj(obj) {
                try {
                    if (!obj || typeof obj !== 'object') return obj;
                    if (obj.adPlacements) obj.adPlacements = [];
                    if (obj.playerAds) obj.playerAds = [];
                    if (obj.adSlots) obj.adSlots = [];
                    if (obj.adBreakHeartbeatParams) delete obj.adBreakHeartbeatParams;
                    if (obj.playerResponse && typeof obj.playerResponse === 'object') {
                        stripAdsObj(obj.playerResponse);
                    }
                } catch (e) {}
                return obj;
            }

            try {
                if (window.ytInitialPlayerResponse) {
                    stripAdsObj(window.ytInitialPlayerResponse);
                }
            } catch (e) {}

            try {
                var origParse = JSON.parse;
                JSON.parse = function(text, reviver) {
                    var parsed = origParse.call(this, text, reviver);
                    if (parsed && typeof parsed === 'object' && (parsed.adPlacements || parsed.playerAds || parsed.adSlots)) {
                        stripAdsObj(parsed);
                    }
                    return parsed;
                };
            } catch (e) {}

            try {
                var origFetch = window.fetch;
                if (typeof origFetch === 'function') {
                    window.fetch = function() {
                        var urlArg = arguments[0];
                        var urlStr = typeof urlArg === 'string' ? urlArg : (urlArg && urlArg.url ? urlArg.url : '');
                        var isAdPing = /\/pagead\/|\/api\/stats\/ads|\/ptracking|\/get_midroll_info|doubleclick|googlesyndication/i.test(urlStr);
                        if (isAdPing) {
                            return Promise.resolve(new Response('', { status: 204 }));
                        }
                        return origFetch.apply(this, arguments).then(function(res) {
                            if (urlStr.indexOf('/youtubei/v1/player') !== -1 && res && res.ok) {
                                return res.clone().json().then(function(data) {
                                    stripAdsObj(data);
                                    return new Response(JSON.stringify(data), {
                                        status: res.status,
                                        statusText: res.statusText,
                                        headers: res.headers
                                    });
                                }).catch(function() { return res; });
                            }
                            return res;
                        });
                    };
                }
            } catch (e) {}

            var wasAdMuted = false;
            var prevPlaybackRate = 1;

            function cleanYouTubeAds() {
                try {
                    // Auto-click any skip button immediately
                    var skipSelectors = [
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        '.ytp-skip-ad-button',
                        '.videoAdUiSkipButton',
                        '.ytp-ad-overlay-close-button',
                        'button[aria-label*="Skip ad"]',
                        'button[aria-label*="Skip Ad"]'
                    ];
                    for (var i = 0; i < skipSelectors.length; i++) {
                        var btn = document.querySelector(skipSelectors[i]);
                        if (btn && btn.offsetParent !== null) {
                            btn.click();
                        }
                    }

                    // Fast-forward active in-stream video ads silently
                    var player = document.querySelector('.html5-video-player, #movie_player');
                    var video = document.querySelector('video');
                    var isAdPlaying = (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')))
                        || !!document.querySelector('.ytp-ad-player-overlay, .ytp-ad-preview-container, .ytp-ad-skip-button-slot');

                    if (video && isAdPlaying) {
                        if (!wasAdMuted) {
                            prevPlaybackRate = video.playbackRate > 0 && video.playbackRate <= 4 ? video.playbackRate : 1;
                            wasAdMuted = true;
                        }
                        video.muted = true;
                        video.playbackRate = 16;
                        if (isFinite(video.duration) && video.duration > 0 && video.currentTime < video.duration - 0.1) {
                            video.currentTime = video.duration;
                        }
                    } else if (video && wasAdMuted) {
                        wasAdMuted = false;
                        video.muted = false;
                        video.playbackRate = prevPlaybackRate || 1;
                    }

                    // Remove anti-adblock / enforcement popups if shown
                    var enforcement = document.querySelector('ytd-enforcement-message-view-model');
                    if (enforcement) {
                        var dialog = enforcement.closest('tp-yt-paper-dialog');
                        if (dialog) dialog.remove();
                        else enforcement.remove();
                        if (video && video.paused) {
                            try { video.play(); } catch (e) {}
                        }
                    }
                } catch (e) {}
            }

            cleanYouTubeAds();
            setInterval(cleanYouTubeAds, 220);
            try {
                var obs = new MutationObserver(cleanYouTubeAds);
                obs.observe(document.documentElement || document.body, { childList: true, subtree: true });
            } catch (e) {}
        })();
    """.trimIndent()

    val backgroundKeepAliveJs: String = """
        (function() {
            if (window.__tbBgPlayApplied) return;
            window.__tbBgPlayApplied = true;
            try {
                Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                Object.defineProperty(document, 'webkitHidden', { get: function() { return false; }, configurable: true });
                document.addEventListener('visibilitychange', function(e) { e.stopImmediatePropagation(); }, true);
                window.addEventListener('blur', function(e) { e.stopImmediatePropagation(); }, true);
            } catch (e) {}
        })();
    """.trimIndent()
}
