@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.varuna.rustify.ui.spotik

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.varuna.rustify.ui.PlatformBackHandler
import com.varuna.rustify.ui.resources.Res
import com.varuna.rustify.ui.resources.ponify_import_provider_deezer
import com.varuna.rustify.ui.resources.ponify_import_provider_spotify
import com.varuna.rustify.ui.resources.ponify_import_provider_yandex
import com.varuna.rustify.ui.resources.ponify_webview_cancel
import com.varuna.rustify.ui.resources.ponify_webview_missing_body
import com.varuna.rustify.ui.resources.ponify_webview_missing_title_fmt
import com.varuna.rustify.ui.resources.ponify_webview_render_gone
import com.varuna.rustify.ui.resources.ponify_webview_retry
import com.varuna.rustify.ui.resources.ponify_webview_ssl_error_fmt
import com.varuna.rustify.webplayer.WebUserAgents
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import org.jetbrains.compose.resources.stringResource

actual val ponifySupportsInAppWebView: Boolean = true

interface PonifyWebViewLoginStrategy {
    val service: PonifyExternalService
    val title: String
    val profileName: String
    val loginUrl: String
    val hintText: String?
    val cleanupDomains: List<String>

    fun configure(
        view: WebView,
        jar: CookieManager,
        onCapture: (PonifyExternalAuthResult) -> Unit,
        onError: (String) -> Unit,
    ): WebViewClient
}

object PonifyWebViewStrategies {
    private val strategies = ConcurrentHashMap<PonifyExternalService, PonifyWebViewLoginStrategy>()

    init {
        register(SpotifyWebViewStrategy())
        register(YandexWebViewStrategy())
        register(DeezerWebViewStrategy())
    }

    fun register(strategy: PonifyWebViewLoginStrategy) {
        strategies[strategy.service] = strategy
    }

    fun get(service: PonifyExternalService): PonifyWebViewLoginStrategy? = strategies[service]
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PonifyServiceLoginWebView(
    service: PonifyExternalService,
    onAuthSuccess: (PonifyExternalAuthResult) -> Unit,
    onCancel: () -> Unit,
) {
    val currentOnAuthSuccess by rememberUpdatedState(onAuthSuccess)
    val currentOnCancel by rememberUpdatedState(onCancel)

    PlatformBackHandler(enabled = true) { currentOnCancel() }

    val strategy = PonifyWebViewStrategies.get(service)
    if (strategy == null) {
        MissingStrategyScreen(
            service = service,
            onCancel = { currentOnCancel() },
        )
        return
    }

    val cancelLabel = stringResource(Res.string.ponify_webview_cancel)
    val retryLabel = stringResource(Res.string.ponify_webview_retry)
    val renderGoneMessage = stringResource(Res.string.ponify_webview_render_gone)
    val sslErrorTemplate = stringResource(Res.string.ponify_webview_ssl_error_fmt, "__ERR__")

    key(service, strategy) {
        var loadProgress by remember { mutableIntStateOf(0) }
        var failure by remember { mutableStateOf<String?>(null) }
        var webView by remember { mutableStateOf<WebView?>(null) }
        var safeChromeClient by remember { mutableStateOf<SafeWebChromeClient?>(null) }
        val captured = remember { AtomicBoolean(false) }
        val disposed = remember { AtomicBoolean(false) }

        DisposableEffect(Unit) {
            onDispose {
                disposed.set(true)
                safeChromeClient?.destroyAllPopups()
                safeChromeClient = null
                webView?.let { view ->
                    cleanupWebView(view, strategy.cleanupDomains)
                    view.destroy()
                }
                webView = null
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding(),
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { currentOnCancel() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = cancelLabel,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = strategy.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val hint = strategy.hintText
                            if (!hint.isNullOrBlank()) {
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                AnimatedVisibility(visible = failure != null) {
                    val message = failure.orEmpty()
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    failure = null
                                    if (!captured.get()) {
                                        webView?.loadUrl(strategy.loginUrl)
                                    }
                                },
                            ) {
                                Text(
                                    text = retryLabel,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            applyIsolatedProfile(this, strategy.profileName)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            presentAsChrome(this)

                            val jar = jarOf(this)
                            jar.setAcceptCookie(true)
                            jar.setAcceptThirdPartyCookies(this, true)

                            val chrome = SafeWebChromeClient(
                                onProgress = { newProgress ->
                                    if (!disposed.get()) {
                                        loadProgress = newProgress
                                    }
                                },
                                isActive = { !disposed.get() && !captured.get() },
                            )
                            safeChromeClient = chrome
                            webChromeClient = chrome

                            val self = this
                            val reportError: (String) -> Unit = { reason ->
                                self.post {
                                    if (!disposed.get() && !captured.get()) {
                                        failure = reason
                                    }
                                }
                            }
                            val delegate = strategy.configure(
                                view = self,
                                jar = jar,
                                onCapture = { result ->
                                    if (!disposed.get() && captured.compareAndSet(false, true)) {
                                        self.post {
                                            if (disposed.get()) return@post
                                            cleanupWebView(self, strategy.cleanupDomains)
                                            currentOnAuthSuccess(result)
                                        }
                                    }
                                },
                                onError = reportError,
                            )
                            webViewClient = SafeWebViewClientDelegate(
                                delegate = delegate,
                                onError = reportError,
                                sslErrorMessage = { code -> sslErrorTemplate.replace("__ERR__", code) },
                                renderGoneMessage = renderGoneMessage,
                            )

                            loadUrl(strategy.loginUrl)
                            webView = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MissingStrategyScreen(
    service: PonifyExternalService,
    onCancel: () -> Unit,
) {
    val label = when (service) {
        PonifyExternalService.SPOTIFY -> stringResource(Res.string.ponify_import_provider_spotify)
        PonifyExternalService.YANDEX -> stringResource(Res.string.ponify_import_provider_yandex)
        PonifyExternalService.DEEZER -> stringResource(Res.string.ponify_import_provider_deezer)
    }
    val cancelLabel = stringResource(Res.string.ponify_webview_cancel)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = cancelLabel,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = stringResource(Res.string.ponify_webview_missing_title_fmt, label),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(Res.string.ponify_webview_missing_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(
                            onClick = onCancel,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(cancelLabel)
                        }
                    }
                }
            }
        }
    }
}

private fun hasProfiles(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

@SuppressLint("RequiresFeature")
private fun applyIsolatedProfile(view: WebView, profileName: String) {
    if (hasProfiles()) {
        ProfileStore.getInstance().getOrCreateProfile(profileName)
        WebViewCompat.setProfile(view, profileName)
    }
}

@SuppressLint("RequiresFeature")
private fun jarOf(view: WebView): CookieManager =
    if (hasProfiles()) WebViewCompat.getProfile(view).cookieManager else CookieManager.getInstance()

private class SafeWebChromeClient(
    private val onProgress: (Int) -> Unit,
    private val isActive: () -> Boolean,
) : WebChromeClient() {
    private val activePopups: MutableSet<WebView> =
        Collections.newSetFromMap(ConcurrentHashMap())

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        onProgress(newProgress)
    }

    override fun onCloseWindow(window: WebView?) {
        if (window != null) {
            destroyPopup(window)
        }
    }

    fun destroyAllPopups() {
        val snapshot = activePopups.toList()
        activePopups.clear()
        for (popup in snapshot) {
            runCatching {
                popup.stopLoading()
                popup.destroy()
            }
        }
    }

    private fun destroyPopup(popup: WebView) {
        if (!activePopups.remove(popup)) return
        popup.post {
            runCatching {
                popup.stopLoading()
                popup.destroy()
            }
        }
    }

    override fun onCreateWindow(
        mainView: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
    ): Boolean {
        val targetMain = mainView ?: return false
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
        val popupDestroyed = AtomicBoolean(false)
        val popup = WebView(targetMain.context).apply {
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                private fun handlePopupUrl(popupView: WebView?, rawUrl: String?): Boolean {
                    if (rawUrl != null && rawUrl.startsWith("https://", ignoreCase = true) && isActive()) {
                        targetMain.post {
                            if (isActive()) {
                                targetMain.loadUrl(rawUrl)
                            }
                        }
                    }
                    if (popupDestroyed.compareAndSet(false, true) && popupView != null) {
                        destroyPopup(popupView)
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
        activePopups.add(popup)
        transport.webView = popup
        resultMsg.sendToTarget()
        return true
    }
}

private class SafeWebViewClientDelegate(
    private val delegate: WebViewClient,
    private val onError: (String) -> Unit,
    private val sslErrorMessage: (String) -> String,
    private val renderGoneMessage: String,
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
        delegate.shouldOverrideUrlLoading(view, request)

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean =
        delegate.shouldOverrideUrlLoading(view, url)

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?,
    ): WebResourceResponse? = delegate.shouldInterceptRequest(view, request)

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        delegate.onPageStarted(view, url, favicon)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        delegate.onPageFinished(view, url)
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        delegate.doUpdateVisitedHistory(view, url, isReload)
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        delegate.onPageCommitVisible(view, url)
    }

    override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?,
    ) {
        delegate.onReceivedError(view, request, error)
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?,
    ) {
        delegate.onReceivedHttpError(view, request, errorResponse)
    }

    override fun onReceivedSslError(
        view: WebView?,
        handler: SslErrorHandler?,
        error: SslError?,
    ) {
        handler?.cancel()
        onError(sslErrorMessage(error?.primaryError?.toString().orEmpty()))
    }

    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?,
    ): Boolean {
        onError(renderGoneMessage)
        return true
    }
}

private fun cleanupWebView(view: WebView, cleanupDomains: List<String>) {
    view.stopLoading()
    view.clearCache(true)
    view.clearHistory()
    view.clearFormData()
    clearProfileWebStorage(view)
    forgetCookies(jarOf(view), cleanupDomains)
}

@SuppressLint("RequiresFeature")
private fun clearProfileWebStorage(view: WebView) {
    if (!hasProfiles()) return
    runCatching { WebViewCompat.getProfile(view).webStorage.deleteAllData() }
        .onFailure { android.util.Log.w("PonifyLoginWebView", "failed to clear profile webStorage") }
}

private fun forgetCookies(jar: CookieManager, cleanupDomains: List<String>) {
    if (hasProfiles()) {
        jar.removeAllCookies(null)
    } else {
        for (rawDomain in cleanupDomains) {
            val host = rawDomain
                .trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .removePrefix(".")
                .lowercase()
            if (host.isEmpty()) continue
            val site = "https://$host"
            val names = jar.getCookie(site)
                ?.split(';')
                ?.map { it.substringBefore('=').trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            for (name in names) {
                jar.setCookie(site, "$name=; Max-Age=0; Path=/; Secure")
                jar.setCookie(site, "$name=; Max-Age=0; Path=/; Secure; Domain=.$host")
            }
        }
    }
    jar.flush()
}

@SuppressLint("RequiresFeature")
fun presentAsChrome(view: WebView) {
    val systemUa = view.settings.userAgentString
    view.settings.userAgentString = WebUserAgents.chromeAndroid(systemUa)
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
        android.util.Log.w("PonifyLoginWebView", "client hints unsupported on this WebView")
        return
    }
    val major = WebUserAgents.chromeMajor(systemUa)
    val full = WebViewCompat.getCurrentWebViewPackage(view.context)?.versionName
        ?.takeIf { it.startsWith("$major.") } ?: "$major.0.0.0"
    fun brand(name: String, version: String, fullVersion: String) =
        UserAgentMetadata.BrandVersion.Builder()
            .setBrand(name)
            .setMajorVersion(version)
            .setFullVersion(fullVersion)
            .build()
    val metadata = UserAgentMetadata.Builder()
        .setBrandVersionList(
            listOf(
                brand("Chromium", major, full),
                brand("Not.A/Brand", "24", "24.0.0.0"),
                brand("Google Chrome", major, full),
            ),
        )
        .setFullVersion(full)
        .setPlatform("Android")
        .setPlatformVersion(Build.VERSION.RELEASE ?: "")
        .setMobile(WebUserAgents.isPhone(systemUa))
        .build()
    runCatching { WebSettingsCompat.setUserAgentMetadata(view.settings, metadata) }
        .onFailure { android.util.Log.w("PonifyLoginWebView", "failed to apply client hints") }
}
