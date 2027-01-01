package dev.riku.screenpolice

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId

/** What the cop says. */
object Lines {
    /** On the block screen. [visit] counts how often it was shown during this block, from 1. */
    fun blocked(app: String, isNight: Boolean, until: String, now: String, visit: Int): String {
        if (visit == 1) return if (isNight) "Time's up. $app is locked until $until. Go to bed." else "Time's up. $app is locked until $until. Stretch your legs."
        val more = if (isNight) {
            listOf(
                "You again? It's still no until $until.",
                "It's $now. Nothing good happens on $app at $now.",
                "I have all night. You don't.",
                "Put the phone down. Slowly.",
            )
        } else {
            listOf(
                "You again? It's still no until $until.",
                "Move along. Nothing to scroll here.",
                "Try a window. It scrolls by itself.",
                "I can stand here all day.",
            )
        }
        return more[(visit - 2) % more.size]
    }

    /** In the app, while there is use left. */
    fun allowed(minutesLeft: Int, isNight: Boolean, isLow: Boolean): String = when {
        isLow -> "$minutesLeft min left. Wrap it up."
        isNight -> "$minutesLeft min left. Then I step in."
        else -> "$minutesLeft min. Use it well."
    }
}

/** Minutes after midnight as the phone shows time. */
fun clock(context: Context, minute: Int): String =
    if (DateFormat.is24HourFormat(context)) "%02d:%02d".format(minute / 60, minute % 60)
    else "%d:%02d %s".format((minute / 60 + 11) % 12 + 1, minute % 60, if (minute < 720) "AM" else "PM")

fun clockAt(context: Context, epochMs: Long): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return clock(context, time.hour * 60 + time.minute)
}
