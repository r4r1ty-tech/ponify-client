package com.varuna.rustify.ui.spotik

import android.annotation.SuppressLint
import android.os.Message
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * In-app WebView login strategy for Spotify playlist import.
 *
 * Captures `Authorization: Bearer ...` and `client-token` directly from `open.spotify.com` network
 * requests via an idempotent JS hook, and also reads `sp_dc` from the isolated profile cookie jar.
 * If only `sp_dc` appears, waits briefly ([SP_DC_ONLY_FALLBACK_DELAY_MS]) for a Bearer token
 * before falling back to an `sp_dc`-only session (exchanged later via [SpotifyTotp]).
 */
class SpotifyWebViewStrategy : PonifyWebViewLoginStrategy {

    override val service: PonifyExternalService = PonifyExternalService.SPOTIFY
    override val title: String = "Вход в Spotify"
    override val profileName: String = "ponify-import-spotify"
    override val loginUrl: String = SPOTIFY_LOGIN_URL
    override val hintText: String =
        "Входите по email, коду или паролю (вход через Google во встроенном браузере заблокирован Google)."
    override val cleanupDomains: List<String> = listOf(
        "https://accounts.spotify.com",
        "https://open.spotify.com",
        "https://spotify.com",
    )

    @SuppressLint("JavascriptInterface")
    override fun configure(
        view: WebView,
        jar: CookieManager,
        onCapture: (PonifyExternalAuthResult) -> Unit,
        onError: (String) -> Unit,
    ): WebViewClient {
        presentAsChrome(view)
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = true

        val finished = AtomicBoolean(false)
        val fallbackScheduled = AtomicBoolean(false)
        val latestSpDc = AtomicReference<String?>(null)
        val latestClientToken = AtomicReference<String?>(null)

        lateinit var fallbackRunnable: Runnable

        fun emitOnce(bearer: String?, clientToken: String?, spDc: String?) {
            if (!finished.compareAndSet(false, true)) return
            view.removeCallbacks(fallbackRunnable)
            view.post {
                try {
                    view.removeJavascriptInterface(JS_BRIDGE_NAME)
                } catch (_: Throwable) {
                }
            }
            onCapture(
                PonifyExternalAuthResult.Spotify(
                    bearerToken = bearer,
                    clientToken = clientToken,
                    spDc = spDc,
                ),
            )
        }

        fallbackRunnable = Runnable {
            if (finished.get()) return@Runnable
            val spDc = latestSpDc.get() ?: readSpDcCookie(jar, "https://open.spotify.com")
            if (!spDc.isNullOrBlank()) {
                emitOnce(
                    bearer = null,
                    clientToken = latestClientToken.get(),
                    spDc = spDc,
                )
            } else {
                fallbackScheduled.set(false)
            }
        }

        fun checkSpDcCookie(url: String?) {
            if (finished.get()) return
            if (url == null || !isOpenSpotifyHost(url)) return
            val spDc = readSpDcCookie(jar, url) ?: return
            latestSpDc.set(spDc)
            if (fallbackScheduled.compareAndSet(false, true)) {
                view.postDelayed(fallbackRunnable, SP_DC_ONLY_FALLBACK_DELAY_MS)
            }
        }

        fun injectAuthHook(targetView: WebView?, url: String?) {
            if (finished.get() || targetView == null || url == null) return
            if (!isOpenSpotifyHost(url)) return
            targetView.evaluateJavascript(AUTH_HOOK_JS, null)
        }

        val bridge = SpotifyAuthJsBridge { rawBearer, rawClientToken ->
            if (finished.get()) return@SpotifyAuthJsBridge
            val cleanClientToken = rawClientToken?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanClientToken != null) {
                latestClientToken.compareAndSet(null, cleanClientToken)
                latestClientToken.set(cleanClientToken)
            }
            val cleanBearer = rawBearer
                ?.trim()
                ?.let { value ->
                    if (value.startsWith("Bearer ", ignoreCase = true)) {
                        value.substring(7).trim()
                    } else {
                        value
                    }
                }
                ?.takeIf { it.length >= MIN_BEARER_LENGTH }
                ?: return@SpotifyAuthJsBridge

            view.post {
                if (finished.get()) return@post
                val currentUrl = view.url
                if (currentUrl == null || !isOpenSpotifyHost(currentUrl)) return@post
                val spDc = latestSpDc.get() ?: readSpDcCookie(jar, currentUrl)
                emitOnce(
                    bearer = cleanBearer,
                    clientToken = latestClientToken.get(),
                    spDc = spDc,
                )
            }
        }
        view.addJavascriptInterface(bridge, JS_BRIDGE_NAME)

        val previousChrome = view.webChromeClient
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(w: WebView?, newProgress: Int) {
                previousChrome?.onProgressChanged(w, newProgress)
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean =
                previousChrome?.onConsoleMessage(consoleMessage) ?: false

            override fun onCloseWindow(window: WebView?) {
                previousChrome?.onCloseWindow(window)
            }

            override fun onCreateWindow(
                mainView: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                val targetMain = mainView ?: view
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popupDestroyed = AtomicBoolean(false)
                val popup = WebView(targetMain.context).apply {
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        private fun handlePopupUrl(popupView: WebView?, rawUrl: String?): Boolean {
                            if (rawUrl != null && rawUrl.startsWith("https://", ignoreCase = true) && !finished.get()) {
                                targetMain.post {
                                    if (!finished.get()) {
                                        targetMain.loadUrl(rawUrl)
                                    }
                                }
                            }
                            if (popupDestroyed.compareAndSet(false, true)) {
                                popupView?.post {
                                    popupView.stopLoading()
                                    popupView.destroy()
                                }
                            }
                            return true
                        }

                        override fun shouldOverrideUrlLoading(
                            popupView: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean = handlePopupUrl(popupView, request?.url?.toString())

                        @Deprecated("Deprecated in Java")
                        @Suppress("DEPRECATION")
                        override fun shouldOverrideUrlLoading(
                            popupView: WebView?,
                            url: String?,
                        ): Boolean = handlePopupUrl(popupView, url)
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }
        }

        return object : WebViewClient() {
            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                injectAuthHook(view, url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectAuthHook(view, url)
                checkSpDcCookie(url)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                injectAuthHook(view, url)
                checkSpDcCookie(url)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame != true) return
                onError("${error?.description ?: "Ошибка сети"} (${request.url?.host.orEmpty()})")
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?,
            ) {
                super.onReceivedHttpError(view, request, errorResponse)
                if (request?.isForMainFrame != true) return
                val status = errorResponse?.statusCode ?: return
                if (status >= 400) {
                    onError("Spotify ответил HTTP $status (${request.url?.host.orEmpty()})")
                }
            }
        }
    }

    private class SpotifyAuthJsBridge(
        private val onTokenCaptured: (bearer: String?, clientToken: String?) -> Unit,
    ) {
        @JavascriptInterface
        fun onToken(bearer: String?, clientToken: String?) {
            onTokenCaptured(bearer, clientToken)
        }
    }

    companion object {
        private const val SPOTIFY_LOGIN_URL =
            "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
        private const val JS_BRIDGE_NAME = "__ponifySpotifyAuth"
        private const val SP_DC_ONLY_FALLBACK_DELAY_MS = 2500L
        private const val MIN_BEARER_LENGTH = 20

        internal fun isSpotifyHost(url: String): Boolean {
            val uri = runCatching { URI(url.substringBefore('?').substringBefore('#')) }.getOrNull() ?: return false
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) &&
                (host == "spotify.com" || host.endsWith(".spotify.com"))
        }

        internal fun isOpenSpotifyHost(url: String): Boolean {
            val uri = runCatching { URI(url.substringBefore('?').substringBefore('#')) }.getOrNull() ?: return false
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) && host == "open.spotify.com"
        }

        private fun readSpDcCookie(jar: CookieManager, fallbackUrl: String?): String? {
            val candidates = buildList {
                add("https://open.spotify.com")
                if (fallbackUrl != null && isSpotifyHost(fallbackUrl)) {
                    add(fallbackUrl)
                }
            }
            for (site in candidates) {
                val cookies = jar.getCookie(site) ?: continue
                for (part in cookies.split(';')) {
                    val trimmed = part.trim()
                    if (trimmed.startsWith("sp_dc=")) {
                        val value = trimmed.substringAfter("sp_dc=").trim()
                        if (value.isNotEmpty()) return value
                    }
                }
            }
            return null
        }

        private const val AUTH_HOOK_JS: String = """
(function() {
  if (window.__ponifySpotifyHooked) return;
  window.__ponifySpotifyHooked = true;

  var bridge = window.__ponifySpotifyAuth;
  if (!bridge || typeof bridge.onToken !== 'function') return;

  var lastBearer = null;
  var lastClientToken = null;

  function isSpotifyUrl(rawUrl) {
    if (!rawUrl) return true;
    try {
      var u = new URL(String(rawUrl), window.location.href);
      var h = u.hostname.toLowerCase();
      return h === 'spotify.com' || h.endsWith('.spotify.com');
    } catch (e) {
      return false;
    }
  }

  function report(bearer, clientToken) {
    if (clientToken) lastClientToken = String(clientToken);
    if (bearer && /^Bearer\s+\S+/i.test(String(bearer))) {
      lastBearer = String(bearer);
    }
    if (lastBearer) {
      try {
        bridge.onToken(lastBearer, lastClientToken);
      } catch (e) {}
    }
  }

  function readHeaderMap(headersLike) {
    var out = { auth: null, clientToken: null };
    if (!headersLike) return out;
    try {
      if (typeof Headers !== 'undefined' && headersLike instanceof Headers) {
        out.auth = headersLike.get('authorization');
        out.clientToken = headersLike.get('client-token');
      } else if (Array.isArray(headersLike)) {
        for (var i = 0; i < headersLike.length; i++) {
          var pair = headersLike[i];
          if (!pair || pair.length < 2) continue;
          var k = String(pair[0]).toLowerCase();
          if (k === 'authorization') out.auth = pair[1];
          else if (k === 'client-token') out.clientToken = pair[1];
        }
      } else if (typeof headersLike === 'object') {
        var keys = Object.keys(headersLike);
        for (var j = 0; j < keys.length; j++) {
          var key = keys[j];
          var lk = key.toLowerCase();
          if (lk === 'authorization') out.auth = headersLike[key];
          else if (lk === 'client-token') out.clientToken = headersLike[key];
        }
      }
    } catch (e) {}
    return out;
  }

  var origFetch = window.fetch;
  if (typeof origFetch === 'function') {
    window.fetch = function(input, init) {
      try {
        var url = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
        if (isSpotifyUrl(url)) {
          if (input && input.headers) {
            var reqH = readHeaderMap(input.headers);
            if (reqH.auth || reqH.clientToken) report(reqH.auth, reqH.clientToken);
          }
          if (init && init.headers) {
            var initH = readHeaderMap(init.headers);
            if (initH.auth || initH.clientToken) report(initH.auth, initH.clientToken);
          }
        }
      } catch (e) {}
      return origFetch.apply(this, arguments);
    };
  }

  var origOpen = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function(method, url) {
    try {
      this.__ponifySpotifyTarget = isSpotifyUrl(url);
    } catch (e) {
      this.__ponifySpotifyTarget = false;
    }
    return origOpen.apply(this, arguments);
  };

  var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
  XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
    try {
      if (this.__ponifySpotifyTarget === true && name) {
        var lower = String(name).toLowerCase();
        if (lower === 'authorization') report(value, null);
        else if (lower === 'client-token') report(null, value);
      }
    } catch (e) {}
    return origSetHeader.apply(this, arguments);
  };
})();
"""
    }
}
