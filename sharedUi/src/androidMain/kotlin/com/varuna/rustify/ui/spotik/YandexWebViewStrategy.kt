package com.varuna.rustify.ui.spotik

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicBoolean

class YandexWebViewStrategy : PonifyWebViewLoginStrategy {
    override val service: PonifyExternalService = PonifyExternalService.YANDEX
    override val title: String = "Яндекс Музыка"
    override val profileName: String = "ponify-import-yandex"
    override val loginUrl: String = LOGIN_URL
    override val hintText: String = "Если включён вход по Passkey, выберите вход по паролю или SMS."
    override val cleanupDomains: List<String> = listOf(
        "https://oauth.yandex.ru",
        "https://passport.yandex.ru",
        "https://music.yandex.ru",
        "https://yandex.ru",
    )

    override fun configure(
        view: WebView,
        jar: CookieManager,
        onCapture: (PonifyExternalAuthResult) -> Unit,
        onError: (String) -> Unit,
    ): WebViewClient {
        presentAsChrome(view)
        val captured = AtomicBoolean(false)
        val errorReported = AtomicBoolean(false)

        fun tryCapture(rawUrl: String?): Boolean {
            if (rawUrl.isNullOrBlank()) return false
            val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (uri.userInfo != null) return false
            if (!uri.host.equals(REDIRECT_HOST, ignoreCase = true)) return false

            val fragment = uri.encodedFragment ?: return false
            val token = extractFragmentParam(fragment, "access_token")
                ?.takeIf { it.isNotBlank() && it.none { ch -> ch.isWhitespace() || ch.code < 0x20 || ch.code == 0x7F } }
            if (token != null) {
                if (captured.compareAndSet(false, true)) {
                    onCapture(PonifyExternalAuthResult.Yandex(accessToken = token))
                }
                return true
            }

            val rawErrorCode = extractFragmentParam(fragment, "error")
            if (!rawErrorCode.isNullOrBlank() && !captured.get()) {
                val safeCode = rawErrorCode
                    .filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' }
                    .take(64)
                    .ifEmpty { "unknown_error" }
                if (errorReported.compareAndSet(false, true)) {
                    onError("Вход через Яндекс отменён или завершился ошибкой ($safeCode).")
                }
                return true
            }
            return false
        }

        return object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (tryCapture(url)) {
                    view?.stopLoading()
                    return true
                }
                return !isAllowedUrl(url)
            }

            @Deprecated("Deprecated in Java")
            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url.isNullOrBlank()) return false
                if (tryCapture(url)) {
                    view?.stopLoading()
                    return true
                }
                return !isAllowedUrl(url)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (tryCapture(url)) {
                    view?.stopLoading()
                    return
                }
                super.onPageStarted(view, url, favicon)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (tryCapture(url)) {
                    view?.stopLoading()
                    return
                }
                super.doUpdateVisitedHistory(view, url, isReload)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true && !captured.get()) {
                    val desc = error?.description?.toString().orEmpty().ifBlank { "ошибка загрузки страницы" }
                    onError("Не удалось загрузить страницу входа Яндекс: $desc")
                }
            }
        }
    }

    private fun isAllowedUrl(rawUrl: String): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank()) return false
        return ALLOWED_DOMAINS.any { domain -> host == domain || host.endsWith(".$domain") }
    }

    private fun extractFragmentParam(fragment: String, name: String): String? {
        for (part in fragment.split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val key = runCatching { Uri.decode(part.substring(0, eq)) }.getOrNull() ?: continue
            if (key == name) {
                return runCatching { Uri.decode(part.substring(eq + 1)).trim() }.getOrNull()
            }
        }
        return null
    }

    companion object {
        const val LOGIN_URL =
            "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"
        private const val REDIRECT_HOST = "music.yandex.ru"
        private val ALLOWED_DOMAINS = listOf(
            "yandex.ru",
            "yandex.net",
            "yastatic.net",
            "yandex.com",
        )
    }
}
