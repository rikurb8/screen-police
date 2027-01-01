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

/** What the cop says about a night, and how he looks saying it. */
data class Verdict(val mood: Mood, val line: String)

fun verdict(night: Night): Verdict = when {
    night.comebacks >= 3 -> Verdict(Mood.SHOUTING, "You came back ${times(night.comebacks)}. I counted.")
    night.comebacks > 0 -> Verdict(Mood.STERN, "You came back ${times(night.comebacks)}. I said no.")
    night.locks > 0 -> Verdict(Mood.WATCHING, "I had to lock up ${times(night.locks)}. You stayed away.")
    night.lastSeen > 0 -> Verdict(Mood.RELAXED, "You stopped on your own. Good.")
    else -> Verdict(Mood.RELAXED, "Nothing to report. Clean night.")
}

fun times(n: Int): String = when (n) {
    1 -> "once"
    2 -> "twice"
    else -> "$n times"
}

/** To the nearest minute, but never 0 when there was some use. */
fun usedMinutes(ms: Long): Int = if (ms <= 0) 0 else ((ms + MINUTE_MS / 2) / MINUTE_MS).toInt().coerceAtLeast(1)

fun usedTime(ms: Long): String = duration(usedMinutes(ms))

fun duration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** Minutes after midnight as the phone shows time. */
fun clock(context: Context, minute: Int): String =
    if (DateFormat.is24HourFormat(context)) "%02d:%02d".format(minute / 60, minute % 60)
    else "%d:%02d %s".format((minute / 60 + 11) % 12 + 1, minute % 60, if (minute < 720) "AM" else "PM")

fun clockAt(context: Context, epochMs: Long): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return clock(context, time.hour * 60 + time.minute)
}
