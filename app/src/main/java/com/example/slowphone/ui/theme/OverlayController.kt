package com.example.slowphone.ui.theme

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class OverlayController(private val context: Context) {

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var overlayView: FrameLayout? = null

    val isShowing: Boolean
        get() = overlayView != null

    fun show(seconds: Int, onFinished: () -> Unit) {
        handler.post {
            if (overlayView != null) return@post

            val textView = TextView(context).apply {
                textSize = 32f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }
            val root = FrameLayout(context).apply {
                setBackgroundColor(Color.parseColor("#E6000000"))
                addView(textView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            }
            val params = WindowManager.LayoutParams(
                MATCH_PARENT,
                MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            windowManager.addView(root, params)
            overlayView = root

            var remaining = seconds
            val tick = object : Runnable {
                override fun run() {
                    if (overlayView == null) return
                    if (remaining <= 0) {
                        hideNow()
                        onFinished()
                    } else {
                        textView.text = "ひと息つきましょう\nあと${remaining}秒"
                        remaining--
                        handler.postDelayed(this, 1000)
                    }
                }
            }
            handler.post(tick)
        }
    }

    fun hide() {
        handler.post { hideNow() }
    }

    private fun hideNow() {
        overlayView?.let { windowManager.removeView(it) }
        overlayView = null
    }
}