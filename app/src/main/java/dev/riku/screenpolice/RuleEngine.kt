package dev.riku.screenpolice

import java.time.LocalDate
import java.time.ZonedDateTime

const val MINUTE_MS = 60_000L

/** After [allowanceMinutes] of use, the chosen apps are blocked for [blockMinutes]. */
data class Limit(val allowanceMinutes: Int, val blockMinutes: Int) {
    val allowanceMs get() = allowanceMinutes * MINUTE_MS
    val blockMs get() = blockMinutes * MINUTE_MS
}

data class Rule(
    val enabled: Boolean = true,
    val packages: Set<String> = emptySet(),
    /** Minutes after midnight. An end at or before the start is on the next day; equal means always night. */
    val nightStart: Int = 0,
    val nightEnd: Int = 6 * 60,
    val night: Limit = Limit(30, 10),
    val day: Limit = Limit(60, 10),
)

/** One night or one day: [start] inclusive, [end] exclusive, as epoch milliseconds. */
data class Period(val isNight: Boolean, val start: Long, val end: Long)

/** Use in the period that began at [periodStart], and any running block. Epoch milliseconds; 0 means none. */
data class Progress(
    val periodStart: Long = 0,
    val usedMs: Long = 0,
    val blockedUntil: Long = 0,
    /** Length of the running block; 0 for a block saved before lengths were stored. */
    val blockMs: Long = 0,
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
     * [visible] is whether one is visible from now on. Each night and each day starts with a full allowance, but a
     * running block always runs to its end.
     */
    fun step(rule: Rule, progress: Progress, now: ZonedDateTime, usedSinceLastMs: Long, visible: Boolean): Step {
        if (!rule.enabled || rule.packages.isEmpty()) return Step(Phase.OFF, progress, Long.MAX_VALUE)

        val nowMs = now.toInstant().toEpochMilli()
        val period = periodAt(rule, now)
        val limit = limitIn(rule, period)

        if (progress.blockedUntil > nowMs) {
            // Never longer than a whole block, even when the clock was set back.
            val until = minOf(progress.blockedUntil, nowMs + blockLength(rule, progress))
            return Step(Phase.BLOCKED, progress.copy(blockedUntil = until), until - nowMs)
        }

        val used = when {
            // A block just ended: time during it is not use.
            progress.blockedUntil > 0 -> 0
            progress.periodStart == period.start -> progress.usedMs + usedSinceLastMs.coerceAtLeast(0)
            else -> usedSinceLastMs.coerceIn(0, nowMs - period.start)
        }
        if (used >= limit.allowanceMs) {
            return Step(Phase.BLOCKED, Progress(period.start, 0, nowMs + limit.blockMs, limit.blockMs), limit.blockMs)
        }
        val untilEnd = period.end - nowMs
        return Step(
            Phase.ALLOWED,
            Progress(period.start, used),
            if (visible) minOf(limit.allowanceMs - used, untilEnd) else untilEnd,
        )
    }

    /**
     * Brings [progress] up to [now] with [oldRule], then keeps its use in the period running under [newRule].
     * Older progress and a block begun in an earlier period are left to [step].
     */
    fun changeRule(
        oldRule: Rule,
        newRule: Rule,
        progress: Progress,
        now: ZonedDateTime,
        usedSinceLastMs: Long,
        visible: Boolean,
    ): Progress {
        val stepped = step(oldRule, progress, now, usedSinceLastMs, visible).progress
        if (stepped.periodStart != periodAt(oldRule, now).start) return stepped
        return stepped.copy(periodStart = periodAt(newRule, now).start)
    }

    fun blockLength(rule: Rule, progress: Progress): Long =
        if (progress.blockMs > 0) progress.blockMs else maxOf(rule.day.blockMs, rule.night.blockMs)

    fun limitIn(rule: Rule, period: Period) = if (period.isNight) rule.night else rule.day

    fun periodAt(rule: Rule, now: ZonedDateTime): Period {
        val nowMs = now.toInstant().toEpochMilli()
        // Two days back to two ahead always has a night on both sides of now.
        val nights = (-2L..2L).map { nightStarting(rule, now, now.toLocalDate().plusDays(it)) }
        nights.lastOrNull { nowMs >= it.start && nowMs < it.end }?.let { return it }
        return Period(false, nights.last { it.end <= nowMs }.end, nights.first { it.start > nowMs }.start)
    }

    private fun nightStarting(rule: Rule, now: ZonedDateTime, day: LocalDate): Period {
        val endDay = if (rule.nightEnd <= rule.nightStart) day.plusDays(1) else day
        fun at(date: LocalDate, minute: Int) =
            date.atTime(minute / 60, minute % 60).atZone(now.zone).toInstant().toEpochMilli()
        return Period(true, at(day, rule.nightStart), at(endDay, rule.nightEnd))
    }
}
