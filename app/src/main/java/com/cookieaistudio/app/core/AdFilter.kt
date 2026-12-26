package com.cookieaistudio.app.core

import java.net.URI
import java.util.Locale

/**
 * Standard client-side ad, tracker, and popup host filter for a clean distraction-free
 * WebView experience. Does NOT bypass login walls, CAPTCHAs, Cloudflare challenges,
 * paywalls, or server-side usage limits.
 */
object AdFilter {

    private val blockedHostSuffixes = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "googletagservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "adnxs.com",
        "advertising.com",
        "amazon-adsystem.com",
        "taboola.com",
        "outbrain.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitableratecpm.com",
        "effectivegatecpm.com",
        "monetag.com",
        "alwingulla.com",
        "clickadu.com",
        "hilltopads.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "mgid.com",
        "revcontent.com",
        "criteo.com",
        "criteo.net",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "smartadserver.com",
        "bidswitch.net",
        "media.net",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "clarity.ms",
        "adroll.com",
        "adsrvr.org",
        "yieldmo.com",
        "33across.com",
        "sharethrough.com",
        "moatads.com",
        "inmobi.com",
        "unityads.unity3d.com",
        "applovin.com",
        "vungle.com",
        "chartboost.com",
        "onclickads.net",
        "pushame.com",
        "notifpush.com",
        "tsyndicate.com",
        "realsrv.com",
        "acint.net",
        "adform.net",
        "betrad.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/ads/banner",
        "/adserver/",
        "/popunder"
    )

    /**
     * Cosmetic CSS hiding well-known third-party display ad containers only.
     * Deliberately never hides login modals, CAPTCHAs, or verification widgets.
     */
    const val CLEAN_VIEW_JS: String = """
        (function() {
            try {
                var id = 'cookieai-clean-ad-css';
                if (!document.getElementById(id)) {
                    var style = document.createElement('style');
                    style.id = id;
                    style.textContent = [
                        'ins.adsbygoogle',
                        'iframe[src*="doubleclick.net"]',
                        'iframe[src*="googlesyndication.com"]',
                        'iframe[src*="highperformanceformat.com"]',
                        'iframe[src*="adsterra"]',
                        'iframe[src*="popads"]',
                        'iframe[src*="taboola"]',
                        'iframe[src*="outbrain"]',
                        '[id^="google_ads_iframe"]',
                        '[id^="div-gpt-ad"]',
                        '.ad-banner',
                        '.ad-container',
                        '.adsbygoogle',
                        '.taboola-widget',
                        '.outbrain-widget'
                    ].join(',') + ' { display: none !important; visibility: hidden !important; height: 0 !important; width: 0 !important; pointer-events: none !important; }';
                    (document.head || document.documentElement).appendChild(style);
                }
            } catch (e) {}
        })();
    """

    fun shouldBlockUrl(url: String, pageUrl: String = ""): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false

        val host = runCatching { URI(clean).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
        val pageHost = runCatching { URI(pageUrl).host?.lowercase(Locale.ROOT) }.getOrNull()

        // Never block same-origin resources so core site tools keep working.
        if (pageHost != null && (host == pageHost || host.endsWith(".$pageHost"))) {
            return false
        }

        if (blockedHostSuffixes.any { suffix -> host == suffix || host.endsWith(".$suffix") }) {
            return true
        }
        return blockedPathKeywords.any { lower.contains(it) }
    }
}
