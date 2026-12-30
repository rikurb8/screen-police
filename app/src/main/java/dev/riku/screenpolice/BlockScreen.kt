package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** The full-screen "go to sleep" page, drawn over everything by the accessibility service. */
class BlockScreen(private val service: AccessibilityService) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var message: TextView? = null
    private var label = ""
    private var until = 0L

    private val tick = object : Runnable {
        override fun run() {
            message?.text = "$label is back in ${countdown(until - System.currentTimeMillis())}"
            handler.postDelayed(this, 1_000)
        }
    }

    fun show(label: String, until: Long) {
        this.label = label
        this.until = until
        if (view == null) add()
        handler.removeCallbacks(tick)
        tick.run()
    }

    fun hide() {
        handler.removeCallbacks(tick)
        view?.let(windowManager::removeView)
        view = null
        message = null
    }

    private fun add() {
        val density = service.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun text(size: Float, color: Int) = TextView(service).apply {
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
        }
        val body = text(20f, Color.rgb(190, 196, 225))
        val root = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
            setBackgroundColor(Color.rgb(16, 19, 38))
            addView(text(64f, Color.WHITE).apply { text = "🌙" })
            addView(text(34f, Color.WHITE).apply { text = "Go to sleep" })
            addView(body.apply { setPadding(0, dp(12), 0, dp(40)) })
            addView(
                Button(service).apply {
                    text = "Good night"
                    setOnClickListener { hide() }
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
            )
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply {
            title = "Screen Police block"
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        windowManager.addView(root, params)
        view = root
        message = body
    }
}

/** 502000 -> "8:22" */
fun countdown(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
