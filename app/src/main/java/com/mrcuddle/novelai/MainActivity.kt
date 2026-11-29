package com.mrcuddle.novelai

import android.annotation.SuppressLint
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
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val HOME = "https://novelai.net/stories"
private const val PREFS = "novelai_local"
private const val LAST_URL = "last_trusted_url"

private fun trusted(url: String): Boolean {
    val uri = try {
        java.net.URI(url)
    } catch (_: java.net.URISyntaxException) {
        return false
    }
    val host = uri.host?.lowercase() ?: return false
    return uri.scheme == "https" && uri.rawUserInfo == null &&
        (uri.port == -1 || uri.port == 443) &&
        (host == "novelai.net" || host.endsWith(".novelai.net"))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shortcutManager = getSystemService(ShortcutManager::class.java)
        val resume = ShortcutInfo.Builder(this, "resume")
            .setShortLabel("Resume writing")
            .setIcon(Icon.createWithResource(this, R.drawable.novelai_icon))
            .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN))
            .build()
        val fresh = ShortcutInfo.Builder(this, "new")
            .setShortLabel("Open NovelAI home")
            .setIcon(Icon.createWithResource(this, R.drawable.novelai_icon))
            .setIntent(Intent(this, MainActivity::class.java).setAction("com.mrcuddle.novelai.NEW_STORY"))
            .build()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                shortcutManager?.dynamicShortcuts = listOf(resume, fresh)
            } catch (_: IllegalStateException) {
                // Shortcut storage can be unavailable while the user profile is locked.
            }
        }
        setContent {
            NovelAIApp(this, intent?.action == "com.mrcuddle.novelai.NEW_STORY")
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun NovelAIApp(context: ComponentActivity, startFresh: Boolean) {
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var rendererGeneration by remember { mutableStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var rendererRestartRequired by remember { mutableStateOf(false) }
    var rendererRetryUsed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var confirmExit by remember { mutableStateOf(false) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pickerInFlight by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pickerInFlight = false
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            ?.takeIf { selected -> selected.all { it.scheme == "content" } }
        val callback = fileCallback
        fileCallback = null
        callback?.onReceiveValue(uris)
    }
    var resumeUrl by remember {
        mutableStateOf(prefs.getString(LAST_URL, HOME).orEmpty().takeIf { !startFresh && trusted(it) } ?: HOME)
    }
    val lifecycle = context.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webView?.onPause()
                Lifecycle.Event.ON_RESUME -> webView?.onResume()
                Lifecycle.Event.ON_STOP -> CookieManager.getInstance().flush()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            key(rendererGeneration) {
                if (!rendererRestartRequired) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webView = this
                                with(settings) {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    loadsImagesAutomatically = true
                                    javaScriptCanOpenWindowsAutomatically = false
                                    setSupportMultipleWindows(false)
                                    allowFileAccess = false
                                    allowContentAccess = true
                                    // Both file-URL cross-origin settings default to false for this target SDK.
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    safeBrowsingEnabled = true
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                }
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean {
                                        if (trusted(request.url.toString())) return false
                                        val scheme = request.url.scheme
                                        if (request.isForMainFrame && request.hasGesture() &&
                                            scheme in setOf("https", "http", "mailto", "tel")
                                        ) {
                                            try {
                                                ctx.startActivity(
                                                    Intent(Intent.ACTION_VIEW, request.url)
                                                        .addCategory(Intent.CATEGORY_BROWSABLE)
                                                )
                                            } catch (_: ActivityNotFoundException) {
                                                Toast.makeText(ctx, "No app can open this link.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        // Allow HTTPS subframes without opening external apps.
                                        return request.isForMainFrame || scheme != "https"
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView,
                                        detail: RenderProcessGoneDetail
                                    ): Boolean {
                                        if (webView !== view) return true
                                        webView = null
                                        if (rendererRetryUsed) {
                                            rendererRestartRequired = true
                                            loading = false
                                            pageError = "The WebView stopped responding."
                                        } else {
                                            rendererRetryUsed = true
                                            pageError = null
                                            loading = true
                                            rendererGeneration++
                                        }
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                        if (webView !== view) return
                                        loading = true
                                        pageError = null
                                    }

                                    override fun onPageFinished(view: WebView, url: String) {
                                        if (webView !== view) return
                                        loading = false
                                        if (pageError == null && trusted(url)) {
                                            resumeUrl = url
                                            prefs.edit().putString(LAST_URL, url).apply()
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError
                                    ) {
                                        if (webView === view && request.isForMainFrame) {
                                            loading = false
                                            pageError = error.description.toString()
                                        }
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        if (filePathCallback == null || fileChooserParams == null ||
                                            pickerInFlight || !trusted(webView?.url.orEmpty())
                                        ) return false
                                        return try {
                                            fileCallback = filePathCallback
                                            pickerInFlight = true
                                            filePicker.launch(fileChooserParams.createIntent())
                                            true
                                        } catch (_: ActivityNotFoundException) {
                                            fileCallback = null
                                            pickerInFlight = false
                                            false
                                        }
                                    }
                                }
                                setDownloadListener { url, agent, disposition, mime, _ ->
                                    enqueueDownload(ctx, url, agent, disposition, mime)
                                }
                                loadUrl(resumeUrl)
                            }
                        },
                        onRelease = { released ->
                            val callback = fileCallback
                            fileCallback = null
                            callback?.onReceiveValue(null)
                            (released.parent as? ViewGroup)?.removeView(released)
                            released.destroy()
                            if (webView === released) webView = null
                        }
                    )
                }
            }
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
            pageError?.let { error ->
                Column(
                    Modifier.align(Alignment.Center).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(error)
                    Button(onClick = {
                        pageError = null
                        if (rendererRestartRequired) {
                            rendererRestartRequired = false
                            rendererRetryUsed = false
                            loading = true
                            resumeUrl = HOME
                        } else {
                            webView?.reload()
                        }
                    }) { Text("Retry") }
                }
            }
        }
        if (confirmExit) {
            AlertDialog(
                onDismissRequest = { confirmExit = false },
                title = { Text("Leave NovelAI?") },
                text = { Text("Make sure your work is saved before leaving.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmExit = false
                        context.finish()
                    }) { Text("Exit") }
                },
                dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Stay") } }
            )
        }
    }
    BackHandler {
        if (confirmExit) {
            confirmExit = false
        } else if (webView?.canGoBack() == true) {
            webView?.goBack()
        } else {
            confirmExit = true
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
