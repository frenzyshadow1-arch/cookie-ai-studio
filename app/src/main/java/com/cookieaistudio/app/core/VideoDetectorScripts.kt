package com.cookieaistudio.app.core

import com.google.gson.Gson

/**
 * Non-bypassing client-side JavaScript snippets used strictly inside the user's own
 * WebView session for:
 * 1. Detecting visible <video> and generated large <img> elements so results can be
 *    viewed/saved inline.
 * 2. Filling a user-typed prompt into the currently visible composer box.
 * 3. Checking whether the current page shows a login form or verification notice.
 */
object VideoDetectorScripts {

    private val gson = Gson()

    const val DETECT_VIDEOS_JS: String = """
        (function() {
            try {
                var results = [];
                var seen = {};
                function addMedia(url, mime, label, isImage) {
                    if (!url || typeof url !== 'string') return;
                    if (seen[url]) return;
                    if (url.indexOf('http://') === 0 || url.indexOf('https://') === 0 || url.indexOf('blob:') === 0 || url.indexOf('data:image/') === 0) {
                        seen[url] = true;
                        results.push({
                            url: url,
                            mimeType: mime || (isImage ? 'image/png' : 'video/mp4'),
                            label: label || document.title || (isImage ? 'Generated Photo' : 'Generated Video'),
                            isBlob: url.indexOf('blob:') === 0,
                            isImage: !!isImage
                        });
                    }
                }
                var videos = document.querySelectorAll('video');
                for (var i = 0; i < videos.length; i++) {
                    var v = videos[i];
                    addMedia(v.currentSrc || v.src, 'video/mp4', v.getAttribute('aria-label') || ('Video ' + (i + 1)), false);
                    var sources = v.querySelectorAll('source');
                    for (var j = 0; j < sources.length; j++) {
                        addMedia(sources[j].src, sources[j].type || 'video/mp4', 'Video ' + (i + 1), false);
                    }
                }
                var links = document.querySelectorAll('a[href]');
                for (var k = 0; k < links.length; k++) {
                    var href = links[k].href || '';
                    if (/\.(mp4|webm|mov)(\?|$)/i.test(href)) {
                        addMedia(href, 'video/mp4', (links[k].innerText || '').trim().slice(0, 40) || 'Video Link', false);
                    }
                }
                var imgs = document.querySelectorAll('img');
                for (var m = 0; m < imgs.length; m++) {
                    var img = imgs[m];
                    var rect = img.getBoundingClientRect();
                    var src = img.currentSrc || img.src || '';
                    if (rect.width >= 220 && rect.height >= 220 && !/logo|icon|avatar|badge|emoji/i.test((img.alt || '') + src)) {
                        addMedia(src, 'image/png', (img.alt || '').trim().slice(0, 40) || ('Photo ' + (m + 1)), true);
                    }
                }
                return JSON.stringify(results.slice(0, 24));
            } catch (e) {
                return '[]';
            }
        })();
    """

    const val CHECK_PAGE_STATUS_JS: String = """
        (function() {
            try {
                var href = (location.href || '').toLowerCase();
                var text = ((document.body && document.body.innerText) || '').slice(0, 3000).toLowerCase();
                var hasPw = document.querySelectorAll('input[type="password"]').length > 0;
                var loginLike = hasPw || href.indexOf('/login') >= 0 || href.indexOf('/signin') >= 0 || href.indexOf('/sign-in') >= 0;
                var challengeLike = text.indexOf('verify you are human') >= 0 ||
                    text.indexOf('checking your browser') >= 0 ||
                    document.querySelector('iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="turnstile"]') !== null;
                return JSON.stringify({
                    url: location.href,
                    title: document.title || '',
                    loginLike: loginLike,
                    challengeLike: challengeLike
                });
            } catch (e) {
                return '{}';
            }
        })();
    """

    fun buildFillPromptJs(prompt: String, autoSubmit: Boolean): String {
        val escapedPrompt = gson.toJson(prompt)
        return """
            (function() {
                try {
                    var text = $escapedPrompt;
                    var candidates = document.querySelectorAll('textarea, [contenteditable="true"], input[type="text"], input[type="search"]');
                    var target = null;
                    for (var i = candidates.length - 1; i >= 0; i--) {
                        var el = candidates[i];
                        var rect = el.getBoundingClientRect();
                        if (rect.width > 80 && rect.height > 20 && !el.disabled && !el.readOnly) {
                            target = el;
                            break;
                        }
                    }
                    if (!target) return 'NO_INPUT';
                    target.focus();
                    if (target.tagName === 'TEXTAREA' || target.tagName === 'INPUT') {
                        var proto = target.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                        var setter = Object.getOwnPropertyDescriptor(proto, 'value');
                        if (setter && setter.set) {
                            setter.set.call(target, text);
                        } else {
                            target.value = text;
                        }
                        target.dispatchEvent(new Event('input', { bubbles: true }));
                        target.dispatchEvent(new Event('change', { bubbles: true }));
                    } else {
                        target.textContent = text;
                        target.dispatchEvent(new InputEvent('input', { bubbles: true, data: text }));
                    }
                    if ($autoSubmit) {
                        var form = target.closest('form');
                        var btn = form ? form.querySelector('button[type="submit"], button:not([disabled])') : null;
                        if (btn) {
                            btn.click();
                            return 'SUBMITTED';
                        }
                        target.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', bubbles: true }));
                        return 'ENTER_SENT';
                    }
                    return 'FILLED';
                } catch (e) {
                    return 'ERROR';
                }
            })();
        """.trimIndent()
    }
}
