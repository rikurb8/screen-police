package dev.riku.screenpolice

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {
    /** Night 00:00-06:00 with 30/10, day with 60/15. */
    private val rule = Rule(packages = setOf("x"), night = Limit(30, 10), day = Limit(60, 15))
    private fun at(text: String) = ZonedDateTime.parse("${text}:00+02:00[Europe/Helsinki]")
    private fun ms(text: String) = at(text).toInstant().toEpochMilli()
    private fun min(n: Int) = n * MINUTE_MS
    private fun step(p: Progress, time: String, used: Long = 0, visible: Boolean = true, rule: Rule = this.rule) =
        RuleEngine.step(rule, p, at(time), used, visible)

    private val night = ms("2026-01-10T00:00")
    private val day = ms("2026-01-10T06:00")

    @Test fun `days and nights alternate`() {
        assertEquals(Period(true, night, day), RuleEngine.periodAt(rule, at("2026-01-10T00:00")))
        assertEquals(Period(false, day, ms("2026-01-11T00:00")), RuleEngine.periodAt(rule, at("2026-01-10T06:00")))
        assertEquals(Period(false, day, ms("2026-01-11T00:00")), RuleEngine.periodAt(rule, at("2026-01-10T23:59")))
    }

    @Test fun `night can cross midnight`() {
        val late = rule.copy(nightStart = 23 * 60 + 30)
        val expected = Period(true, ms("2026-01-09T23:30"), day)
        assertEquals(expected, RuleEngine.periodAt(late, at("2026-01-09T23:45")))
        assertEquals(expected, RuleEngine.periodAt(late, at("2026-01-10T02:00")))
        assertEquals(Period(false, day, ms("2026-01-10T23:30")), RuleEngine.periodAt(late, at("2026-01-10T12:00")))
    }

    @Test fun `same start and end is always night`() {
        val always = rule.copy(nightStart = 8 * 60, nightEnd = 8 * 60)
        assertTrue(RuleEngine.periodAt(always, at("2026-01-10T07:59")).isNight)
        assertTrue(RuleEngine.periodAt(always, at("2026-01-10T08:00")).isNight)
    }

    @Test fun `day allows more use than night`() {
        val atNight = step(Progress(night, min(29)), "2026-01-10T03:00", min(1))
        assertEquals(Phase.BLOCKED, atNight.phase)
        assertEquals(ms("2026-01-10T03:10"), atNight.progress.blockedUntil)

        val byDay = step(Progress(day, min(29)), "2026-01-10T12:00", min(1))
        assertEquals(Phase.ALLOWED, byDay.phase)
        assertEquals(min(30), byDay.nextCheckMs)
        val blocked = step(byDay.progress, "2026-01-10T12:30", min(30))
        assertEquals(Phase.BLOCKED, blocked.phase)
        assertEquals(ms("2026-01-10T12:45"), blocked.progress.blockedUntil)
    }

    @Test fun `use adds up across pauses`() {
        val a = step(Progress(night), "2026-01-10T01:00", min(20), visible = false)
        assertEquals(min(5 * 60), a.nextCheckMs)
        assertEquals(min(10), step(a.progress, "2026-01-10T03:00").nextCheckMs)
    }

    @Test fun `night starts with its own full allowance`() {
        val s = step(Progress(ms("2026-01-09T06:00"), min(55)), "2026-01-10T00:02", min(4))
        assertEquals(Phase.ALLOWED, s.phase)
        assertEquals(Progress(night, min(2)), s.progress)
    }

    @Test fun `a check is due when the period changes`() =
        assertEquals(min(5), step(Progress(day), "2026-01-10T23:55").nextCheckMs)

    @Test fun `a block survives a restart, then gives a full new allowance`() {
        val blocked = Progress(night, 0, ms("2026-01-10T01:10"))
        assertEquals(Phase.BLOCKED, step(blocked, "2026-01-10T01:09").phase)
        val after = step(blocked, "2026-01-10T01:10", used = min(3))
        assertEquals(Phase.ALLOWED, after.phase)
        assertEquals(Progress(night), after.progress)
    }

    @Test fun `a block runs on into the next period`() {
        val s = step(Progress(night, min(29)), "2026-01-10T05:55", min(1))
        assertEquals(ms("2026-01-10T06:05"), s.progress.blockedUntil)
        assertEquals(Phase.BLOCKED, step(s.progress, "2026-01-10T06:04").phase)
        assertEquals(Progress(day), step(s.progress, "2026-01-10T06:05").progress)
    }

    @Test fun `changing the hours does not clear a block`() {
        val blocked = Progress(night, 0, ms("2026-01-10T01:10"))
        assertEquals(Phase.BLOCKED, step(blocked, "2026-01-10T01:05", rule = rule.copy(nightStart = 65)).phase)
    }

    @Test fun `setting the clock back cannot stretch a block`() =
        assertEquals(min(15), step(Progress(night, 0, ms("2026-01-10T04:10")), "2026-01-10T01:00").nextCheckMs)

    @Test fun `disabled or without apps is off`() {
        assertEquals(Phase.OFF, step(Progress(), "2026-01-10T01:00", rule = rule.copy(enabled = false)).phase)
        assertEquals(Phase.OFF, step(Progress(), "2026-01-10T01:00", rule = rule.copy(packages = emptySet())).phase)
    }

    @Test fun `turning limits off and on keeps used time`() {
        val off = step(Progress(day, min(40)), "2026-01-10T12:00", rule = rule.copy(enabled = false))
        assertEquals(Phase.OFF, off.phase)
        assertEquals(Progress(day, min(40)), off.progress)

        val on = step(off.progress, "2026-01-10T12:00")
        assertEquals(Phase.ALLOWED, on.phase)
        assertEquals(Progress(day, min(40)), on.progress)
        assertEquals(min(20), on.nextCheckMs)
    }

    @Test fun `removing and readding apps keeps used time`() {
        val off = step(Progress(day, min(40)), "2026-01-10T12:00", rule = rule.copy(packages = emptySet()))
        assertEquals(Phase.OFF, off.phase)
        assertEquals(Progress(day, min(40)), off.progress)

        val on = step(off.progress, "2026-01-10T12:00")
        assertEquals(Phase.ALLOWED, on.phase)
        assertEquals(Progress(day, min(40)), on.progress)
        assertEquals(min(20), on.nextCheckMs)
    }

    @Test fun `turning limits off and on keeps a running block`() {
        val blocked = Progress(night, 0, ms("2026-01-10T01:10"))
        val off = step(blocked, "2026-01-10T01:05", rule = rule.copy(enabled = false))
        assertEquals(Phase.OFF, off.phase)
        assertEquals(blocked, off.progress)

        val on = step(off.progress, "2026-01-10T01:06")
        assertEquals(Phase.BLOCKED, on.phase)
        assertEquals(blocked.blockedUntil, on.progress.blockedUntil)
        assertEquals(min(4), on.nextCheckMs)
    }

    @Test fun `removing and readding apps keeps a running block`() {
        val blocked = Progress(night, 0, ms("2026-01-10T01:10"))
        val off = step(blocked, "2026-01-10T01:05", rule = rule.copy(packages = emptySet()))
        assertEquals(Phase.OFF, off.phase)
        assertEquals(blocked, off.progress)

        val on = step(off.progress, "2026-01-10T01:06")
        assertEquals(Phase.BLOCKED, on.phase)
        assertEquals(blocked.blockedUntil, on.progress.blockedUntil)
        assertEquals(min(4), on.nextCheckMs)
    }

    @Test fun `moving the night start and back keeps use and still blocks`() {
        val later = rule.copy(nightStart = 4 * 60)
        val changed = RuleEngine.changeRule(rule, later, Progress(night, min(29)), at("2026-01-10T03:00"), 0, true)
        val byDay = RuleEngine.step(later, changed, at("2026-01-10T03:00"), 0, true)
        assertEquals(Phase.ALLOWED, byDay.phase)
        assertEquals(Progress(ms("2026-01-09T06:00"), min(29)), byDay.progress)

        val back = RuleEngine.changeRule(later, rule, byDay.progress, at("2026-01-10T03:00"), 0, true)
        val byNight = RuleEngine.step(rule, back, at("2026-01-10T03:00"), 0, true)
        assertEquals(Phase.ALLOWED, byNight.phase)
        assertEquals(Progress(night, min(29)), byNight.progress)
        assertEquals(min(1), byNight.nextCheckMs)

        val blocked = RuleEngine.step(rule, byNight.progress, at("2026-01-10T03:01"), min(1), true)
        assertEquals(Phase.BLOCKED, blocked.phase)
        assertEquals(ms("2026-01-10T03:11"), blocked.progress.blockedUntil)
    }

    @Test fun `moving the night start by a minute keeps use`() {
        val moved = rule.copy(nightStart = 1)
        val changed = RuleEngine.changeRule(rule, moved, Progress(night, min(29)), at("2026-01-10T03:00"), 0, true)
        val s = RuleEngine.step(moved, changed, at("2026-01-10T03:00"), 0, true)
        assertEquals(Phase.ALLOWED, s.phase)
        assertEquals(Progress(ms("2026-01-10T00:01"), min(29)), s.progress)
        assertEquals(min(1), s.nextCheckMs)
    }

    @Test fun `a real boundary after changing the hours gives a full allowance`() {
        val later = rule.copy(nightStart = 60)
        val changed = RuleEngine.changeRule(rule, later, Progress(night, min(29)), at("2026-01-10T03:00"), 0, true)
        val s = RuleEngine.step(later, changed, at("2026-01-10T06:00"), 0, true)
        assertEquals(Phase.ALLOWED, s.phase)
        assertEquals(Progress(day, 0), s.progress)
    }

    @Test fun `lowering the block time keeps a running block and applies to the next`() {
        val started = step(Progress(night, min(29)), "2026-01-10T03:00", min(1))
        assertEquals(Phase.BLOCKED, started.phase)
        assertEquals(min(10), started.progress.blockMs)
        assertEquals(ms("2026-01-10T03:10"), started.progress.blockedUntil)

        val lower = rule.copy(night = Limit(30, 1), day = Limit(60, 1))
        val changed = RuleEngine.changeRule(rule, lower, started.progress, at("2026-01-10T03:01"), 0, true)
        val running = RuleEngine.step(lower, changed, at("2026-01-10T03:01"), 0, true)
        assertEquals(Phase.BLOCKED, running.phase)
        assertEquals(ms("2026-01-10T03:10"), running.progress.blockedUntil)
        assertEquals(min(9), running.nextCheckMs)
        assertEquals(Phase.BLOCKED, RuleEngine.step(lower, running.progress, at("2026-01-10T03:09"), 0, true).phase)

        val after = RuleEngine.step(lower, running.progress, at("2026-01-10T03:10"), 0, true)
        assertEquals(Phase.ALLOWED, after.phase)
        assertEquals(Progress(night, 0), after.progress)
        val next = RuleEngine.step(lower, Progress(night, min(29)), at("2026-01-10T03:20"), min(1), true)
        assertEquals(ms("2026-01-10T03:21"), next.progress.blockedUntil)
        assertEquals(min(1), next.progress.blockMs)

        val back = RuleEngine.changeRule(rule, lower, started.progress, at("2026-01-10T01:00"), 0, true)
        val clockBack = RuleEngine.step(lower, back, at("2026-01-10T01:00"), 0, true)
        assertEquals(Phase.BLOCKED, clockBack.phase)
        assertEquals(min(10), clockBack.nextCheckMs)
    }

    @Test fun `an old saved block without a length keeps its saved end`() {
        val old = Progress(night, 0, ms("2026-01-10T03:10"))
        val s = step(old, "2026-01-10T03:05")
        assertEquals(Phase.BLOCKED, s.phase)
        assertEquals(ms("2026-01-10T03:10"), s.progress.blockedUntil)
        assertEquals(min(5), s.nextCheckMs)
    }
}
