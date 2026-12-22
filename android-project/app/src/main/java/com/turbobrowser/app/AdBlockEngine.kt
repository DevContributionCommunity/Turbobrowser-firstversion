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
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "googletagservices.com",
        "googletagmanager.com",
        "google-analytics.com",
        "ssl.google-analytics.com",
        "ads.youtube.com",
        "adnxs.com",
        "pubmatic.com",
        "ads.pubmatic.com",
        "rubiconproject.com",
        "taboola.com",
        "cdn.taboola.com",
        "outbrain.com",
        "widgets.outbrain.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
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
        "propellerclick.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/adserver/",
        "/popunder",
        "/banner_ad",
        "/doubleclick/",
        "doubleclick.net",
        "/api/stats/ads"
    )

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
                'iframe[src*="doubleclick"]',
                'iframe[src*="googlesyndication"]',
                'iframe[src*="adservice"]',
                'ytd-ad-slot-renderer',
                'ytd-display-ad-renderer',
                'ytd-promoted-sparkles-web-renderer',
                'ytm-promoted-sparkles-web-renderer',
                'ytm-companion-ad-renderer',
                'ytm-statement-banner-renderer',
                '.ytp-ad-overlay-container',
                '.ad-showing .ytp-ad-module'
            ].join(',') + '{ display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important; }';
            var style = document.createElement('style');
            style.type = 'text/css';
            style.appendChild(document.createTextNode(css));
            (document.head || document.documentElement).appendChild(style);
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
