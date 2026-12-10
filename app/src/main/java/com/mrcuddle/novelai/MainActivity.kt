package com.mrcuddle.novelai

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

private const val HOME = "https://novelai.net/stories"
private const val PREFS = "novelai_local"
private const val LAST_URL = "last_trusted_url"
private const val OPEN_HOME = "com.mrcuddle.novelai.NEW_STORY"
private const val PICKER_STATE = "picker_in_flight"
private const val WEBVIEW_STATE = "web_view_state"
private const val WEBVIEW_LOG = "NovelAIWebView"

// Never log page URLs, console message text, cookies or editor content.
private fun consoleErrorCategory(message: String): String = when {
    message.contains("SyntaxError", ignoreCase = true) -> "syntax error"
    message.contains("ReferenceError", ignoreCase = true) -> "reference error"
    message.contains("TypeError", ignoreCase = true) -> "type error"
    message.contains("ChunkLoadError", ignoreCase = true) -> "script chunk load error"
    message.contains("Failed to fetch", ignoreCase = true) -> "fetch error"
    message.contains("Content Security Policy", ignoreCase = true) -> "content security policy error"
    else -> "unclassified JavaScript error"
}

class MainActivity : ComponentActivity() {
    private lateinit var root: FrameLayout
    private var webView: WebView? = null
    private var menu: AlertDialog? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pickerInFlight = false
    private var pageLoading = false
    private var lastLoadError: String? = null
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pickerInFlight = false
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            ?.takeIf { selection -> selection.all { it.scheme == "content" } }
        completeFileSelection(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        if (Build.VERSION.SDK_INT >= 35) {
            enableEdgeToEdge()
            ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
                val padding = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
                )
                view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                insets
            }
        }
        setContentView(root)
        registerShortcuts()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val view = webView
                if (view?.canGoBack() == true) {
                    view.goBack()
                } else {
                    showPageMenu()
                }
            }
        })

        pickerInFlight = savedInstanceState?.getBoolean(PICKER_STATE) ?: false
        val view = createWebView()
        val history = savedInstanceState?.getBundle(WEBVIEW_STATE)
        if (history == null || view.restoreState(history) == null) {
            view.loadUrl(if (intent.action == OPEN_HOME) HOME else lastPage())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView?.let { view -> outState.putBundle(WEBVIEW_STATE, Bundle().also { view.saveState(it) }) }
        outState.putBoolean(PICKER_STATE, pickerInFlight)
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onPause() {
        webView?.onPause()
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        menu?.dismiss()
        webView?.let(::releaseWebView)
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        pageLoading = true
        lastLoadError = null
        val view = WebView(this)
        webView = view
        with(view.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = false
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.webViewClient = pageClient
        view.webChromeClient = chromeClient
        view.setDownloadListener { url, agent, disposition, mime, _ ->
            if (trusted(view.url.orEmpty())) enqueueDownload(this, url, agent, disposition, mime)
        }
        root.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return view
    }

    private val pageClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            return when (decideNavigation(
                request.url.toString(), request.url.scheme, request.isForMainFrame, request.hasGesture()
            )) {
                NavigationAction.ALLOW_IN_WEBVIEW -> false
                NavigationAction.OPEN_EXTERNAL -> {
                    openExternal(request.url)
                    true
                }
                NavigationAction.BLOCK -> true
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (view !== webView) return
            pageLoading = true
            lastLoadError = null
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (view !== webView || view.url != url) return
            pageLoading = false
            rememberPage(url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            // Single-page navigation may update history without loading a new document.
            if (view === webView && !pageLoading) rememberPage(url)
        }

        private fun rememberPage(url: String) {
            if (lastLoadError == null && trusted(url)) {
                prefs.edit().putString(LAST_URL, url).apply()
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            Log.w(WEBVIEW_LOG, "Network error ${error.errorCode}; mainFrame=${request.isForMainFrame}")
            if (view === webView && request.isForMainFrame) {
                lastLoadError = "NovelAI could not load (error ${error.errorCode})."
                showPageMenu()
            }
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            Log.w(WEBVIEW_LOG, "HTTP error ${response.statusCode}; mainFrame=${request.isForMainFrame}")
            if (view === webView && request.isForMainFrame) {
                lastLoadError = "NovelAI returned HTTP ${response.statusCode}."
                showPageMenu()
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(WEBVIEW_LOG, "Renderer exited; crashed=${detail.didCrash()}")
            releaseWebView(view)
            lastLoadError = "The WebView stopped responding."
            showPageMenu()
            return true
        }
    }

    private val chromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                Log.e(WEBVIEW_LOG, consoleErrorCategory(message.message()))
            }
            return true
        }

        override fun onShowFileChooser(
            view: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams
        ): Boolean {
            if (view !== webView || pickerInFlight || !trusted(view.url.orEmpty())) return false
            return try {
                fileCallback = callback
                pickerInFlight = true
                filePicker.launch(params.createIntent())
                true
            } catch (_: ActivityNotFoundException) {
                fileCallback = null
                pickerInFlight = false
                false
            }
        }
    }

    private fun completeFileSelection(uris: Array<Uri>?) {
        val callback = fileCallback
        fileCallback = null
        callback?.onReceiveValue(uris)
    }

    private fun releaseWebView(view: WebView) {
        if (view === webView) {
            webView = null
            completeFileSelection(null)
        }
        root.removeView(view)
        view.destroy()
    }

    private fun lastPage(): String = prefs.getString(LAST_URL, HOME)?.takeIf(::trusted) ?: HOME

    private fun showPageMenu() {
        if (isFinishing || isDestroyed) return
        menu?.dismiss()
        val options = arrayOf("Reload page", "Open NovelAI home", "Open in browser", "Regex find & replace", "Exit")
        menu = AlertDialog.Builder(this)
            .setTitle(lastLoadError ?: "NovelAI")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> webView?.reload() ?: createWebView().loadUrl(lastPage())
                    1 -> (webView ?: createWebView()).loadUrl(HOME)
                    2 -> openExternal(Uri.parse(webView?.url?.takeIf(::trusted) ?: HOME))
                    3 -> startActivity(Intent(this, RegexActivity::class.java))
                    4 -> finish()
                }
            }
            .setNegativeButton("Stay", null)
            .show()
    }

    private fun openExternal(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No app can open this link.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun registerShortcuts() {
        val icon = Icon.createWithResource(this, R.drawable.novelai_icon)
        val resume = ShortcutInfo.Builder(this, "resume")
            .setShortLabel("Resume writing")
            .setIcon(icon)
            .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        val home = ShortcutInfo.Builder(this, "new")
            .setShortLabel("Open NovelAI home")
            .setIcon(icon)
            .setIntent(Intent(this, MainActivity::class.java).setAction(OPEN_HOME))
            .build()
        try {
            getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = listOf(resume, home)
        } catch (_: IllegalStateException) {
            // Shortcut storage can be unavailable while the user profile is locked.
        }
    }
}

private fun enqueueDownload(context: Context, url: String, agent: String?, disposition: String?, mime: String?) {
    if (Uri.parse(url).scheme != "https") {
        Toast.makeText(context, "This download is unavailable in the app.", Toast.LENGTH_SHORT).show()
        return
    }

    val name = URLUtil.guessFileName(url, disposition, mime)
        .substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\x00-\\x1f\\x7f]"), "_")
        .take(120).trim().takeUnless { it.isBlank() || it == "." || it == ".." }
        ?: "novelai-download"
    try {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(name)
            .setMimeType(mime)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        if (!agent.isNullOrBlank()) request.addRequestHeader("User-Agent", agent)
        // DownloadManager follows redirects, so never copy WebView session cookies into its headers.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
        }
        val manager = context.getSystemService(DownloadManager::class.java)
        checkNotNull(manager).enqueue(request)
    } catch (_: RuntimeException) {
        Toast.makeText(context, "Could not start the download.", Toast.LENGTH_SHORT).show()
    }
}
