package com.vibetraining.assistant.bike.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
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
    chaser: String? = null,
    coach: String = "sarge",
    chaseAll: Boolean = false,
) {
    var ready by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                // An AndroidView defaults to WRAP_CONTENT, and a WebView sized that way lays its page out
                // with no height, so the game canvas came out 0 px tall: a black box on the phone.
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                        Log.d("VibeGame", "${m.messageLevel()} ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                        return true
                    }
                }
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
    LaunchedEffect(ready, theme, rider, stepsJson, chaser, coach, chaseAll) {
        if (!ready) return@LaunchedEffect
        val chaserJs = chaser?.let { JSONObject.quote(it) } ?: "null"
        web?.evaluateJavascript(
            "vibe.init(${JSONObject.quote(theme)}, $stepsJson, ${JSONObject.quote(rider)}, $chaserJs, ${JSONObject.quote(coach)}, $chaseAll)", null,
        )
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
