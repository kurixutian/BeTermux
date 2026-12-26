package com.termux.app.activities

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.features.LocalhostServerManager
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpBackground
import com.betermux.theme.WarpDropdownMenu
import com.betermux.theme.WarpRadius
import com.betermux.theme.WarpSwitch
import com.betermux.theme.warpSurface
import com.termux.BuildConfig
import com.termux.app.activities.browser.ConsoleLogBuffer
import com.termux.app.activities.browser.ConsoleLogEntry
import com.termux.app.activities.browser.ConsoleLogSeverity
import com.termux.app.activities.browser.MAX_CONSOLE_LOGS
import com.termux.app.activities.browser.isAllowedExternalScheme
import com.termux.app.activities.browser.isPrivateOrLoopbackIpv4
import com.termux.app.activities.browser.sanitizeIntentFallbackUrl
import com.termux.app.activities.browser.shouldAllowFileAccess
import com.termux.app.activities.browser.shouldAttachDevToolsBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.BiConsumer
import java.util.function.Consumer

data class HistoryEntry(
    val title: String,
    val url: String,
    val timestamp: Long
)

private const val PREFS_BROWSER = "betermux_dev_browser"
private const val PREF_KEY_HISTORY = "history_json"
private const val PREF_KEY_DESKTOP_DEFAULT = "desktop_default"
private const val PREF_KEY_JS_ENABLED = "js_enabled"
private const val PREF_KEY_DOM_STORAGE = "dom_storage"
private const val PREF_KEY_PAGE_ZOOM = "page_zoom"
private const val PREF_KEY_AD_BLOCK = "ad_block_enabled"

private object AdBlocker {
    private val BLOCKED_HOSTS = hashSetOf(
        "doubleclick.net", "adservice.google.com", "googlesyndication.com",
        "googleadservices.com", "pagead2.googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adnxs.com", "ads.pubmatic.com",
        "taboola.com", "outbrain.com", "criteo.com", "amazon-adsystem.com",
        "scorecardresearch.com", "moatads.com", "quantserve.com", "chartbeat.com",
        "hotjar.com", "segment.io", "mixpanel.com", "appsflyer.com", "adjust.com",
        "branch.io", "unityads.unity3d.com", "applovin.com", "vungle.com",
        "inmobi.com", "mopub.com", "advertising.com", "bidswitch.net", "casalemedia.com",
        "openx.net", "rubiconproject.com", "yieldmo.com", "zemanta.com", "mgid.com",
        "revcontent.com", "adroll.com", "adsrvr.org", "pubmatic.com", "mediavine.com",
        "adthrive.com", "buysellads.com", "carbonads.com", "propellerads.com",
        "popads.net", "popcash.net", "adsterra.com", "exoclick.com", "trafficjunky.net"
    )

    fun isAdUrl(url: Uri?): Boolean {
        val host = url?.host?.lowercase(Locale.ROOT) ?: return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") return false
        var current = host
        while (current.isNotEmpty()) {
            if (BLOCKED_HOSTS.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot < 0) break
            current = current.substring(dot + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}

private val historyDateFormat by lazy { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
private fun formatHistoryDate(timestamp: Long): String = try {
    historyDateFormat.format(Date(timestamp))
} catch (e: Exception) {
    ""
}

internal fun isLocalDevUrl(urlStr: String?): Boolean {
    if (urlStr.isNullOrBlank()) return false
    return try {
        val uri = java.net.URI(urlStr.trim())
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "http" && scheme != "https") return false
        val rawHost = uri.host ?: return false
        val host = rawHost.removePrefix("[").removeSuffix("]").lowercase(Locale.ROOT)
        host == "localhost" ||
            host == "::1" ||
            host == "10.0.2.2" ||
            (host.endsWith(".local") && host != ".local") ||
            isPrivateOrLoopbackIpv4(host)
    } catch (_: Exception) {
        false
    }
}

private fun loadBrowserHistory(context: Context): MutableList<HistoryEntry> {
    val prefs = context.getSharedPreferences(PREFS_BROWSER, Context.MODE_PRIVATE)
    val jsonStr = prefs.getString(PREF_KEY_HISTORY, null) ?: return mutableListOf()
    return try {
        val arr = JSONArray(jsonStr)
        val list = mutableListOf<HistoryEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                HistoryEntry(
                    title = obj.optString("title", "Untitled"),
                    url = obj.optString("url", ""),
                    timestamp = obj.optLong("timestamp", 0L)
                )
            )
        }
        list
    } catch (e: Exception) {
        mutableListOf()
    }
}

private fun saveBrowserHistory(context: Context, list: List<HistoryEntry>) {
    try {
        val arr = JSONArray()
        for (item in list.take(100)) {
            val obj = JSONObject()
            obj.put("title", item.title)
            obj.put("url", item.url)
            obj.put("timestamp", item.timestamp)
            arr.put(obj)
        }
        val prefs = context.getSharedPreferences(PREFS_BROWSER, Context.MODE_PRIVATE)
        prefs.edit().putString(PREF_KEY_HISTORY, arr.toString()).apply()
    } catch (ignored: Exception) {}
}

data class ElementInfo(
    val tagName: String,
    val selector: String,
    val outerHTML: String,
    val stylesJson: String
)

data class ConsoleLogItem(
    val level: ConsoleMessage.MessageLevel,
    val message: String,
    val sourceId: String,
    val lineNumber: Int
)

class DevBrowserActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startUrl = intent?.dataString
            ?: intent?.getStringExtra("INITIAL_URL")
            ?: "https://www.google.com"
        setContent {
            BeTermuxComposeTheme(this) {
                EmbeddedDevBrowser(
                    initialUrl = startUrl,
                    onClose = { finish() }
                )
            }
        }
    }
}

object DevBrowserBridge {
    @JvmStatic
    fun attachTo(
        composeView: ComposeView,
        context: Context,
        initialUrl: String,
        onTitleChanged: Consumer<String>,
        onLoadingChanged: Consumer<Boolean>,
        onProgressChanged: Consumer<Int>? = null,
        onClose: Runnable,
        onBackStateChanged: BiConsumer<Boolean, Runnable>,
        onReloadProvided: Consumer<Runnable>,
        onLoadUrlProvided: Consumer<Consumer<String>>? = null,
        onOpenLocalhostTab: Runnable? = null,
    ) {
        composeView.setContent {
            BeTermuxComposeTheme(context) {
                EmbeddedDevBrowser(
                    initialUrl = initialUrl.ifBlank { "https://www.google.com" },
                    onTitleChanged = { onTitleChanged.accept(it) },
                    onLoadingChanged = { onLoadingChanged.accept(it) },
                    onProgressChanged = { onProgressChanged?.accept(it) },
                    onClose = { onClose.run() },
                    onBackStateChanged = { canBack, goBack ->
                        onBackStateChanged.accept(canBack, Runnable { goBack() })
                    },
                    onReloadProvided = { reloadFn ->
                        onReloadProvided.accept(Runnable { reloadFn() })
                    },
                    onLoadUrlProvided = { loadFn ->
                        onLoadUrlProvided?.accept(Consumer { url -> loadFn(url) })
                    },
                    onOpenLocalhostTab = onOpenLocalhostTab?.let { r -> { r.run() } },
                )
            }
        }
    }
}

private const val INSPECTOR_JS = """
(function() {
    if (window.__betermux_inspector_installed) return;
    window.__betermux_inspector_installed = true;
    window.__betermux_inspect_mode = false;

    var overlay = document.createElement('div');
    overlay.id = '__betermux_inspect_overlay';
    overlay.style.position = 'absolute';
    overlay.style.boxSizing = 'border-box';
    overlay.style.pointerEvents = 'none';
    overlay.style.border = '2px solid #8B5CF6';
    overlay.style.backgroundColor = 'rgba(139, 92, 246, 0.25)';
    overlay.style.zIndex = '2147483647';
    overlay.style.display = 'none';
    overlay.style.transition = 'all 0.06s ease';
    overlay.style.borderRadius = '3px';
    document.documentElement.appendChild(overlay);

    function updateOverlay(el) {
        if (!el || !el.getBoundingClientRect) return;
        var r = el.getBoundingClientRect();
        var sx = window.pageXOffset || document.documentElement.scrollLeft || 0;
        var sy = window.pageYOffset || document.documentElement.scrollTop || 0;
        overlay.style.left = (r.left + sx) + 'px';
        overlay.style.top = (r.top + sy) + 'px';
        overlay.style.width = r.width + 'px';
        overlay.style.height = r.height + 'px';
        overlay.style.display = 'block';
    }

    window.addEventListener('scroll', function() {
        if (window.__betermux_inspect_mode && window.__betermux_last_el) {
            updateOverlay(window.__betermux_last_el);
        }
    }, true);
    window.addEventListener('resize', function() {
        if (window.__betermux_inspect_mode && window.__betermux_last_el) {
            updateOverlay(window.__betermux_last_el);
        }
    });

    document.addEventListener('click', function(e) {
        if (!window.__betermux_inspect_mode) return;
        e.preventDefault();
        e.stopPropagation();
        var el = e.target;
        if (!el || el === overlay) return;
        window.__betermux_last_el = el;
        updateOverlay(el);

        var outerHTML = el.outerHTML || '';
        var tagName = (el.tagName || '').toLowerCase();
        var id = el.id ? '#' + el.id : '';
        var classes = (typeof el.className === 'string' && el.className.trim()) 
            ? '.' + el.className.trim().split(/\s+/).join('.') : '';
        var selector = tagName + id + classes;

        var cs = window.getComputedStyle(el);
        var styles = {
            display: cs.display,
            width: cs.width,
            height: cs.height,
            color: cs.color,
            backgroundColor: cs.backgroundColor,
            fontSize: cs.fontSize,
            padding: cs.padding,
            margin: cs.margin
        };

        if (window.DevToolsBridge && window.DevToolsBridge.onElementSelected) {
            window.DevToolsBridge.onElementSelected(tagName, selector, outerHTML, JSON.stringify(styles));
        }
    }, true);

    window.__setInspectMode = function(enabled) {
        window.__betermux_inspect_mode = enabled;
        if (!enabled && overlay) overlay.style.display = 'none';
    };
})();
"""

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbeddedDevBrowser(
    initialUrl: String = "https://www.google.com",
    onTitleChanged: ((String) -> Unit)? = null,
    onLoadingChanged: ((Boolean) -> Unit)? = null,
    onProgressChanged: ((Int) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onBackStateChanged: ((Boolean, () -> Unit) -> Unit)? = null,
    onReloadProvided: (((() -> Unit)) -> Unit)? = null,
    onLoadUrlProvided: (((String) -> Unit) -> Unit)? = null,
    onOpenLocalhostTab: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hostView = LocalView.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetMaxHeight = (screenHeight * 0.65f).coerceIn(280.dp, 560.dp)
    val settingsMaxHeight = (screenHeight * 0.8f).coerceIn(280.dp, 680.dp)
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var urlText by remember { mutableStateOf(initialUrl) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val devToolsBridgeState = remember {
        object {
            var attached: Boolean = false
        }
    }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isPageLoading by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isDesktopMode by remember { mutableStateOf(false) }
    val desktopUserAgent = remember {
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
    val mobileUserAgent = remember {
        try {
            val raw = WebSettings.getDefaultUserAgent(context)
                .replace("; wv", "")
                .replace("Version/4.0 ", "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (raw.contains("Chrome/")) raw else
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        } catch (_: Exception) {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
    }
    val googleAuthUserAgent = remember {
        "Mozilla/5.0 (Android 14; Mobile; rv:132.0) Gecko/132.0 Firefox/132.0"
    }

    var inspectMode by remember { mutableStateOf(false) }
    var selectedElement by remember { mutableStateOf<ElementInfo?>(null) }
    var showDevToolsSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val browserPrefs = remember { context.getSharedPreferences(PREFS_BROWSER, Context.MODE_PRIVATE) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    // OAuth / window.open popup WebView overlay preserving window.opener & shared cookies
    var oauthPopupWebView by remember { mutableStateOf<WebView?>(null) }
    var oauthPopupUrl by remember { mutableStateOf("") }
    var oauthPopupTitle by remember { mutableStateOf("Sign in") }
    var oauthPopupProgress by remember { mutableIntStateOf(0) }

    // Localhost server management (long-press any port chip to stop)
    var serverToStop by remember { mutableStateOf<LocalhostServerManager.LocalhostServer?>(null) }

    var defaultDesktopMode by remember {
        mutableStateOf(browserPrefs.getBoolean(PREF_KEY_DESKTOP_DEFAULT, false))
    }
    var jsEnabled by remember {
        mutableStateOf(browserPrefs.getBoolean(PREF_KEY_JS_ENABLED, true))
    }
    var domStorage by remember {
        mutableStateOf(browserPrefs.getBoolean(PREF_KEY_DOM_STORAGE, true))
    }
    var pageZoom by remember {
        mutableIntStateOf(browserPrefs.getInt(PREF_KEY_PAGE_ZOOM, 100).coerceIn(50, 300))
    }
    var adBlockEnabled by remember {
        mutableStateOf(browserPrefs.getBoolean(PREF_KEY_AD_BLOCK, true))
    }
    val adBlockEnabledRef = remember { AtomicBoolean(adBlockEnabled) }
    val blockedAdsCounter = remember { AtomicInteger(0) }
    val blockedAdsSyncPending = remember { AtomicBoolean(false) }
    var blockedAdsCount by remember { mutableIntStateOf(0) }
    val syncBlockedAdsRunnable = remember {
        Runnable {
            blockedAdsSyncPending.set(false)
            blockedAdsCount = blockedAdsCounter.get()
        }
    }
    fun recordBlockedAd() {
        blockedAdsCounter.incrementAndGet()
        if (blockedAdsSyncPending.compareAndSet(false, true)) {
            mainHandler.post(syncBlockedAdsRunnable)
        }
    }
    var showGoogleSignInFallback by remember { mutableStateOf(false) }

    val liveServers = remember { mutableStateListOf<LocalhostServerManager.LocalhostServer>() }
    suspend fun refreshLiveServers() {
        val detected = withContext(Dispatchers.IO) { LocalhostServerManager.scanServers() }
        if (detected != liveServers.toList()) {
            liveServers.clear()
            liveServers.addAll(detected)
        }
    }
    var isHostVisible by remember(hostView) { mutableStateOf(hostView.isShown) }
    DisposableEffect(hostView) {
        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            val shown = hostView.isShown
            if (shown != isHostVisible) {
                isHostVisible = shown
            }
        }
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                isHostVisible = v.isShown
            }

            override fun onViewDetachedFromWindow(v: View) {
                isHostVisible = false
            }
        }
        hostView.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        hostView.addOnAttachStateChangeListener(attachListener)
        onDispose {
            if (hostView.viewTreeObserver.isAlive) {
                hostView.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
            }
            hostView.removeOnAttachStateChangeListener(attachListener)
        }
    }
    LaunchedEffect(lifecycleOwner, isHostVisible) {
        if (!isHostVisible) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (hostView.isShown) {
                    refreshLiveServers()
                }
                delay(2000L)
            }
        }
    }

    val historyList = remember { mutableStateListOf<HistoryEntry>().apply { addAll(loadBrowserHistory(context)) } }

    val focusManager = LocalFocusManager.current
    var isUrlFocused by remember { mutableStateOf(false) }

    val consoleLogBuffer = remember { ConsoleLogBuffer(MAX_CONSOLE_LOGS) }
    var consoleLogs by remember { mutableStateOf<List<ConsoleLogEntry>>(emptyList()) }

    fun appendConsoleLog(
        level: ConsoleLogSeverity,
        message: String,
        sourceId: String = "",
        lineNumber: Int = 0,
    ) {
        consoleLogBuffer.add(level, message, sourceId, lineNumber)
        consoleLogs = consoleLogBuffer.snapshot()
    }

    fun clearConsoleLogs() {
        consoleLogBuffer.clear()
        consoleLogs = emptyList()
    }

    val fileChooserHolder = remember {
        object {
            var callback: ValueCallback<Array<Uri>>? = null
        }
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = fileChooserHolder.callback
        fileChooserHolder.callback = null
        if (cb != null) {
            val uris: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val data = result.data
                val clipData = data?.clipData
                if (clipData != null && clipData.itemCount > 0) {
                    Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                } else if (data?.data != null) {
                    arrayOf(data.data!!)
                } else {
                    null
                }
            } else {
                null
            }
            try {
                cb.onReceiveValue(uris)
            } catch (ignored: Exception) {
                cb.onReceiveValue(null)
            }
        }
    }

    val quickPorts = listOf(":3000", ":5173", ":8000", ":8080", ":5500", "localhost:3000")

    fun applyPageZoom(wv: WebView?, zoom: Int) {
        wv?.settings?.textZoom = zoom
    }

    fun updateZoom(newZoom: Int) {
        val clamped = newZoom.coerceIn(50, 300)
        pageZoom = clamped
        browserPrefs.edit().putInt(PREF_KEY_PAGE_ZOOM, clamped).apply()
        applyPageZoom(webViewRef, clamped)
    }

    val devToolsBridge = remember {
        object {
            @JavascriptInterface
            fun onElementSelected(
                tagName: String,
                selector: String,
                outerHTML: String,
                stylesJson: String,
            ) {
                mainHandler.post {
                    if (inspectMode && jsEnabled) {
                        selectedElement = ElementInfo(tagName, selector, outerHTML.take(64_000), stylesJson)
                    }
                }
            }
        }
    }

    fun syncDevToolsBridge(wv: WebView?) {
        if (wv == null) return
        val shouldAttach = shouldAttachDevToolsBridge(
            jsEnabled = jsEnabled,
            inspectMode = inspectMode,
            devToolsOpen = showDevToolsSheet,
        )
        if (shouldAttach && !devToolsBridgeState.attached) {
            try {
                wv.addJavascriptInterface(devToolsBridge, "DevToolsBridge")
                devToolsBridgeState.attached = true
            } catch (_: Exception) {}
        } else if (!shouldAttach && devToolsBridgeState.attached) {
            try {
                wv.removeJavascriptInterface("DevToolsBridge")
            } catch (_: Exception) {}
            devToolsBridgeState.attached = false
        }
    }

    fun evaluateInspection(enabled: Boolean) {
        val wv = webViewRef ?: return
        if (!jsEnabled) return
        if (enabled) {
            syncDevToolsBridge(wv)
            wv.evaluateJavascript(INSPECTOR_JS) {
                wv.evaluateJavascript("if (window.__setInspectMode) window.__setInspectMode(true);", null)
            }
        } else {
            wv.evaluateJavascript("if (window.__setInspectMode) window.__setInspectMode(false);", null)
        }
    }

    fun applyDesktopViewportJs(wv: WebView?, desktop: Boolean) {
        if (wv == null || !jsEnabled) return
        val js = if (desktop) {
            """
            (function() {
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    document.head && document.head.appendChild(meta);
                }
                if (meta) {
                    meta.setAttribute('content', 'width=1280, initial-scale=0.35, user-scalable=yes');
                }
                window.dispatchEvent(new Event('resize'));
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                var meta = document.querySelector('meta[name="viewport"]');
                if (meta && meta.getAttribute('content') && meta.getAttribute('content').indexOf('width=1280') !== -1) {
                    meta.setAttribute('content', 'width=device-width, initial-scale=1.0');
                    window.dispatchEvent(new Event('resize'));
                }
            })();
            """.trimIndent()
        }
        wv.evaluateJavascript(js, null)
    }

    fun isGoogleAuthUrl(url: String?): Boolean {
        val host = url?.let { Uri.parse(it).host?.lowercase(Locale.ROOT) } ?: return false
        return host == "accounts.google.com" || host == "accounts.youtube.com" || host == "myaccount.google.com"
    }

    fun syncUserAgentForUrl(wv: WebView?, url: String?) {
        if (wv == null) return
        val targetUa = when {
            isDesktopMode -> desktopUserAgent
            isGoogleAuthUrl(url) -> googleAuthUserAgent
            else -> mobileUserAgent
        }
        if (wv.settings.userAgentString != targetUa) {
            wv.settings.userAgentString = targetUa
        }
    }

    fun normalizeUrl(input: String): String {
        val trimmed = input.trim()
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith(":") -> "http://localhost$trimmed"
            trimmed.startsWith("localhost") -> "http://$trimmed"
            trimmed.startsWith("127.0.0.1") -> "http://$trimmed"
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            trimmed.isEmpty() -> "https://www.google.com"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
    }

    fun syncSecuritySettingsForUrl(wv: WebView?, url: String?) {
        if (wv == null) return
        val local = isLocalDevUrl(url)
        wv.settings.allowFileAccess = shouldAllowFileAccess(url)
        wv.settings.allowContentAccess = false
        wv.settings.mixedContentMode = if (local) {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        } else {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
    }

    fun loadUrl(input: String) {
        val finalUrl = normalizeUrl(input)
        urlText = finalUrl
        currentUrl = finalUrl
        webViewRef?.let { wv ->
            syncSecuritySettingsForUrl(wv, finalUrl)
            wv.loadUrl(finalUrl)
        }
    }

    LaunchedEffect(initialUrl) {
        val target = normalizeUrl(initialUrl)
        if (target != currentUrl) {
            urlText = target
            currentUrl = target
            webViewRef?.let { wv ->
                syncSecuritySettingsForUrl(wv, target)
                wv.loadUrl(target)
            }
        }
    }

    LaunchedEffect(jsEnabled, inspectMode, showDevToolsSheet) {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG || inspectMode || showDevToolsSheet)
        syncDevToolsBridge(webViewRef)
        evaluateInspection(inspectMode)
    }

    fun openInExternalBrowser(url: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (e: Exception) {
            Toast.makeText(context, "No external browser found", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleCustomSchemeOrIntent(targetUrl: String?, fallbackLoader: (String) -> Unit): Boolean {
        if (targetUrl.isNullOrBlank()) return false
        val lower = targetUrl.trim().lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || lower.startsWith("https://") ||
            lower.startsWith("about:") || lower.startsWith("data:") || lower.startsWith("blob:")
        ) {
            return false
        }
        if (lower.startsWith("intent://")) {
            try {
                val parsed = Intent.parseUri(targetUrl, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
                val fallbackUrl = sanitizeIntentFallbackUrl(parsed.getStringExtra("browser_fallback_url"))
                val pkg = parsed.`package`
                val hasTarget = pkg == null || context.packageManager.resolveActivity(parsed, 0) != null
                if (!hasTarget && fallbackUrl != null) {
                    fallbackLoader(fallbackUrl)
                    return true
                }
                if (context.packageManager.resolveActivity(parsed, 0) != null) {
                    parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(parsed)
                    return true
                }
                if (fallbackUrl != null) {
                    fallbackLoader(fallbackUrl)
                    return true
                }
            } catch (_: Exception) {}
            return true
        }
        if (!isAllowedExternalScheme(targetUrl)) {
            return true
        }
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        } catch (_: Exception) {
            true
        }
    }

    fun configureSharedWebView(wv: WebView, targetUrl: String?) {
        try {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(wv, true)
        } catch (_: Exception) {}

        wv.settings.apply {
            javaScriptEnabled = jsEnabled
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            domStorageEnabled = domStorage
            databaseEnabled = true
            allowFileAccess = shouldAllowFileAccess(targetUrl)
            allowContentAccess = false
            mixedContentMode = if (isLocalDevUrl(targetUrl)) {
                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            } else {
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            useWideViewPort = true
            loadWithOverviewMode = isDesktopMode || defaultDesktopMode
            layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
            mediaPlaybackRequiresUserGesture = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = pageZoom
            if (defaultDesktopMode) isDesktopMode = true
            userAgentString = if (isDesktopMode) desktopUserAgent else mobileUserAgent
        }
    }

    fun closeOAuthPopup() {
        val popup = oauthPopupWebView ?: return
        oauthPopupWebView = null
        try {
            (popup.parent as? ViewGroup)?.removeView(popup)
            popup.stopLoading()
            popup.loadUrl("about:blank")
            popup.removeAllViews()
            popup.destroy()
        } catch (_: Exception) {}
    }

    DisposableEffect(Unit) {
        onDispose {
            closeOAuthPopup()
            fileChooserHolder.callback?.onReceiveValue(null)
            fileChooserHolder.callback = null
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    LaunchedEffect(webViewRef) {
        onReloadProvided?.invoke {
            webViewRef?.reload()
        }
        onLoadUrlProvided?.invoke { nextUrl ->
            loadUrl(nextUrl)
        }
    }

    BackHandler {
        if (oauthPopupWebView != null) {
            if (oauthPopupWebView?.canGoBack() == true) {
                oauthPopupWebView?.goBack()
            } else {
                closeOAuthPopup()
            }
        } else if (serverToStop != null) {
            serverToStop = null
        } else if (showHistorySheet) {
            showHistorySheet = false
        } else if (showSettingsSheet) {
            showSettingsSheet = false
        } else if (showDevToolsSheet) {
            showDevToolsSheet = false
        } else if (isUrlFocused) {
            focusManager.clearFocus()
        } else if (selectedElement != null) {
            selectedElement = null
            inspectMode = false
        } else if (canGoBack && webViewRef != null) {
            webViewRef?.goBack()
        } else {
            onClose?.invoke()
        }
    }

    WarpBackground(modifier = Modifier.fillMaxSize()) {
        val warpPalette = LocalWarpPalette.current
        Scaffold(
            containerColor = Color.Transparent,
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Warp Header Bar (de-crowded for 360dp phones: Back, Reload, URL pill, Inspect, Overflow)
                val hasConsoleError = consoleLogs.any { it.level == ConsoleLogSeverity.ERROR }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .warpSurface(
                            shape = RoundedCornerShape(WarpRadius.lg),
                            color = warpPalette.surface,
                            borderColor = warpPalette.borderSubtle,
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Web Back",
                            modifier = Modifier.size(18.dp),
                            tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    }

                    IconButton(
                        onClick = { webViewRef?.reload() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Reload",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(3.dp))

                    // Spacious Pill URL Input Box with security & ad-block indicators
                    Surface(
                        shape = RoundedCornerShape(WarpRadius.xl),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (isUrlFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (currentUrl.startsWith("https://")) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = "HTTPS",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = urlText,
                                    onValueChange = { urlText = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            loadUrl(urlText)
                                            focusManager.clearFocus()
                                        }
                                    ),
                                    decorationBox = { innerTextField ->
                                        if (urlText.isEmpty()) {
                                            Text(
                                                "localhost:3000 or URL",
                                                style = TextStyle(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                )
                                            )
                                        }
                                        innerTextField()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focusState ->
                                            isUrlFocused = focusState.isFocused
                                        }
                                )
                            }
                            if (adBlockEnabled && !isUrlFocused) {
                                Icon(
                                    Icons.Filled.Shield,
                                    contentDescription = "Ad blocker active ($blockedAdsCount blocked)",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(3.dp))

                    // Inspect Mode Toggle
                    IconButton(
                        onClick = {
                            inspectMode = !inspectMode
                            if (!inspectMode) selectedElement = null
                            Toast.makeText(
                                context,
                                if (inspectMode) "Inspect mode ON: tap any element" else "Inspect mode OFF",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Filled.TouchApp,
                            contentDescription = "Inspect Element",
                            modifier = Modifier.size(18.dp),
                            tint = if (inspectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Overflow Menu (Forward, Zoom, Desktop, DevTools/Console, AdBlock, History, Settings, Close)
                    var moreMenuOpen by remember { mutableStateOf(false) }

                    Box {
                        IconButton(
                            onClick = { moreMenuOpen = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "More options",
                                modifier = Modifier.size(18.dp),
                                tint = if (hasConsoleError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        WarpDropdownMenu(
                            expanded = moreMenuOpen,
                            onDismissRequest = { moreMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Forward") },
                                enabled = canGoForward,
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    webViewRef?.goForward()
                                }
                            )
                            // Page Zoom Controls (- | 100% | +)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Zoom",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = warpPalette.textPrimary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = { updateZoom(pageZoom - 15) },
                                        enabled = pageZoom > 50,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out", modifier = Modifier.size(18.dp))
                                    }
                                    TextButton(
                                        onClick = { updateZoom(100) }
                                    ) {
                                        Text(
                                            "${pageZoom}%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
                                        )
                                    }
                                    IconButton(
                                        onClick = { updateZoom(pageZoom + 15) },
                                        enabled = pageZoom < 300,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = warpPalette.borderSubtle,
                            )
                            DropdownMenuItem(
                                text = { Text("Desktop Mode") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Computer,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (isDesktopMode) MaterialTheme.colorScheme.primary else warpPalette.textSecondary,
                                    )
                                },
                                trailingIcon = {
                                    Text(
                                        if (isDesktopMode) "ON" else "OFF",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDesktopMode) MaterialTheme.colorScheme.primary else warpPalette.textMuted,
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    isDesktopMode = !isDesktopMode
                                    webViewRef?.let { wv ->
                                        wv.settings.apply {
                                            userAgentString = if (isDesktopMode) desktopUserAgent else mobileUserAgent
                                            useWideViewPort = true
                                            loadWithOverviewMode = isDesktopMode
                                        }
                                        if (isDesktopMode) wv.setInitialScale(0)
                                        applyDesktopViewportJs(wv, isDesktopMode)
                                        wv.reload()
                                    }
                                    Toast.makeText(
                                        context,
                                        if (isDesktopMode) "Desktop mode enabled" else "Mobile mode enabled",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (consoleLogs.isEmpty()) "DevTools & Console"
                                        else "DevTools & Console (${consoleLogs.size})"
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Terminal,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (hasConsoleError) MaterialTheme.colorScheme.error else warpPalette.textSecondary,
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    showDevToolsSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Ad Blocker") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (adBlockEnabled) MaterialTheme.colorScheme.tertiary else warpPalette.textSecondary,
                                    )
                                },
                                trailingIcon = {
                                    Text(
                                        if (adBlockEnabled) "$blockedAdsCount" else "OFF",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (adBlockEnabled) MaterialTheme.colorScheme.tertiary else warpPalette.textMuted,
                                    )
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    val next = !adBlockEnabled
                                    adBlockEnabled = next
                                    adBlockEnabledRef.set(next)
                                    browserPrefs.edit().putBoolean(PREF_KEY_AD_BLOCK, next).apply()
                                    webViewRef?.reload()
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = warpPalette.borderSubtle,
                            )
                            DropdownMenuItem(
                                text = { Text("History") },
                                leadingIcon = {
                                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    showHistorySheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open in System Browser") },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    openInExternalBrowser(currentUrl)
                                }
                            )
                            if (onOpenLocalhostTab != null) {
                                DropdownMenuItem(
                                    text = { Text("Localhost Servers") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        moreMenuOpen = false
                                        onOpenLocalhostTab.invoke()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Browser Settings") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    moreMenuOpen = false
                                    showSettingsSheet = true
                                }
                            )
                            if (onClose != null) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = warpPalette.borderSubtle,
                                )
                                DropdownMenuItem(
                                    text = { Text("Close Tab") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        moreMenuOpen = false
                                        onClose.invoke()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Live Localhost & Quick Port Presets Bar
            val livePortNums = liveServers.map { it.port }
            if (isUrlFocused || liveServers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (liveServers.isNotEmpty()) "Live:" else "Ports:",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (liveServers.isNotEmpty()) warpPalette.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (liveServers.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    liveServers.forEach { srv ->
                        val portStr = ":${srv.port}"
                        Surface(
                            shape = RoundedCornerShape(WarpRadius.lg),
                            color = warpPalette.success.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, warpPalette.success.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(WarpRadius.lg))
                                .combinedClickable(
                                    onClick = {
                                        loadUrl("http://localhost:${srv.port}")
                                        focusManager.clearFocus()
                                    },
                                    onLongClick = {
                                        serverToStop = srv
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(warpPalette.success)
                                )
                                Text(
                                    portStr,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = warpPalette.success
                                )
                            }
                        }
                    }
                    if (isUrlFocused) {
                        quickPorts.filter { preset ->
                            val num = preset.removePrefix(":").toIntOrNull()
                            num == null || num !in livePortNums
                        }.forEach { port ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = warpPalette.surfaceElevated,
                                border = BorderStroke(1.dp, warpPalette.borderSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        loadUrl(port)
                                        focusManager.clearFocus()
                                    }
                            ) {
                                Text(
                                    port,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Smooth Web Loading Progress Indicator
            val animatedProgress by animateFloatAsState(
                targetValue = if (isPageLoading) (loadProgress.coerceIn(5, 99) / 100f) else 0f,
                label = "browserLoadProgress"
            )
            if (isPageLoading) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                )
            } else {
                HorizontalDivider(color = warpPalette.borderSubtle)
            }

            // Web View Container
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            webViewRef = this

                            configureSharedWebView(this, currentUrl)
                            syncDevToolsBridge(this)

                            WebView.setWebContentsDebuggingEnabled(
                                BuildConfig.DEBUG || inspectMode || showDevToolsSheet
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                    if (adBlockEnabledRef.get() && AdBlocker.isAdUrl(request?.url)) {
                                        recordBlockedAd()
                                        return AdBlocker.emptyResponse()
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val reqUrl = request?.url?.toString()
                                    syncUserAgentForUrl(view, reqUrl)
                                    return handleCustomSchemeOrIntent(reqUrl) { fallback ->
                                        view?.let {
                                            syncSecuritySettingsForUrl(it, fallback)
                                            it.loadUrl(fallback)
                                        }
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    syncSecuritySettingsForUrl(view, url)
                                    syncUserAgentForUrl(view, url)
                                    showGoogleSignInFallback = false
                                    isPageLoading = true
                                    loadProgress = 10
                                    if (url != null) {
                                        currentUrl = url
                                        urlText = url
                                    }
                                    onProgressChanged?.invoke(10)
                                    onLoadingChanged?.invoke(true)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    try { CookieManager.getInstance().flush() } catch (_: Exception) {}
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    onBackStateChanged?.invoke(canGoBack) { view?.goBack() }
                                    if (url != null) {
                                        currentUrl = url
                                        urlText = url
                                    }
                                    val title = view?.title
                                    if (!title.isNullOrEmpty()) {
                                        onTitleChanged?.invoke(title)
                                    } else if (url != null) {
                                        val host = Uri.parse(url).host ?: "Dev Browser"
                                        onTitleChanged?.invoke(host)
                                    }
                                    isPageLoading = false
                                    loadProgress = 100
                                    onProgressChanged?.invoke(100)
                                    onLoadingChanged?.invoke(false)
                                    if (isDesktopMode) {
                                        applyDesktopViewportJs(view, true)
                                    }
                                    evaluateInspection(inspectMode)
                                    if (pageZoom != 100) {
                                        applyPageZoom(view, pageZoom)
                                    }
                                    if (isGoogleAuthUrl(url) && jsEnabled) {
                                        view?.evaluateJavascript(
                                            "(document.body && document.body.innerText && document.body.innerText.indexOf('disallowed_useragent') !== -1) || (location.href.indexOf('disallowed_useragent') !== -1)"
                                        ) { res ->
                                            if (res == "true") {
                                                showGoogleSignInFallback = true
                                            }
                                        }
                                    }

                                    if (url != null && url != "about:blank") {
                                        val displayTitle = if (!title.isNullOrEmpty()) title else url
                                        if (historyList.firstOrNull()?.url != url) {
                                            historyList.add(0, HistoryEntry(displayTitle, url, System.currentTimeMillis()))
                                            if (historyList.size > 100) {
                                                historyList.removeAt(historyList.size - 1)
                                            }
                                            saveBrowserHistory(context, historyList)
                                        }
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        isPageLoading = false
                                        loadProgress = 100
                                        onProgressChanged?.invoke(100)
                                        onLoadingChanged?.invoke(false)
                                    }
                                }

                                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                    val failingUrl = error?.url
                                    if (isLocalDevUrl(failingUrl)) {
                                        handler?.proceed()
                                    } else {
                                        handler?.cancel()
                                        Toast.makeText(context, "Blocked untrusted SSL certificate", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    super.onProgressChanged(view, newProgress)
                                    loadProgress = newProgress
                                    isPageLoading = newProgress < 100
                                    onProgressChanged?.invoke(newProgress)
                                    onLoadingChanged?.invoke(newProgress < 100)
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    super.onReceivedTitle(view, title)
                                    if (!title.isNullOrEmpty()) {
                                        onTitleChanged?.invoke(title)
                                    }
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    closeOAuthPopup()
                                    val popup = WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        configureSharedWebView(this, null)
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(pv: WebView?, req: WebResourceRequest?): WebResourceResponse? {
                                                if (adBlockEnabledRef.get() && AdBlocker.isAdUrl(req?.url)) {
                                                    recordBlockedAd()
                                                    return AdBlocker.emptyResponse()
                                                }
                                                return super.shouldInterceptRequest(pv, req)
                                            }
                                            override fun shouldOverrideUrlLoading(pv: WebView?, req: WebResourceRequest?): Boolean {
                                                val reqUrl = req?.url?.toString()
                                                syncUserAgentForUrl(pv, reqUrl)
                                                return handleCustomSchemeOrIntent(reqUrl) { fallback ->
                                                    pv?.let {
                                                        syncSecuritySettingsForUrl(it, fallback)
                                                        it.loadUrl(fallback)
                                                    }
                                                }
                                            }
                                            override fun onPageStarted(pv: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                super.onPageStarted(pv, url, favicon)
                                                syncSecuritySettingsForUrl(pv, url)
                                                syncUserAgentForUrl(pv, url)
                                                if (url != null) oauthPopupUrl = url
                                            }
                                            override fun onPageFinished(pv: WebView?, url: String?) {
                                                super.onPageFinished(pv, url)
                                                try { CookieManager.getInstance().flush() } catch (_: Exception) {}
                                                if (url != null) oauthPopupUrl = url
                                                val title = pv?.title
                                                if (!title.isNullOrBlank()) oauthPopupTitle = title
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(pv: WebView?, newProgress: Int) {
                                                oauthPopupProgress = newProgress
                                            }
                                            override fun onReceivedTitle(pv: WebView?, title: String?) {
                                                if (!title.isNullOrBlank()) oauthPopupTitle = title
                                            }
                                            override fun onCloseWindow(window: WebView?) {
                                                post { closeOAuthPopup() }
                                            }
                                        }
                                    }
                                    oauthPopupTitle = "Sign in"
                                    oauthPopupUrl = ""
                                    oauthPopupProgress = 10
                                    oauthPopupWebView = popup
                                    transport.webView = popup
                                    resultMsg.sendToTarget()
                                    return true
                                }

                                override fun onCloseWindow(window: WebView?) {
                                    closeOAuthPopup()
                                }

                                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                    if (consoleMessage != null) {
                                        val severity = when (consoleMessage.messageLevel()) {
                                            ConsoleMessage.MessageLevel.TIP -> ConsoleLogSeverity.TIP
                                            ConsoleMessage.MessageLevel.WARNING -> ConsoleLogSeverity.WARNING
                                            ConsoleMessage.MessageLevel.ERROR -> ConsoleLogSeverity.ERROR
                                            ConsoleMessage.MessageLevel.DEBUG -> ConsoleLogSeverity.DEBUG
                                            else -> ConsoleLogSeverity.LOG
                                        }
                                        appendConsoleLog(
                                            level = severity,
                                            message = consoleMessage.message(),
                                            sourceId = consoleMessage.sourceId() ?: "",
                                            lineNumber = consoleMessage.lineNumber(),
                                        )
                                    }
                                    return super.onConsoleMessage(consoleMessage)
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    fileChooserHolder.callback?.onReceiveValue(null)
                                    fileChooserHolder.callback = filePathCallback

                                    val intent = try {
                                        fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                            addCategory(Intent.CATEGORY_OPENABLE)
                                            type = "*/*"
                                        }
                                    } catch (e: Exception) {
                                        Intent(Intent.ACTION_GET_CONTENT).apply {
                                            addCategory(Intent.CATEGORY_OPENABLE)
                                            type = "*/*"
                                        }
                                    }

                                    if (fileChooserParams?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                                    }

                                    return try {
                                        fileChooserLauncher.launch(intent)
                                        true
                                    } catch (e: Exception) {
                                        try {
                                            val fallback = Intent(Intent.ACTION_GET_CONTENT).apply {
                                                addCategory(Intent.CATEGORY_OPENABLE)
                                                type = "*/*"
                                            }
                                            fileChooserLauncher.launch(fallback)
                                            true
                                        } catch (e2: Exception) {
                                            fileChooserHolder.callback?.onReceiveValue(null)
                                            fileChooserHolder.callback = null
                                            false
                                        }
                                    }
                                }
                            }

                            loadUrl(currentUrl)
                        }
                    },
                    onRelease = { wv ->
                        try {
                            if (devToolsBridgeState.attached) {
                                wv.removeJavascriptInterface("DevToolsBridge")
                                devToolsBridgeState.attached = false
                            }
                            if (webViewRef === wv) {
                                webViewRef = null
                            }
                            wv.stopLoading()
                            wv.loadUrl("about:blank")
                            wv.clearHistory()
                            wv.removeAllViews()
                            wv.destroy()
                        } catch (ignored: Exception) {}
                    }
                )

                // Google Sign-In fallback banner if Google blocks embedded WebView
                if (showGoogleSignInFallback) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Google blocked embedded sign-in.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { openInExternalBrowser(currentUrl) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Open in Browser", fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = { showGoogleSignInFallback = false },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Inspect Mode Indicator Banner
                if (inspectMode && selectedElement == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            "Tap any element on the page to inspect and copy snippet",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // In-Page Element Inspector Bottom Bar (Orca ADE style)
            selectedElement?.let { el ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "<${el.tagName}>",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                el.selector,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { selectedElement = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close Inspector")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("HTML Snippet", el.outerHTML))
                                    Toast.makeText(context, "Snippet copied to clipboard!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Snippet")
                            }

                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("CSS Selector", el.selector))
                                    Toast.makeText(context, "Selector copied!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copy Selector")
                            }

                            OutlinedButton(
                                onClick = { showDevToolsSheet = true }
                            ) {
                                Text("DevTools")
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // Embedded OAuth / Sign-in Popup Window Dialog
    val sheetPalette = LocalWarpPalette.current
    oauthPopupWebView?.let { popup ->
        Dialog(
            onDismissRequest = { closeOAuthPopup() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .warpSurface(
                        shape = RoundedCornerShape(WarpRadius.lg),
                        color = sheetPalette.surfaceElevated,
                        borderColor = sheetPalette.borderStrong,
                    )
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = sheetPalette.success,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                oauthPopupTitle,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (oauthPopupUrl.isNotBlank()) {
                                Text(
                                    oauthPopupUrl,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (oauthPopupUrl.isNotBlank()) {
                            IconButton(onClick = { openInExternalBrowser(oauthPopupUrl) }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in system browser",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        IconButton(onClick = { closeOAuthPopup() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close sign-in window")
                        }
                    }
                    if (oauthPopupProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { oauthPopupProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                        )
                    } else {
                        HorizontalDivider(color = sheetPalette.borderSubtle)
                    }
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { popup },
                    )
                }
            }
        }
    }

    // Long-press Stop Localhost Confirmation Dialog
    serverToStop?.let { srv ->
        AlertDialog(
            onDismissRequest = { serverToStop = null },
            title = { Text("Stop localhost:${srv.port}?") },
            text = {
                val pidPart = srv.pid?.let { " (PID $it)" } ?: ""
                val cmdPart = if (srv.commandLine.isNotBlank()) "\n${srv.commandLine}" else ""
                Text("Terminate ${srv.processName}$pidPart listening on port ${srv.port}.$cmdPart")
            },
            dismissButton = {
                TextButton(onClick = { serverToStop = null }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val target = srv
                        serverToStop = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { LocalhostServerManager.stopServer(target) }
                            Toast.makeText(
                                context,
                                if (ok) "Stopped :${target.port}" else "Could not find process PID for :${target.port}",
                                Toast.LENGTH_SHORT,
                            ).show()
                            delay(150L)
                            refreshLiveServers()
                        }
                    },
                ) {
                    Text("Stop Server")
                }
            },
        )
    }

    // DevTools Bottom Sheet (Console & DOM Details)
    if (showDevToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDevToolsSheet = false },
            sheetState = sheetState,
            containerColor = sheetPalette.surfaceElevated,
            contentColor = sheetPalette.textPrimary,
        ) {
            DevToolsContent(
                selectedElement = selectedElement,
                consoleLogs = consoleLogs,
                maxHeight = sheetMaxHeight,
                onClearConsole = { clearConsoleLogs() },
                onExecuteJs = { code ->
                    appendConsoleLog(ConsoleLogSeverity.LOG, "> $code", "REPL", 1)
                    webViewRef?.evaluateJavascript(code) { res ->
                        appendConsoleLog(ConsoleLogSeverity.DEBUG, "< $res", "REPL", 1)
                    }
                }
            )
        }
    }

    // Browsing History Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = sheetPalette.surfaceElevated,
            contentColor = sheetPalette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetMaxHeight)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Browsing History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (historyList.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                historyList.clear()
                                saveBrowserHistory(context, historyList)
                            }
                        ) {
                            Text("Clear All", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (historyList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No history yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(historyList) { item ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                onClick = {
                                    currentUrl = item.url
                                    urlText = item.url
                                    webViewRef?.loadUrl(item.url)
                                    showHistorySheet = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.title.ifBlank { item.url },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            item.url,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatHistoryDate(item.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            historyList.remove(item)
                                            saveBrowserHistory(context, historyList)
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove from history",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Browser Settings Sheet
    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = sheetPalette.surfaceElevated,
            contentColor = sheetPalette.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = settingsMaxHeight)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Browser Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "Web Preferences",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Default to Desktop Mode", style = MaterialTheme.typography.bodyMedium)
                        Text("Request desktop user-agent by default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    WarpSwitch(
                        checked = defaultDesktopMode,
                        onCheckedChange = {
                            defaultDesktopMode = it
                            isDesktopMode = it
                            browserPrefs.edit().putBoolean(PREF_KEY_DESKTOP_DEFAULT, it).apply()
                            webViewRef?.settings?.userAgentString = if (it) desktopUserAgent else mobileUserAgent
                            webViewRef?.reload()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ad Blocker", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (adBlockEnabled) "Enabled ($blockedAdsCount blocked this session)" else "Block ads and trackers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    WarpSwitch(
                        checked = adBlockEnabled,
                        onCheckedChange = {
                            adBlockEnabled = it
                            adBlockEnabledRef.set(it)
                            browserPrefs.edit().putBoolean(PREF_KEY_AD_BLOCK, it).apply()
                            webViewRef?.reload()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("JavaScript", style = MaterialTheme.typography.bodyMedium)
                        Text("Enable JavaScript execution", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    WarpSwitch(
                        checked = jsEnabled,
                        onCheckedChange = {
                            jsEnabled = it
                            browserPrefs.edit().putBoolean(PREF_KEY_JS_ENABLED, it).apply()
                            webViewRef?.let { wv ->
                                wv.settings.javaScriptEnabled = it
                                if (!it && devToolsBridgeState.attached) {
                                    try {
                                        wv.removeJavascriptInterface("DevToolsBridge")
                                    } catch (_: Exception) {}
                                    devToolsBridgeState.attached = false
                                }
                                wv.reload()
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("DOM Storage", style = MaterialTheme.typography.bodyMedium)
                        Text("Enable localStorage and sessionStorage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    WarpSwitch(
                        checked = domStorage,
                        onCheckedChange = {
                            domStorage = it
                            browserPrefs.edit().putBoolean(PREF_KEY_DOM_STORAGE, it).apply()
                            webViewRef?.settings?.domStorageEnabled = it
                            webViewRef?.reload()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    "Clear Browsing Data",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        webViewRef?.clearCache(true)
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        webViewRef?.clearHistory()
                        historyList.clear()
                        saveBrowserHistory(context, historyList)
                        Toast.makeText(context, "All browsing data cleared", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear All Browsing Data Now")
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            webViewRef?.clearCache(true)
                            Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Cache", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            CookieManager.getInstance().removeAllCookies(null)
                            Toast.makeText(context, "Cookies cleared", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Cookies", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            WebStorage.getInstance().deleteAllData()
                            Toast.makeText(context, "Storage cleared", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Storage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = {
                            historyList.clear()
                            saveBrowserHistory(context, historyList)
                            webViewRef?.clearHistory()
                            Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear History", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevToolsContent(
    selectedElement: ElementInfo?,
    consoleLogs: List<ConsoleLogEntry>,
    maxHeight: androidx.compose.ui.unit.Dp,
    onClearConsole: () -> Unit,
    onExecuteJs: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var jsCode by remember { mutableStateOf("") }
    val context = LocalContext.current
    val palette = LocalWarpPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = maxHeight)
            .padding(bottom = 16.dp)
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = palette.surfaceElevated,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Console (${consoleLogs.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Inspected DOM") }
            )
        }

        when (selectedTab) {
            0 -> {
                // Console Tab
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Console Output",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(onClick = onClearConsole) {
                            Icon(Icons.Filled.Delete, contentDescription = "Clear Console", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(min = 120.dp)
                            .background(palette.background, RoundedCornerShape(WarpRadius.sm))
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(WarpRadius.sm))
                            .padding(8.dp)
                    ) {
                        if (consoleLogs.isEmpty()) {
                            item(key = "empty") {
                                Text(
                                    "No console messages logged yet.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = palette.textMuted
                                )
                            }
                        } else {
                            items(
                                items = consoleLogs,
                                key = { it.id },
                            ) { log ->
                                val textColor = when (log.level) {
                                    ConsoleLogSeverity.ERROR -> palette.error
                                    ConsoleLogSeverity.WARNING -> palette.warning
                                    ConsoleLogSeverity.DEBUG -> palette.info
                                    else -> palette.textPrimary
                                }
                                Text(
                                    log.message,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = textColor,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // JS REPL Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = jsCode,
                            onValueChange = { jsCode = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Run JavaScript...", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (jsCode.isNotBlank()) {
                                        onExecuteJs(jsCode)
                                        jsCode = ""
                                    }
                                }
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                if (jsCode.isNotBlank()) {
                                    onExecuteJs(jsCode)
                                    jsCode = ""
                                }
                            }
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Execute JS", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            1 -> {
                // DOM & Element Details Tab
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (selectedElement == null) {
                        Text(
                            "No element selected. Tap 'Inspect Element' on the top bar and tap any element on the page.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val el = selectedElement
                        Text(
                            "HTML Code Snippet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(WarpRadius.sm),
                            color = palette.background,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    el.outerHTML,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp
                                    ),
                                    color = palette.textPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Code Snippet", el.outerHTML))
                                Toast.makeText(context, "Snippet copied to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Copy Full HTML Snippet")
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            "Computed Styles",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val stylePairs = remember(el.stylesJson) {
                            val list = mutableListOf<Pair<String, String>>()
                            try {
                                val json = JSONObject(el.stylesJson)
                                val keys = json.keys()
                                while (keys.hasNext()) {
                                    val key = keys.next()
                                    list.add(key to json.optString(key))
                                }
                            } catch (_: Exception) {}
                            list
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                if (stylePairs.isEmpty()) {
                                    Text("No styles available", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    stylePairs.forEach { (key, value) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                key,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                value,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
