package com.vibetraining.assistant.bike.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One block of the session as the game sees it: kind is warm, hard, easy or cool. */
data class GameStep(val kind: String, val seconds: Int)

/**
 * Hosts the side-scroller (assets/game). The game is plain JavaScript so its look
 * can be swapped by key without touching the ride logic; Kotlin only sends the
 * session's blocks once and the live state a few times a second.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GameView(
    theme: String,
    rider: String,
    steps: List<GameStep>,
    elapsedMillis: Long,
    chaserGap: Float,
    underTarget: Boolean,
    cadence: Int,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    var ready by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                setBackgroundColor(Color.BLACK)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) { ready = true }
                }
                loadUrl("file:///android_asset/game/index.html")
                web = this
            }
        },
    )

    val stepsJson = remember(steps) {
        JSONArray().apply { steps.forEach { put(JSONObject().put("kind", it.kind).put("seconds", it.seconds)) } }.toString()
    }
    LaunchedEffect(ready, theme, rider, stepsJson) {
        if (ready) web?.evaluateJavascript("vibe.init(${JSONObject.quote(theme)}, $stepsJson, ${JSONObject.quote(rider)})", null)
    }
    LaunchedEffect(ready, elapsedMillis, chaserGap, underTarget, cadence, running) {
        if (!ready) return@LaunchedEffect
        val js = String.format(
            Locale.US, "vibe.update(%.3f, %.3f, %b, %d, %b)",
            elapsedMillis / 1000.0, chaserGap, underTarget, cadence, running,
        )
        web?.evaluateJavascript(js, null)
    }
    DisposableEffect(Unit) {
        onDispose { web?.destroy(); web = null }
    }
}

/** A small looping picture of one rider pedalling, for the rider picker. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RiderPreview(rider: String, theme: String, modifier: Modifier = Modifier) {
    var ready by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                setBackgroundColor(Color.BLACK)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) { ready = true }
                }
                loadUrl("file:///android_asset/game/rider.html")
                web = this
            }
        },
    )
    LaunchedEffect(ready, rider, theme) {
        if (ready) web?.evaluateJavascript("vibeRider.show(${JSONObject.quote(rider)}, ${JSONObject.quote(theme)})", null)
    }
    DisposableEffect(Unit) {
        onDispose { web?.destroy(); web = null }
    }
}
