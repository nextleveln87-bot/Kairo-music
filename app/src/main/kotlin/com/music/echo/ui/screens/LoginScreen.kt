package echo.music.iad1tya.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Message
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.music.innertube.YouTube
import com.music.innertube.models.AccountInfo
import com.music.innertube.utils.hasYouTubeAuthCookie
import com.music.innertube.utils.parseCookieString
import echo.music.iad1tya.LocalPlayerAwareWindowInsets
import echo.music.iad1tya.R
import echo.music.iad1tya.constants.AccountChannelHandleKey
import echo.music.iad1tya.constants.AccountEmailKey
import echo.music.iad1tya.constants.AccountNameKey
import echo.music.iad1tya.constants.DataSyncIdKey
import echo.music.iad1tya.constants.InnerTubeCookieKey
import echo.music.iad1tya.constants.LastFullSyncKey
import echo.music.iad1tya.constants.SavedAccountsKey
import echo.music.iad1tya.constants.VisitorDataKey
import echo.music.iad1tya.models.AccountData
import echo.music.iad1tya.ui.component.IconButton
import echo.music.iad1tya.ui.utils.backToMain
import echo.music.iad1tya.utils.dataStore
import echo.music.iad1tya.utils.resetAuthWebViewSession
import kotlin.coroutines.resume
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

private val ALLOWED_LOGIN_HOSTS_REGEX =
  Regex(
    """(^|\.)(google|youtube|gstatic|googleusercontent|googleapis|googlevideo)\.[a-z.]+$|^g\.co$""",
    RegexOption.IGNORE_CASE,
  )

private val AUTHENTICATED_YOUTUBE_HOSTS =
  setOf("music.youtube.com", "www.youtube.com", "m.youtube.com")

private const val YOUTUBE_LOGIN_URL =
  "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

private fun isAllowedLoginHost(host: String): Boolean {
  if (host.isEmpty()) return false
  return ALLOWED_LOGIN_HOSTS_REGEX.containsMatchIn(host)
}

private fun isYouTubeCookieHost(host: String?): Boolean {
  if (host.isNullOrBlank()) return false
  return host.equals("youtube.com", ignoreCase = true) ||
    host.endsWith(".youtube.com", ignoreCase = true)
}

internal fun hasAuthenticatedYouTubeLoginCookie(
  url: String?,
  cookie: String?,
): Boolean {
  val uri = url?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return false
  val host = uri.host?.lowercase().orEmpty()
  if (!uri.scheme.equals("https", ignoreCase = true) || host !in AUTHENTICATED_YOUTUBE_HOSTS) {
    return false
  }
  return hasYouTubeAuthCookie(cookie)
}

internal fun mergeCookieStrings(vararg rawCookies: String?): String {
  val merged = linkedMapOf<String, String>()
  rawCookies.forEach { raw ->
    if (raw.isNullOrBlank()) return@forEach
    parseCookieString(raw).forEach { (key, value) ->
      if (key.isNotBlank() && value.isNotBlank()) {
        merged[key] = value
      }
    }
  }
  return merged.entries.joinToString("; ") { (key, value) -> "$key=$value" }
}

private fun readMergedYouTubeCookies(
  cookieManager: CookieManager,
  currentUrl: String?,
): String {
  cookieManager.flush()
  val urlHost = currentUrl?.let { runCatching { java.net.URI(it).host }.getOrNull() }
  val urlCookie =
    currentUrl
      ?.takeIf { it.isNotBlank() && isYouTubeCookieHost(urlHost) }
      ?.let {
        cookieManager.getCookie(it)
      }
  return mergeCookieStrings(
    cookieManager.getCookie("https://youtube.com"),
    cookieManager.getCookie("https://www.youtube.com"),
    cookieManager.getCookie("https://music.youtube.com"),
    cookieManager.getCookie("https://m.youtube.com"),
    urlCookie,
  )
}

private suspend fun WebView.evaluateJsString(script: String): String? =
  suspendCancellableCoroutine { continuation ->
    evaluateJavascript(script) { value ->
      val unquoted = value?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "null" }
      if (continuation.isActive) {
        continuation.resume(unquoted)
      }
    }
  }

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
private fun WebView.configureGoogleAuthWebView(context: Context) {
  settings.apply {
    javaScriptEnabled = true
    domStorageEnabled = true
    databaseEnabled = true
    javaScriptCanOpenWindowsAutomatically = true
    setSupportMultipleWindows(true)
    allowFileAccess = false
    allowContentAccess = false
    setSupportZoom(true)
    builtInZoomControls = true
    displayZoomControls = false
    loadWithOverviewMode = true
    useWideViewPort = true
    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

    // Strip embedded-WebView markers and X-Requested-With so Google email/password, 2FA, and prompt
    // flows do not reject the session as an insecure embedded browser.
    val defaultUa = userAgentString ?: WebSettings.getDefaultUserAgent(context)
    userAgentString = defaultUa.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
      WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
    }
  }
}

private fun WebView.destroyAuthWebView() {
  stopLoading()
  loadUrl("about:blank")
  (parent as? ViewGroup)?.removeView(this)
  destroy()
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class, DelicateCoroutinesApi::class)
@Composable
fun LoginScreen(navController: NavController) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var hasCompletedLogin by remember { mutableStateOf(false) }
  var isValidatingLogin by remember { mutableStateOf(false) }
  var webViewReady by remember { mutableStateOf(false) }
  var pendingVisitorData by remember { mutableStateOf("") }
  var pendingDataSyncId by remember { mutableStateOf("") }

  var activeWebView by remember { mutableStateOf<WebView?>(null) }
  var primaryWebView by remember { mutableStateOf<WebView?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      activeWebView?.takeIf { it !== primaryWebView }?.destroyAuthWebView()
      primaryWebView?.destroyAuthWebView()
      activeWebView = null
      primaryWebView = null
    }
  }

  fun processSuccessfulAuth(
    capturedCookie: String,
    capturedVisitorData: String,
    capturedDataSyncId: String,
  ) {
    if (hasCompletedLogin || isValidatingLogin) return
    isValidatingLogin = true

    coroutineScope.launch {
      val prevCookie = YouTube.cookie
      val prevVisitorData = YouTube.visitorData
      val prevDataSyncId = YouTube.dataSyncId

      val verifiedAccount =
        withContext(NonCancellable + Dispatchers.IO) {
          YouTube.cookie = capturedCookie
          YouTube.dataSyncId = capturedDataSyncId.ifBlank { null }
          YouTube.visitorData = capturedVisitorData.ifBlank { null }

          Timber.d("Login: YouTube object initialized, validating...")
          var accountResult = YouTube.accountInfo()
          if (accountResult.isFailure) {
            delay(400)
            accountResult = YouTube.accountInfo()
          }

          val resolvedAccount = accountResult.getOrElse { error ->
            // Accounts without an initialized public YouTube channel header can omit
            // activeAccountHeaderRenderer while still having an authenticated YTM library.
            if (YouTube.library("FEmusic_liked_playlists").isSuccess) {
              Timber.w(
                error,
                "Login: accountInfo unavailable, verified session via YouTube library fallback",
              )
              AccountInfo(
                name = "YouTube Music",
                email = null,
                channelHandle = null,
                thumbnailUrl = null,
              )
            } else {
              Timber.e(error, "Login: Authentication validation failed")
              return@withContext null
            }
          }

          context.dataStore.edit { settings ->
            val finalVisitorData = capturedVisitorData.ifBlank {
              settings[VisitorDataKey].orEmpty()
            }
            val finalDataSyncId = capturedDataSyncId.ifBlank { settings[DataSyncIdKey].orEmpty() }
            settings[VisitorDataKey] = finalVisitorData
            settings[DataSyncIdKey] = finalDataSyncId
            settings[InnerTubeCookieKey] = capturedCookie
            settings[AccountNameKey] = resolvedAccount.name
            settings[AccountEmailKey] = resolvedAccount.email.orEmpty()
            settings[AccountChannelHandleKey] = resolvedAccount.channelHandle.orEmpty()
            settings.remove(LastFullSyncKey)

            val accounts = runCatching {
              Json.decodeFromString<List<AccountData>>(settings[SavedAccountsKey] ?: "[]")
            }
              .getOrDefault(emptyList())
              .toMutableList()
            accounts.removeAll { acc -> acc.name == resolvedAccount.name }
            accounts.add(
              AccountData(
                name = resolvedAccount.name,
                email = resolvedAccount.email.orEmpty(),
                channelHandle = resolvedAccount.channelHandle.orEmpty(),
                cookie = capturedCookie,
                visitorData = finalVisitorData,
                dataSyncId = finalDataSyncId,
                avatarUrl = resolvedAccount.thumbnailUrl.orEmpty(),
              ),
            )
            settings[SavedAccountsKey] = Json.encodeToString(accounts)
          }

          resolvedAccount
        }

      if (verifiedAccount != null) {
        hasCompletedLogin = true
        CookieManager.getInstance().flush()
        Timber.d("Login: Successfully logged in as ${verifiedAccount.name}, navigating back...")

        activeWebView?.takeIf { w -> w !== primaryWebView }?.destroyAuthWebView()
        primaryWebView?.apply {
          stopLoading()
          clearHistory()
          clearCache(true)
          clearFormData()
        }

        android.widget.Toast.makeText(
            context,
            "Logged in as ${verifiedAccount.name}",
            android.widget.Toast.LENGTH_SHORT,
          )
          .show()

        if (!navController.navigateUp()) {
          navController.backToMain()
        }
      } else {
        YouTube.cookie = prevCookie
        YouTube.dataSyncId = prevDataSyncId
        YouTube.visitorData = prevVisitorData
        isValidatingLogin = false
        android.widget.Toast.makeText(
            context,
            "Could not verify this Google account. Please try signing in again.",
            android.widget.Toast.LENGTH_LONG,
          )
          .show()
      }
    }
  }

  fun captureAuthenticatedSession(
    view: WebView?,
    url: String?,
    maxAttempts: Int = 1,
  ) {
    val targetView = view ?: return
    val currentUrl = url ?: targetView.url ?: return
    if (!webViewReady || hasCompletedLogin || isValidatingLogin) return

    val parsedUri = runCatching { java.net.URI(currentUrl) }.getOrNull() ?: return
    val isYouTubeHost =
      parsedUri.scheme.equals("https", ignoreCase = true) && isYouTubeCookieHost(parsedUri.host)
    if (!isYouTubeHost) return

    coroutineScope.launch {
      val jsVisitor =
        targetView.evaluateJsString(
          "(function() { return (window.yt && window.yt.config_ && window.yt.config_.VISITOR_DATA) || (window.ytcfg && window.ytcfg.get && window.ytcfg.get('VISITOR_DATA')) || ''; })();",
        )
      if (!jsVisitor.isNullOrBlank()) {
        pendingVisitorData = jsVisitor
      }

      val jsDataSync =
        targetView
          .evaluateJsString(
            "(function() { return (window.yt && window.yt.config_ && window.yt.config_.DATASYNC_ID) || (window.ytcfg && window.ytcfg.get && window.ytcfg.get('DATASYNC_ID')) || ''; })();",
          )
          ?.substringBefore("||")
          ?.takeIf { it.isNotBlank() }
      if (!jsDataSync.isNullOrBlank()) {
        pendingDataSyncId = jsDataSync
      }

      if (hasCompletedLogin || isValidatingLogin) return@launch

      val cookieManager = CookieManager.getInstance()
      var effectiveCookie = readMergedYouTubeCookies(cookieManager, currentUrl)
      var attempt = 1
      while (
        !hasAuthenticatedYouTubeLoginCookie(currentUrl, effectiveCookie) && attempt < maxAttempts
      ) {
        delay(250)
        attempt++
        effectiveCookie = readMergedYouTubeCookies(cookieManager, currentUrl)
      }

      if (
        hasAuthenticatedYouTubeLoginCookie(currentUrl, effectiveCookie) &&
          !hasCompletedLogin &&
          !isValidatingLogin
      ) {
        processSuccessfulAuth(
          capturedCookie = effectiveCookie,
          capturedVisitorData = jsVisitor ?: pendingVisitorData,
          capturedDataSyncId = jsDataSync ?: pendingDataSyncId,
        )
      }
    }
  }

  LaunchedEffect(webViewReady, hasCompletedLogin) {
    while (webViewReady && !hasCompletedLogin) {
      delay(500)
      if (!isValidatingLogin && !hasCompletedLogin) {
        val current = activeWebView ?: primaryWebView
        captureAuthenticatedSession(view = current, url = current?.url, maxAttempts = 1)
      }
    }
  }

  fun createClient(): WebViewClient =
    object : WebViewClient() {
      override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
      ): Boolean {
        val url = request.url ?: return false
        val host = url.host?.lowercase().orEmpty()
        val scheme = url.scheme?.lowercase().orEmpty()

        if (scheme != "http" && scheme != "https") {
          val fallback = url.toString().intentBrowserFallbackUrl()
          if (
            fallback != null && isAllowedLoginHost(android.net.Uri.parse(fallback).host.orEmpty())
          ) {
            view.loadUrl(fallback)
            return true
          }
          try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url))
          } catch (e: Exception) {
            Timber.w(e, "Cannot open scheme: $url")
          }
          return true
        }

        if (isAllowedLoginHost(host)) {
          return false
        }

        try {
          context.startActivity(Intent(Intent.ACTION_VIEW, url))
        } catch (e: Exception) {
          Timber.w(e, "Cannot open external URL: $url")
        }
        return true
      }

      override fun onPageCommitVisible(view: WebView, url: String?) {
        captureAuthenticatedSession(view = view, url = url, maxAttempts = 1)
      }

      override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        captureAuthenticatedSession(view = view, url = url, maxAttempts = 1)
      }

      override fun onPageFinished(view: WebView, url: String?) {
        captureAuthenticatedSession(view = view, url = url, maxAttempts = 6)
      }
    }

  AndroidView(
    modifier = Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current).fillMaxSize(),
    factory = { webViewContext ->
      val container = FrameLayout(webViewContext)
      val mainWebView =
        WebView(webViewContext).apply {
          val cookieManager = CookieManager.getInstance()
          cookieManager.setAcceptCookie(true)
          cookieManager.setAcceptThirdPartyCookies(this, true)
          configureGoogleAuthWebView(webViewContext)
          webViewClient = createClient()

          fun closePopupWebViews() {
            for (index in container.childCount - 1 downTo 0) {
              val child = container.getChildAt(index) as? WebView ?: continue
              if (child !== this) {
                child.destroyAuthWebView()
              }
            }
            activeWebView = this
          }

          webChromeClient =
            object : WebChromeClient() {
              override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
              ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                closePopupWebViews()

                val popupWebView =
                  WebView(webViewContext).apply {
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                    configureGoogleAuthWebView(webViewContext)
                    webViewClient = createClient()
                  }
                container.addView(
                  popupWebView,
                  FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  ),
                )
                popupWebView.bringToFront()
                popupWebView.requestFocus()
                activeWebView = popupWebView
                transport.webView = popupWebView
                resultMsg.sendToTarget()
                return true
              }

              override fun onCloseWindow(window: WebView?) {
                val closedUrl = window?.url
                window?.destroyAuthWebView()
                activeWebView = this@apply
                captureAuthenticatedSession(
                  view = this@apply,
                  url = this@apply.url ?: closedUrl,
                  maxAttempts = 4,
                )
              }

              override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                Timber.d(
                  "Login WebView: ${consoleMessage?.message()} [${consoleMessage?.sourceId()}:${consoleMessage?.lineNumber()}]",
                )
                return super.onConsoleMessage(consoleMessage)
              }
            }

          addJavascriptInterface(
            object {
              @JavascriptInterface
              fun onRetrieveVisitorData(newVisitorData: String?) {
                val cleaned = newVisitorData?.takeIf { it.isNotBlank() && it != "null" } ?: return
                coroutineScope.launch(Dispatchers.Main) { pendingVisitorData = cleaned }
              }

              @JavascriptInterface
              fun onRetrieveDataSyncId(newDataSyncId: String?) {
                val cleaned =
                  newDataSyncId?.substringBefore("||")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: return
                coroutineScope.launch(Dispatchers.Main) { pendingDataSyncId = cleaned }
              }
            },
            "Android",
          )

          primaryWebView = this
          activeWebView = this
          resetAuthWebViewSession(
            context = webViewContext,
            webView = this,
            clearCookies = true,
          ) {
            webViewReady = true
            loadUrl(YOUTUBE_LOGIN_URL)
          }
        }
      container.addView(
        mainWebView,
        FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        ),
      )
      container
    },
  )

  TopAppBar(
    title = { Text(stringResource(R.string.login)) },
    navigationIcon = {
      IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
      }
    },
  )

  BackHandler(enabled = activeWebView?.canGoBack() == true) { activeWebView?.goBack() }
}
