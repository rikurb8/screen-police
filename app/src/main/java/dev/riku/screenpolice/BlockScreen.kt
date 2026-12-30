package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** The full-screen page shown during a block, drawn over everything by the accessibility service. */
class BlockScreen(private val service: AccessibilityService) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var page: Page? = null
    private var until = 0L
    private var blockMs = 1L

    private val tick = object : Runnable {
        override fun run() {
            val left = until - System.currentTimeMillis()
            page?.time?.text = countdown(left)
            page?.ring?.fraction = left.toFloat() / blockMs
            handler.postDelayed(this, 1_000)
        }
    }

    fun show(label: String, until: Long, blockMs: Long, isNight: Boolean) {
        this.until = until
        this.blockMs = blockMs
        val page = page ?: Page().also {
            page = it
            windowManager.addView(it.root, layoutParams())
        }
        page.title.text = if (isNight) "Go to sleep" else "Take a break"
        page.message.text = if (isNight) "$label can wait until you've rested." else "$label will be back soon."
        page.icon.setImageResource(if (isNight) R.drawable.ic_night else R.drawable.ic_day)
        val accent = (if (isNight) Palette.NIGHT else Palette.DAY).toInt()
        page.icon.imageTintList = ColorStateList.valueOf(accent)
        page.ring.color = accent
        handler.removeCallbacks(tick)
        tick.run()
    }

    fun hide() {
        handler.removeCallbacks(tick)
        page?.let { windowManager.removeView(it.root) }
        page = null
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.OPAQUE,
    ).apply {
        title = "Screen Police block"
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private inner class Page {
        private val density = service.resources.displayMetrics.density
        private fun dp(value: Int) = (value * density).toInt()
        private fun text(size: Float, color: Long, weight: Int = 400) = TextView(service).apply {
            textSize = size
            setTextColor(color.toInt())
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        }

        val icon = ImageView(service)
        val time = text(52f, Palette.TEXT, 300).apply { fontFeatureSettings = "tnum" }
        val ring = Ring(service)
        val title = text(30f, Palette.TEXT, 600)
        val message = text(17f, Palette.MUTED)

        private val dial = FrameLayout(service).apply {
            addView(ring, FrameLayout.LayoutParams(-1, -1))
            addView(
                LinearLayout(service).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    addView(icon, LinearLayout.LayoutParams(dp(32), dp(32)))
                    addView(time)
                },
                FrameLayout.LayoutParams(-1, -1),
            )
        }

        private val close = text(16f, Palette.TEXT, 500).apply {
            text = "OK"
            minWidth = dp(160)
            setPadding(dp(32), dp(16), dp(32), dp(16))
            background = GradientDrawable().apply {
                cornerRadius = dp(32).toFloat()
                setColor(Palette.RAISED.toInt())
            }
            setOnClickListener { hide() }
        }

        val root = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Palette.BACKGROUND_TOP.toInt(), Palette.BACKGROUND.toInt()),
            )
            addView(dial, LinearLayout.LayoutParams(dp(240), dp(240)))
            addView(title.apply { setPadding(0, dp(40), 0, dp(8)) })
            addView(message.apply { setPadding(0, 0, 0, dp(48)) })
            addView(close, LinearLayout.LayoutParams(-2, -2))
        }
    }

    private class Ring(context: Context) : View(context) {
        private val stroke = 10 * resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        var color = 0
        var fraction = 1f
            set(value) {
                field = value.coerceIn(0f, 1f)
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            val inset = stroke / 2
            paint.color = Palette.RAISED.toInt()
            canvas.drawArc(inset, inset, width - inset, height - inset, 0f, 360f, false, paint)
            paint.color = color
            canvas.drawArc(inset, inset, width - inset, height - inset, -90f, 360 * fraction, false, paint)
        }
    }
}

/** 502000 -> "8:22", 3600000 -> "1:00:00" */
fun countdown(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    return if (s < 3600) "%d:%02d".format(s / 60, s % 60) else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
