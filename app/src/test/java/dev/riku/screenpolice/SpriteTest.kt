package dev.riku.screenpolice

import org.junit.Assert.assertEquals
import org.junit.Test

class SpriteTest {
    private val sprites = Mood.entries.map { it.face } + listOf(Sprites.COP, Sprites.HAND, Sprites.MOON, Sprites.SUN)

    @Test fun `every row of a sprite is as wide as the first`() =
        sprites.forEach { s -> s.rows.forEach { assertEquals(it, s.width, it.length) } }

    @Test fun `every pixel has a color`() =
        assertEquals(emptySet<Char>(), sprites.flatMap { it.rows }.flatMap { it.toSet() }.toSet() - PIXEL_COLORS.keys - '.')
}
