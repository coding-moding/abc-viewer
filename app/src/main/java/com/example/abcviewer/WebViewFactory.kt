package com.example.abcviewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.GestureDetector
import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject

object WebViewFactory {
  var currentAbcText: String = ""

  @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
  fun create(
    context: Context,
    enableBuiltInZoom: Boolean,
    onDoubleTap: () -> Unit
  ): WebView {
    val webView = WebView(context)
    webView.setBackgroundColor(Color.TRANSPARENT)

    webView.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      allowFileAccess = true
      builtInZoomControls = enableBuiltInZoom
      displayZoomControls = false
      setSupportZoom(enableBuiltInZoom)
      useWideViewPort = true
      loadWithOverviewMode = false
    }

    val doubleTapDetector = GestureDetector(
      context,
      object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
          onDoubleTap()
          return true
        }
      }
    )

    webView.setOnTouchListener { _, event ->
      doubleTapDetector.onTouchEvent(event)
      false
    }

    webView.webViewClient = object : WebViewClient() {
      override fun onPageFinished(view: WebView, url: String?) {
        if (currentAbcText.isNotEmpty()) {
          loadAbcIntoWebView(view, currentAbcText)
        }
      }
    }

    webView.loadUrl("file:///android_asset/index.html")
    return webView
  }

  fun loadAbcIntoWebView(webView: WebView?, abcText: String) {
    currentAbcText = abcText
    val escaped = JSONObject.quote(abcText)
    webView?.evaluateJavascript("window.renderAbc($escaped);", null)
  }
}
