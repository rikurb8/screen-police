package dev.riku.screenpolice

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleEngineTest {
    private val rule = Rule(packages = setOf("x"))
    private fun at(text: String) = ZonedDateTime.parse("${text}:00+02:00[Europe/Helsinki]")
    private fun ms(text: String) = at(text).toInstant().toEpochMilli()
    private fun min(n: Int) = n * MINUTE_MS
    private fun step(p: Progress, time: String, used: Long = 0, visible: Boolean = true, rule: Rule = this.rule) =
        RuleEngine.step(rule, p, at(time), used, visible)

    private val start = ms("2026-01-10T00:00")

    @Test fun `off outside active hours, and wakes at the next start`() {
        val s = step(Progress(), "2026-01-10T23:00", used = min(50))
        assertEquals(Phase.OFF, s.phase)
        assertEquals(min(60), s.nextCheckMs)
        assertEquals(0, s.progress.usedMs)
    }

    @Test fun `off at the exact end`() =
        assertEquals(Phase.OFF, step(Progress(start, min(29)), "2026-01-10T06:00", min(5)).phase)

    @Test fun `use before the start does not count`() {
        val s = step(Progress(), "2026-01-10T00:05", used = min(45))
        assertEquals(min(5), s.progress.usedMs)
        assertEquals(min(25), s.nextCheckMs)
    }

    @Test fun `use adds up across pauses and blocks at the limit`() {
        val a = step(Progress(), "2026-01-10T01:00", min(20), visible = false)
        assertEquals(Phase.ALLOWED, a.phase)
        val b = step(a.progress, "2026-01-10T03:00", 0)
        assertEquals(min(10), b.nextCheckMs)
        val c = step(b.progress, "2026-01-10T03:10", min(10))
        assertEquals(Phase.BLOCKED, c.phase)
        assertEquals(ms("2026-01-10T03:20"), c.progress.blockedUntil)
    }

    @Test fun `a block survives a restart, then gives a full new allowance`() {
        val blocked = Progress(start, 0, ms("2026-01-10T01:10"))
        assertEquals(Phase.BLOCKED, step(blocked, "2026-01-10T01:09").phase)
        val after = step(blocked, "2026-01-10T01:10", used = min(3))
        assertEquals(Phase.ALLOWED, after.phase)
        assertEquals(min(30), after.nextCheckMs)
    }

    @Test fun `a block ends with active hours`() =
        assertEquals(ms("2026-01-10T06:00"), step(Progress(start, min(29)), "2026-01-10T05:55", min(1)).progress.blockedUntil)

    @Test fun `setting the clock back cannot stretch a block`() {
        val s = step(Progress(start, 0, ms("2026-01-10T04:10")), "2026-01-10T01:00")
        assertEquals(min(10), s.nextCheckMs)
    }

    @Test fun `each night starts fresh`() =
        assertEquals(0, step(Progress(start, min(29)), "2026-01-11T00:10").progress.usedMs)

    @Test fun `hours can cross midnight`() {
        val late = rule.copy(startMinute = 23 * 60 + 30)
        val expected = ms("2026-01-09T23:30") to ms("2026-01-10T06:00")
        assertEquals(expected, RuleEngine.windowAt(late, at("2026-01-09T23:45")))
        assertEquals(expected, RuleEngine.windowAt(late, at("2026-01-10T02:00")))
        assertNull(RuleEngine.windowAt(late, at("2026-01-10T12:00")))
    }

    @Test fun `same start and end means all day`() {
        val allDay = rule.copy(startMinute = 0, endMinute = 0)
        assertEquals(Phase.ALLOWED, step(Progress(), "2026-01-10T15:00", rule = allDay).phase)
    }

    @Test fun `disabled or without apps is off`() {
        assertEquals(Phase.OFF, step(Progress(), "2026-01-10T01:00", rule = rule.copy(enabled = false)).phase)
        assertEquals(Phase.OFF, step(Progress(), "2026-01-10T01:00", rule = rule.copy(packages = emptySet())).phase)
    }
}
