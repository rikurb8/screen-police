package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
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
    private var shownAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            val page = page ?: return
            page.time.text = countdown(until - System.currentTimeMillis())
            page.animate(SystemClock.uptimeMillis() - shownAt)
            handler.postDelayed(this, if (page.isAnimated) FRAME_MS else 1_000)
        }
    }

    /** Returns whether it opened now, not before. */
    fun show(app: String, until: Long, isNight: Boolean): Boolean {
        if (until != this.until) visits = 0
        this.until = until
        val isNew = page == null
        if (isNew) {
            visits++
            shownAt = SystemClock.uptimeMillis()
            val line = Lines.blocked(
                app, isNight, clockAt(service, until), clockAt(service, System.currentTimeMillis()), visits,
            )
            page = Page(line, isNight).also { windowManager.addView(it.root, layoutParams()) }
        }
        handler.removeCallbacks(tick)
        tick.run()
        return isNew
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

    private inner class Page(private val line: String, private val isNight: Boolean) {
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
        val isAnimated = ValueAnimator.areAnimatorsEnabled()
        private val scene = ImageView(service).apply { scaleType = ImageView.ScaleType.FIT_END }
        private val speech = text(17f, Palette.CREAM)
        private var frame: Frame? = null
        private var lettersShown = -1

        val time = text(38f, Palette.YELLOW, R.font.press_start).apply { gravity = Gravity.CENTER }

        /** [ms] since the page opened. He raises his hand, says his line, then stands there breathing. */
        fun animate(ms: Long) {
            val next = if (isAnimated) Frame.at(ms, Mood.SHOUTING, line.length) else Frame.STILL
            if (next != frame) {
                frame = next
                scene.setImageDrawable(
                    BitmapDrawable(service.resources, drawScene(58, isNight, Mood.SHOUTING, next)).apply { isFilterBitmap = false },
                )
            }
            val letters = if (isAnimated) ((ms - Frame.HAND_MS) / Frame.MS_PER_LETTER).coerceIn(0, line.length.toLong()).toInt() else line.length
            if (letters != lettersShown) {
                lettersShown = letters
                // The rest is there but unseen, so the box doesn't grow and screen readers get the whole line.
                speech.text = SpannableString(line).apply {
                    setSpan(ForegroundColorSpan(Color.TRANSPARENT), letters, line.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            if (!isAnimated) return
            // Slow on purpose: fast flashing wakes people up, and can be harmful.
            val redOn = ms / 2_000 % 2 == 0L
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
            addView(scene, LinearLayout.LayoutParams(full, 0, 1f))
            addView(
                LinearLayout(service).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Palette.INK.toInt())
                    setPadding(dp(10), dp(10), dp(10), dp(if (isShort) 10 else 36))
                    addView(
                        speech.apply {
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

    private companion object {
        const val FRAME_MS = 50L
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
