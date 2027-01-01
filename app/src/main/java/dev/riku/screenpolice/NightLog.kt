package dev.riku.screenpolice

import java.time.Instant
import java.time.ZonedDateTime

/** What happened in one night. Times are epoch milliseconds; [lastSeen] is 0 when no chosen app was opened. */
data class Night(
    val start: Long,
    val end: Long,
    val usedMs: Long = 0,
    /** How often the allowed use ran out. */
    val locks: Int = 0,
    /** How often a chosen app was opened during a block. */
    val comebacks: Int = 0,
    val lastSeen: Long = 0,
)

/** What the service saw since it last looked. */
data class Sighting(val usedMs: Long = 0, val newLock: Boolean = false, val cameBack: Boolean = false)

object NightLog {
    private const val KEEP = 14

    /**
     * Adds [seen] to the log, oldest night first. A night without any use is only logged when the service was there:
     * it ran during that night, or all the way through it ([watchingSince] is when it began to watch).
     */
    fun update(log: List<Night>, rule: Rule, now: ZonedDateTime, watchingSince: Long, seen: Sighting): List<Night> {
        val nowMs = now.toInstant().toEpochMilli()
        val period = RuleEngine.periodAt(rule, now)
        val before = RuleEngine.periodAt(rule, Instant.ofEpochMilli(period.start - 1).atZone(now.zone))
        var nights = log

        val usedBefore = (seen.usedMs - (nowMs - period.start)).coerceAtLeast(0)
        if (before.isNight && (usedBefore > 0 || watchingSince <= before.start)) {
            nights = change(nights, before) {
                if (usedBefore > 0) it.copy(usedMs = it.usedMs + usedBefore, lastSeen = period.start) else it
            }
        }
        if (period.isNight) {
            val used = seen.usedMs - usedBefore
            nights = change(nights, period) {
                it.copy(
                    usedMs = it.usedMs + used,
                    locks = it.locks + if (seen.newLock) 1 else 0,
                    comebacks = it.comebacks + if (seen.cameBack) 1 else 0,
                    lastSeen = if (used > 0 || seen.cameBack) nowMs else it.lastSeen,
                )
            }
        }
        return nights.takeLast(KEEP)
    }

    /** The latest night that is over. */
    fun last(log: List<Night>, nowMs: Long): Night? = log.lastOrNull { it.end <= nowMs }

    /** Changes the entry of [period], also when the hours were moved during that night, or makes it. */
    private fun change(log: List<Night>, period: Period, change: (Night) -> Night): List<Night> {
        val old = log.lastOrNull { it.start < period.end && it.end > period.start }
        val night = change(old?.copy(end = period.end) ?: Night(period.start, period.end))
        return (log.filter { it !== old } + night).sortedBy { it.start }
    }

    fun encode(log: List<Night>): String =
        log.joinToString(";") { listOf(it.start, it.end, it.usedMs, it.locks, it.comebacks, it.lastSeen).joinToString(",") }

    /** Skips what it can't read. */
    fun decode(text: String): List<Night> = text.split(";").mapNotNull { entry ->
        val n = entry.split(",").mapNotNull { it.toLongOrNull() }
        if (n.size == 6) Night(n[0], n[1], n[2], n[3].toInt(), n[4].toInt(), n[5]) else null
    }
}
