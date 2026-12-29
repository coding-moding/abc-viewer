package com.example.abcviewer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
  private var webView: WebView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Close any active floating window when returning to full screen
    stopService(Intent(this, FloatingViewerService::class.java))

    webView = WebViewFactory.create(
      context = this,
      enableBuiltInZoom = true,
      onDoubleTap = { enterFloatingMode() }
    )
    setContentView(webView)

    handleIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    stopService(Intent(this, FloatingViewerService::class.java))
    handleIntent(intent)
  }

  private fun handleIntent(intent: Intent?) {
    val uri: Uri? = intent?.data
    if (uri != null) {
      readUriText(uri)?.let { text ->
        WebViewFactory.loadAbcIntoWebView(webView, text)
      }
    } else if (WebViewFactory.currentAbcText.isEmpty()) {
      // If launched from launcher without a file, open file picker
      val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
      }
      @Suppress("DEPRECATION")
      startActivityForResult(picker, 1001)
    }
  }

  @Deprecated("Deprecated in Java")
  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode == 1001 && resultCode == RESULT_OK) {
      data?.data?.let { uri ->
        readUriText(uri)?.let { text ->
          WebViewFactory.loadAbcIntoWebView(webView, text)
        }
      }
    } else if (requestCode == 1002 && Settings.canDrawOverlays(this)) {
      startFloatingService()
    }
  }

  private fun readUriText(uri: Uri): String? {
    return try {
      contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    } catch (e: Exception) {
      Toast.makeText(this, "Cannot read file: ${e.message}", Toast.LENGTH_SHORT).show()
      null
    }
  }

  private fun enterFloatingMode() {
    if (!Settings.canDrawOverlays(this)) {
      Toast.makeText(this, "Grant 'Display over other apps' permission", Toast.LENGTH_LONG).show()
      val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:$packageName")
      )
      @Suppress("DEPRECATION")
      startActivityForResult(intent, 1002)
      return
    }
    startFloatingService()
  }

  private fun startFloatingService() {
    val serviceIntent = Intent(this, FloatingViewerService::class.java)
    ContextCompat.startForegroundService(this, serviceIntent)
    moveTaskToBack(true)
  }

  override fun onDestroy() {
    webView?.destroy()
    webView = null
    super.onDestroy()
  }
}
