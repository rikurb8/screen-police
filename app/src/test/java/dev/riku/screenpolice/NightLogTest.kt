package dev.riku.screenpolice

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NightLogTest {
    private val rule = Rule(packages = setOf("x"))
    private fun at(text: String) = ZonedDateTime.parse("${text}:00+02:00[Europe/Helsinki]")
    private fun ms(text: String) = at(text).toInstant().toEpochMilli()
    private fun min(n: Int) = n * MINUTE_MS
    private val start = ms("2026-01-10T00:00")
    private val end = ms("2026-01-10T06:00")
    private val never = Long.MAX_VALUE

    private fun update(log: List<Night>, time: String, seen: Sighting = Sighting(), since: Long = never, rule: Rule = this.rule) =
        NightLog.update(log, rule, at(time), since, seen)

    @Test fun `adds up one night`() {
        var log = update(emptyList(), "2026-01-10T00:30", Sighting(min(20)))
        log = update(log, "2026-01-10T00:40", Sighting(min(10), newLock = true))
        log = update(log, "2026-01-10T00:42", Sighting(cameBack = true))
        log = update(log, "2026-01-10T00:50")
        assertEquals(listOf(Night(start, end, min(30), 1, 1, ms("2026-01-10T00:42"))), log)
    }

    @Test fun `use by day is not logged`() = assertEquals(emptyList<Night>(), update(emptyList(), "2026-01-10T12:00", Sighting(min(5), true, true)))

    @Test fun `use across the start and end counts only the night part`() {
        assertEquals(min(5), update(emptyList(), "2026-01-10T00:05", Sighting(min(20))).single().usedMs)
        val late = update(emptyList(), "2026-01-10T06:03", Sighting(min(5))).single()
        assertEquals(Night(start, end, min(2), lastSeen = end), late)
    }

    @Test fun `a quiet night counts as clean only when it was watched`() {
        assertEquals(emptyList<Night>(), update(emptyList(), "2026-01-10T07:00", since = ms("2026-01-10T06:30")))
        assertEquals(listOf(Night(start, end)), update(emptyList(), "2026-01-10T07:00", since = ms("2026-01-09T20:00")))
    }

    @Test fun `looking again in the morning changes nothing`() {
        val log = listOf(Night(start, end, min(12), 1, 2, ms("2026-01-10T01:00")))
        assertEquals(log, update(log, "2026-01-10T07:00", since = ms("2026-01-09T20:00")))
    }

    @Test fun `moving the hours keeps one entry for the night`() {
        val log = update(emptyList(), "2026-01-10T01:00", Sighting(min(10)))
        val moved = update(log, "2026-01-10T01:10", Sighting(min(5)), rule = rule.copy(nightStart = 23 * 60, nightEnd = 7 * 60))
        assertEquals(listOf(Night(start, ms("2026-01-10T07:00"), min(15), lastSeen = ms("2026-01-10T01:10"))), moved)
    }

    @Test fun `the report is about the latest night that is over`() {
        val log = listOf(Night(start, end), Night(ms("2026-01-11T00:00"), ms("2026-01-11T06:00")))
        assertNull(NightLog.last(log, ms("2026-01-10T03:00")))
        assertEquals(log[0], NightLog.last(log, ms("2026-01-11T03:00")))
        assertEquals(log[1], NightLog.last(log, ms("2026-01-11T06:00")))
    }

    @Test fun `keeps two weeks`() {
        var log = emptyList<Night>()
        for (day in 1..20) log = update(log, "2026-01-%02dT01:00".format(day), Sighting(min(1)))
        assertEquals(14, log.size)
        assertEquals(ms("2026-01-20T00:00"), log.last().start)
    }

    @Test fun `survives saving, and skips damage`() {
        val log = listOf(Night(start, end, 5, 1, 2, 3), Night(end, end + 1))
        assertEquals(log, NightLog.decode(NightLog.encode(log)))
        assertEquals(emptyList<Night>(), NightLog.decode(""))
        assertEquals(log.take(1), NightLog.decode(NightLog.encode(log.take(1)) + ";1,2,x"))
    }
}
