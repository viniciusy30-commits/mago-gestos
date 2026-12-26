package com.magogestos.app

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
class JogoView(c: Context) : WebView(c) {
    init { settings.javaScriptEnabled = true; loadUrl("file:///android_asset/jogo.html") }
    var status: String = ""
        set(v) { field = v; evaluateJavascript("if(window.s)s.textContent=${JSONObject.quote(v)}", null) }
    fun mao(p: String, armado: Boolean) = evaluateJavascript("if(window.mao)mao($p,$armado)", null)
    fun esmagar() = evaluateJavascript("esmagar()", null)
    fun cortar(dx: Float, dy: Float) = evaluateJavascript("cortar($dx,$dy)", null)
}
