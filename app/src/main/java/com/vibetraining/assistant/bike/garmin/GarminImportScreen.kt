package com.vibetraining.assistant.bike.garmin

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.vibetraining.assistant.ui.theme.ScreenTitle
import java.io.File

/**
 * Garmin Connect's own website inside Vibe. He signs in on Garmin's page
 * (Vibe never sees the password; the WebView keeps Garmin's cookies), and on
 * the Import page the ride file is handed over when he taps Browse, so he only
 * has to tap Import. With [rideFile] null it is just a place to sign in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GarminImportScreen(rideFile: File?, onClose: () -> Unit) {
    val context = LocalContext.current
    val rideUri = remember(rideFile) { rideFile?.let { GarminImport.uriFor(context, it) } }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableStateOf(0) }
    var attached by remember { mutableStateOf(false) }
    var pendingCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // Fallback picker if Garmin's page asks for a file when there's no ride to hand over.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingCallback?.onReceiveValue(uri?.let { arrayOf(it) })
        pendingCallback = null
    }

    fun close() {
        CookieManager.getInstance().flush()
        onClose()
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else close()
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingCallback?.onReceiveValue(null)
            CookieManager.getInstance().flush()
            webView?.destroy()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ScreenTitle(if (rideFile != null) "Send to Garmin" else "Garmin sign-in") },
                navigationIcon = { IconButton(onClick = { close() }) { Icon(Icons.Default.Close, contentDescription = "Close") } },
                actions = { TextButton(onClick = { webView?.loadUrl(GarminImport.IMPORT_URL) }) { Text("Import page") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Text(
                    when {
                        rideFile == null -> "Sign in on Garmin's page once. Garmin keeps you signed in here for the next rides."
                        attached -> "Ride attached. Tap Import Data on Garmin's page."
                        else -> "Sign in if Garmin asks, then tap Browse on the Import page. Your ride is attached for you."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        // Same as GameView: left at WRAP_CONTENT, the page is laid out with no height
                        // and Garmin shows its top bar over a white screen.
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url
                                if (url.scheme == "https" && GarminImport.isGarminHost(url.host)) return false
                                // Anything outside Garmin opens in the phone's browser.
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                                return true
                            }
                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { progress = 1 }
                            override fun onPageFinished(view: WebView, url: String?) { progress = 100 }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                            override fun onShowFileChooser(
                                view: WebView,
                                callback: ValueCallback<Array<Uri>>,
                                params: FileChooserParams,
                            ): Boolean {
                                pendingCallback?.onReceiveValue(null)
                                pendingCallback = null
                                if (rideUri != null) {
                                    callback.onReceiveValue(arrayOf(rideUri))
                                    attached = true
                                } else {
                                    pendingCallback = callback
                                    picker.launch(arrayOf("*/*"))
                                }
                                return true
                            }
                        }
                        loadUrl(if (rideFile != null) GarminImport.IMPORT_URL else GarminImport.SIGN_IN_URL)
                        webView = this
                    }
                },
            )
        }
    }
}

object GarminImport {
    const val IMPORT_URL = "https://connect.garmin.com/app/import-data"
    const val SIGN_IN_URL = "https://connect.garmin.com/app/"

    fun isGarminHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == "garmin.com" || h.endsWith(".garmin.com")
    }

    /** Ride files for Garmin live in cache/garmin, shared through the app's FileProvider. */
    fun rideFile(context: Context, baseName: String): File =
        File(File(context.cacheDir, "garmin").apply { mkdirs() }, "$baseName.fit")

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
}
