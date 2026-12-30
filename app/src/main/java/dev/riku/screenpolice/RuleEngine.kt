package dev.riku.screenpolice

import java.time.ZonedDateTime

const val MINUTE_MS = 60_000L

data class Rule(
    val enabled: Boolean = true,
    val packages: Set<String> = emptySet(),
    /** Minutes after midnight. An end at or before the start is on the next day. */
    val startMinute: Int = 0,
    val endMinute: Int = 6 * 60,
    val allowanceMinutes: Int = 30,
    val blockMinutes: Int = 10,
)

/** Tonight's progress. Times are epoch milliseconds; 0 means none. */
data class Progress(
    val windowStart: Long = 0,
    val usedMs: Long = 0,
    val blockedUntil: Long = 0,
)

enum class Phase { OFF, ALLOWED, BLOCKED }

data class Step(
    val phase: Phase,
    val progress: Progress,
    /** How long until the phase can change, given whether a chosen app stays visible. */
    val nextCheckMs: Long,
)

object RuleEngine {
    /**
     * Moves [progress] on to [now]. [usedSinceLastMs] is how long a chosen app was visible since the last step;
     * [visible] is whether one is visible from now on.
     */
    fun step(rule: Rule, progress: Progress, now: ZonedDateTime, usedSinceLastMs: Long, visible: Boolean): Step {
        val nowMs = now.toInstant().toEpochMilli()
        if (!rule.enabled || rule.packages.isEmpty()) return Step(Phase.OFF, Progress(), Long.MAX_VALUE)

        val window = windowAt(rule, now)
            ?: return Step(Phase.OFF, Progress(), nextStart(rule, now) - nowMs)
        val (start, end) = window
        val allowanceMs = rule.allowanceMinutes * MINUTE_MS
        val blockMs = rule.blockMinutes * MINUTE_MS

        var p = if (progress.windowStart == start) progress else Progress(windowStart = start)

        if (p.blockedUntil > 0) {
            // Never longer than one block, even when the clock was set back.
            val until = minOf(p.blockedUntil, nowMs + blockMs, end)
            if (nowMs < until) {
                return Step(Phase.BLOCKED, p.copy(blockedUntil = until), until - nowMs)
            }
            p = Progress(windowStart = start)
            // Time during the block is not use.
            return allowed(p, allowanceMs, end - nowMs, visible)
        }

        val used = p.usedMs + usedSinceLastMs.coerceIn(0, nowMs - start)
        if (used >= allowanceMs) {
            val until = minOf(nowMs + blockMs, end)
            return Step(Phase.BLOCKED, Progress(start, 0, until), until - nowMs)
        }
        return allowed(p.copy(usedMs = used), allowanceMs, end - nowMs, visible)
    }

    private fun allowed(p: Progress, allowanceMs: Long, untilEndMs: Long, visible: Boolean) = Step(
        Phase.ALLOWED,
        p,
        if (visible) minOf(allowanceMs - p.usedMs, untilEndMs) else untilEndMs,
    )

    /** The active window containing [now], as start (inclusive) and end (exclusive), or null outside active hours. */
    fun windowAt(rule: Rule, now: ZonedDateTime): Pair<Long, Long>? {
        val nowMs = now.toInstant().toEpochMilli()
        return listOf(-1L, 0L).map { windowStarting(rule, now, it) }.lastOrNull { nowMs >= it.first && nowMs < it.second }
    }

    private fun nextStart(rule: Rule, now: ZonedDateTime): Long {
        val nowMs = now.toInstant().toEpochMilli()
        return listOf(0L, 1L, 2L).map { windowStarting(rule, now, it).first }.first { it > nowMs }
    }

    private fun windowStarting(rule: Rule, now: ZonedDateTime, dayOffset: Long): Pair<Long, Long> {
        val day = now.toLocalDate().plusDays(dayOffset)
        val endDay = if (rule.endMinute <= rule.startMinute) day.plusDays(1) else day
        fun at(date: java.time.LocalDate, minute: Int) =
            date.atTime(minute / 60, minute % 60).atZone(now.zone).toInstant().toEpochMilli()
        return at(day, rule.startMinute) to at(endDay, rule.endMinute)
    }
}
