package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** The full-screen page shown during a block, drawn over everything by the accessibility service. */
class BlockScreen(private val service: AccessibilityService) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var page: Page? = null
    private var until = 0L
    private var visits = 0
    private var ticks = 0

    private val tick = object : Runnable {
        override fun run() {
            page?.time?.text = countdown(until - System.currentTimeMillis())
            page?.turnLights(ticks++ / 2 % 2 == 0)
            handler.postDelayed(this, 1_000)
        }
    }

    fun show(app: String, until: Long, isNight: Boolean) {
        if (until != this.until) visits = 0
        this.until = until
        if (page == null) {
            visits++
            val line = Lines.blocked(
                app, isNight, clockAt(service, until), clockAt(service, System.currentTimeMillis()), visits,
            )
            page = Page(line, isNight).also { windowManager.addView(it.root, layoutParams()) }
        }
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

    private inner class Page(line: String, isNight: Boolean) {
        private val metrics = service.resources.displayMetrics
        private val isShort = metrics.heightPixels / metrics.density < 560
        private fun dp(value: Int) = (value * metrics.density).toInt()
        private fun text(size: Float, color: Long, font: Int = R.font.departure_mono) = TextView(service).apply {
            textSize = size
            setTextColor(color.toInt())
            typeface = service.resources.getFont(font)
        }
        private fun frame(width: Int) = GradientDrawable().apply {
            setColor(Palette.INK.toInt())
            setStroke(dp(width), Palette.CREAM.toInt())
        }

        private val red = View(service).apply { setBackgroundColor(Palette.SIREN_RED.toInt()) }
        private val blue = View(service).apply { setBackgroundColor(Palette.SIREN_BLUE.toInt()) }
        private val isAnimated = ValueAnimator.areAnimatorsEnabled()

        val time = text(38f, Palette.YELLOW, R.font.press_start).apply { gravity = Gravity.CENTER }

        /** Slow on purpose: fast flashing wakes people up, and can be harmful. */
        fun turnLights(redOn: Boolean) {
            if (!isAnimated) return
            red.alpha = if (redOn) 1f else 0.3f
            blue.alpha = if (redOn) 0.3f else 1f
        }

        val root = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor((if (isNight) Palette.NIGHT_SKY else Palette.DAY_SKY).toInt())
            val full = LinearLayout.LayoutParams.MATCH_PARENT
            val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
            if (!isShort) {
                addView(
                    LinearLayout(service).apply {
                        setBackgroundColor(Palette.INK.toInt())
                        addView(red, LinearLayout.LayoutParams(0, full, 1f))
                        addView(blue, LinearLayout.LayoutParams(0, full, 1f))
                    },
                    LinearLayout.LayoutParams(full, dp(88)),
                )
                addView(
                    text(21f, Palette.CREAM, R.font.press_start).apply {
                        text = "STOP RIGHT\nTHERE!"
                        gravity = Gravity.CENTER
                        setLineSpacing(dp(10).toFloat(), 1f)
                    },
                    LinearLayout.LayoutParams(full, wrap).apply { topMargin = dp(32) },
                )
            }
            addView(time, LinearLayout.LayoutParams(full, wrap).apply { topMargin = dp(24) })
            addView(
                ImageView(service).apply {
                    setImageDrawable(
                        BitmapDrawable(service.resources, drawScene(58, isNight, Mood.SHOUTING, true)).apply { isFilterBitmap = false },
                    )
                    scaleType = ImageView.ScaleType.FIT_END
                },
                LinearLayout.LayoutParams(full, 0, 1f),
            )
            addView(
                LinearLayout(service).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Palette.INK.toInt())
                    setPadding(dp(10), dp(10), dp(10), dp(if (isShort) 10 else 36))
                    addView(
                        text(17f, Palette.CREAM).apply {
                            text = line
                            minLines = if (isShort) 1 else 3
                            setLineSpacing(dp(3).toFloat(), 1f)
                            background = LayerDrawable(arrayOf(frame(4), frame(2))).apply {
                                val gap = dp(7)
                                setLayerInset(1, gap, gap, gap, gap)
                            }
                            setPadding(dp(22), dp(20), dp(22), dp(20))
                        },
                        LinearLayout.LayoutParams(full, wrap),
                    )
                    addView(
                        text(18f, Palette.INK).apply {
                            text = if (isNight) "GO TO BED" else "MOVE ALONG"
                            gravity = Gravity.CENTER
                            setBackgroundColor(Palette.YELLOW.toInt())
                            isClickable = true
                            accessibilityDelegate = ButtonRole
                            setOnClickListener { hide() }
                        },
                        LinearLayout.LayoutParams(full, dp(60)).apply { topMargin = dp(10) },
                    )
                },
                LinearLayout.LayoutParams(full, wrap),
            )
        }
    }

    private object ButtonRole : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = android.widget.Button::class.java.name
        }
    }
}

/** 502000 -> "08:22", 3600000 -> "1:00:00" */
fun countdown(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    return if (s < 3600) "%02d:%02d".format(s / 60, s % 60) else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
