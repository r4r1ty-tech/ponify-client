package com.varuna.rustify.ui.spotik

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicBoolean

class DeezerWebViewStrategy : PonifyWebViewLoginStrategy {
    override val service: PonifyExternalService = PonifyExternalService.DEEZER
    override val title: String = "Вход в Deezer"
    override val profileName: String = "ponify-import-deezer"
    override val loginUrl: String = "https://www.deezer.com/login"
    override val hintText: String =
        "Если Deezer не открывается из РФ или бесконечно проверяет браузер, включите VPN или вставьте cookie arl вручную."
    override val cleanupDomains: List<String> = listOf(
        "https://www.deezer.com",
        "https://deezer.com",
    )

    override fun configure(
        view: WebView,
        jar: CookieManager,
        onCapture: (PonifyExternalAuthResult) -> Unit,
        onError: (String) -> Unit,
    ): WebViewClient {
        presentAsChrome(view)
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = true

        val captured = AtomicBoolean(false)

        fun tryCapture(url: String?) {
            if (captured.get() || !isDeezerUrl(url)) return
            jar.flush()
            val arl = extractArlCookie(jar.getCookie("https://www.deezer.com/"))
                ?: extractArlCookie(jar.getCookie("https://deezer.com/"))
                ?: return
            if (captured.compareAndSet(false, true)) {
                onCapture(PonifyExternalAuthResult.Deezer(arl))
            }
        }

        return object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                tryCapture(url)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                tryCapture(url)
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                tryCapture(url)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true && isDeezerUrl(request.url?.toString())) {
                    val desc = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: "сетевая ошибка"
                    onError("Не удалось загрузить Deezer ($desc). Включите VPN или вставьте cookie arl вручную.")
                }
            }
        }
    }

    private fun isDeezerUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(rawUrl).host?.lowercase() }.getOrNull() ?: return false
        return host == "deezer.com" || host.endsWith(".deezer.com")
    }

    private fun extractArlCookie(cookieHeader: String?): String? {
        if (cookieHeader.isNullOrBlank()) return null
        for (part in cookieHeader.split(';')) {
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx <= 0) continue
            val name = trimmed.substring(0, eqIdx).trim()
            if (!name.equals("arl", ignoreCase = true)) continue
            val value = trimmed.substring(eqIdx + 1).trim()
            if (value.length >= MIN_ARL_LENGTH &&
                !value.equals("null", ignoreCase = true) &&
                !value.equals("deleted", ignoreCase = true)
            ) {
                return value
            }
        }
        return null
    }

    private companion object {
        const val MIN_ARL_LENGTH = 64
    }
}
