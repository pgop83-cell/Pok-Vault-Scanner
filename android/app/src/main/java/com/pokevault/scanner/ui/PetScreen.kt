package com.pokevault.scanner.ui

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray

/**
 * Pestaña Mascota: el tamagotchi (port de TamaPoke, ver pet/LICENSE.md) es una página web
 * incluida en el APK (assets/pet) que se muestra en un WebView. Funciona sin conexión y
 * guarda la partida en el almacenamiento local del WebView.
 */
object PetBridge {
    private const val PREFS = "pokevault_pet_bridge"
    private const val KEY = "saved_cards"

    /** Lo llama el escáner al guardar una carta: la mascota se alegra la próxima vez que se vea. */
    fun cardSaved(context: Context, name: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        list.put(name)
        while (list.length() > 20) list.remove(0)
        prefs.edit().putString(KEY, list.toString()).apply()
    }

    fun take(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY, "[]") ?: "[]"
        prefs.edit().remove(KEY).apply()
        return value
    }
}

private class NativeApi(private val context: Context) {
    @JavascriptInterface
    fun takeSavedCards(): String = PetBridge.take(context)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PetScreen() {
    var webView: WebView? = null
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val loader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                .addPathHandler("/res/", WebViewAssetLoader.ResourcesPathHandler(ctx)) // las letras de la app
                .build()
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                // Transparente: detrás se ve el mundo elegido por el niño.
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                addJavascriptInterface(NativeApi(ctx.applicationContext), "PokeVaultNative")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        loader.shouldInterceptRequest(request.url)

                    // Los enlaces de créditos se abren fuera, en el navegador.
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url
                        if (url.host == "appassets.androidplatform.net") return false
                        runCatching {
                            view.context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url))
                        }
                        return true
                    }
                }
                loadUrl("https://appassets.androidplatform.net/assets/pet/app.html")
                webView = this
            }
        },
    )
    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                // guarda la partida antes de cerrar la pestaña
                evaluateJavascript("document.dispatchEvent(new Event('visibilitychange'))", null)
                onPause()
            }
        }
    }
}
