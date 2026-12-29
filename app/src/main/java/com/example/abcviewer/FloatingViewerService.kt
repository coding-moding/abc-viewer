package com.example.abcviewer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max

class FloatingViewerService : Service() {
  private lateinit var windowManager: WindowManager
  private lateinit var container: FloatingTouchContainer
  private lateinit var params: WindowManager.LayoutParams
  private var webView: WebView? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    startForegroundNotification()

    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val metrics = resources.displayMetrics
    val initWidth = (metrics.widthPixels * 0.75f).toInt()
    val initHeight = (metrics.heightPixels * 0.45f).toInt()

    params = WindowManager.LayoutParams(
      initWidth,
      initHeight,
      WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
      PixelFormat.TRANSLUCENT
    ).apply {
      gravity = Gravity.TOP or Gravity.START
      x = (metrics.widthPixels - initWidth) / 2
      y = (metrics.heightPixels - initHeight) / 3
    }

    container = FloatingTouchContainer(this)
    updateContainerBorder()

    webView = WebViewFactory.create(
      context = this,
      enableBuiltInZoom = false,
      onDoubleTap = { returnToFullScreen() }
    )

    val pad = (3 * metrics.density).toInt()
    container.setPadding(pad, pad, pad, pad)
    container.addView(
      webView,
      FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
      )
    )

    windowManager.addView(container, params)
  }

  private fun updateContainerBorder() {
    val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val bg = GradientDrawable().apply {
      setColor(if (isDark) Color.parseColor("#121212") else Color.WHITE)
      setStroke(
        (2 * resources.displayMetrics.density).toInt(),
        if (isDark) Color.parseColor("#555555") else Color.parseColor("#CCCCCC")
      )
      cornerRadius = 12 * resources.displayMetrics.density
    }
    container.background = bg
  }

  private fun returnToFullScreen() {
    val intent = Intent(this, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    startActivity(intent)
    stopSelf()
  }

  private fun startForegroundNotification() {
    val channelId = "abc_floating_channel"
    val channel = NotificationChannel(
      channelId,
      "Floating ABC Viewer",
      NotificationManager.IMPORTANCE_LOW
    )
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(channel)

    val notification = Notification.Builder(this, channelId)
      .setContentTitle("ABC Viewer Floating")
      .setContentText("Double-tap overlay to return to full screen")
      .setSmallIcon(android.R.drawable.ic_media_play)
      .build()

    startForeground(1, notification)
  }

  override fun onDestroy() {
    if (::container.isInitialized) {
      windowManager.removeView(container)
    }
    webView?.destroy()
    webView = null
    super.onDestroy()
  }

  /**
   * Intercepts 2-pointer pinch/drag gestures to independently scale width & height
   * (changing aspect ratio) and move the floating window, while letting 1-pointer
   * events pass directly into WebView for content scrolling/panning.
   */
  inner class FloatingTouchContainer(context: Context) : FrameLayout(context) {
    private var isPinchingWindow = false
    private var initialSpanX = 1f
    private var initialSpanY = 1f
    private var initialWidth = 0
    private var initialHeight = 0
    private var initialWinX = 0
    private var initialWinY = 0
    private var initialFocusRawX = 0f
    private var initialFocusRawY = 0f

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
      if (ev.pointerCount >= 2) {
        if (!isPinchingWindow) {
          isPinchingWindow = true
          beginWindowTransform(ev)
        }
        return true
      }
      if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
        isPinchingWindow = false
      }
      return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
      if (event.pointerCount >= 2 && isPinchingWindow) {
        if (event.actionMasked == MotionEvent.ACTION_MOVE) {
          val metrics = resources.displayMetrics
          val minSpan = 48f * metrics.density

          val spanX = max(minSpan, computeSpanX(event))
          val spanY = max(minSpan, computeSpanY(event))
          val focusRawX = computeRawFocusX(event)
          val focusRawY = computeRawFocusY(event)

          val scaleX = (spanX / initialSpanX).coerceIn(0.3f, 3.5f)
          val scaleY = (spanY / initialSpanY).coerceIn(0.3f, 3.5f)

          val minW = (140 * metrics.density).toInt()
          val minH = (90 * metrics.density).toInt()
          val maxW = (metrics.widthPixels * 1.5f).toInt()
          val maxH = (metrics.heightPixels * 1.5f).toInt()

          val newW = (initialWidth * scaleX).toInt().coerceIn(minW, maxW)
          val newH = (initialHeight * scaleY).toInt().coerceIn(minH, maxH)

          val dx = (focusRawX - initialFocusRawX).toInt()
          val dy = (focusRawY - initialFocusRawY).toInt()

          params.width = newW
          params.height = newH
          params.x = initialWinX + dx - (newW - initialWidth) / 2
          params.y = initialWinY + dy - (newH - initialHeight) / 2

          windowManager.updateViewLayout(this, params)
        }
        return true
      }

      if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
        isPinchingWindow = false
      }
      return super.onTouchEvent(event)
    }

    private fun beginWindowTransform(ev: MotionEvent) {
      val minSpan = 48f * resources.displayMetrics.density
      initialSpanX = max(minSpan, computeSpanX(ev))
      initialSpanY = max(minSpan, computeSpanY(ev))
      initialWidth = params.width
      initialHeight = params.height
      initialWinX = params.x
      initialWinY = params.y
      initialFocusRawX = computeRawFocusX(ev)
      initialFocusRawY = computeRawFocusY(ev)
    }

    private fun computeSpanX(ev: MotionEvent): Float = abs(ev.getX(0) - ev.getX(1))

    private fun computeSpanY(ev: MotionEvent): Float = abs(ev.getY(0) - ev.getY(1))

    private fun computeRawFocusX(ev: MotionEvent): Float {
      val offsetX = ev.rawX - ev.x
      return offsetX + (ev.getX(0) + ev.getX(1)) / 2f
    }

    private fun computeRawFocusY(ev: MotionEvent): Float {
      val offsetY = ev.rawY - ev.y
      return offsetY + (ev.getY(0) + ev.getY(1)) / 2f
    }
  }
}
