package dev.riku.screenpolice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameTest {
    @Test fun `the hand goes up once and stays`() {
        assertEquals(0f, Frame.at(0, Mood.SHOUTING, 40).handUp)
        assertTrue(Frame.at(200, Mood.SHOUTING, 40).handUp in 0.1f..0.9f)
        assertEquals(1f, Frame.at(60_000, Mood.SHOUTING, 40).handUp)
    }

    @Test fun `he shuts his mouth after his line`() {
        val end = Frame.HAND_MS + 40 * Frame.MS_PER_LETTER
        assertTrue((Frame.HAND_MS until end step 50).any { Frame.at(it, Mood.SHOUTING, 40).isMouthOpen })
        assertTrue((end..end + 5_000 step 50).none { Frame.at(it, Mood.SHOUTING, 40).isMouthOpen })
    }

    @Test fun `closed eyes don't blink`() {
        val times = 0L..20_000L step 50
        assertTrue(times.any { Frame.at(it, Mood.RELAXED).isBlinking })
        assertFalse(times.any { Frame.at(it, Mood.ASLEEP).isBlinking })
    }

    @Test fun `verdicts follow the night`() {
        val night = Night(0, 1)
        assertEquals(Mood.RELAXED, verdict(night).mood)
        assertEquals("I had to lock up twice. You stayed away.", verdict(night.copy(locks = 2, lastSeen = 1)).line)
        assertEquals("You came back once. I said no.", verdict(night.copy(locks = 1, comebacks = 1)).line)
        assertEquals("You came back 6 times. I counted.", verdict(night.copy(locks = 2, comebacks = 6)).line)
    }

    @Test fun `used time is to the nearest minute, but some use is never none`() {
        assertEquals(listOf("0 min", "1 min", "1 h", "1 h 15 min"), listOf(0L, 5_000L, 60 * MINUTE_MS + 50, 75 * MINUTE_MS).map(::usedTime))
    }
}
