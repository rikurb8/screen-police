package dev.riku.screenpolice

import android.graphics.Bitmap

const val SCENE_WIDTH = 72

/** One moment of the animation. Two equal frames look the same, so only draw when it changes. */
data class Frame(
    val isBlinking: Boolean = false,
    /** The head sinks one pixel as he breathes. */
    val isHeadLow: Boolean = false,
    val isMouthOpen: Boolean = true,
    /** From 0 (out of sight) to 1. */
    val handUp: Float = 1f,
    /** Counts up for stars and snoring; -1 when nothing moves. */
    val beat: Int = -1,
) {
    companion object {
        const val HAND_MS = 400L
        const val MS_PER_LETTER = 28L

        /** For phones with animations switched off. */
        val STILL = Frame()

        /** [ms] since he came on screen; [letters] is the length of what he says out loud, 0 when he doesn't. */
        fun at(ms: Long, mood: Mood, letters: Int = 0): Frame {
            val breath = if (mood == Mood.ASLEEP) 2_400L else 1_600L
            val isTalking = ms in HAND_MS until HAND_MS + letters * MS_PER_LETTER
            return Frame(
                // Two blinks in a row now and then look less like a machine. Shouting and sleeping eyes don't blink.
                isBlinking = mood != Mood.ASLEEP && mood != Mood.SHOUTING && (ms % 9_000).let { it in 3_000..3_150 || it in 7_400..7_550 || it in 7_750..7_900 },
                isHeadLow = ms / breath % 2 == 1L,
                isMouthOpen = mood != Mood.SHOUTING || letters == 0 || (isTalking && ms / 130 % 2 == 0L),
                // In steps, like an old game.
                handUp = (ms * 5 / HAND_MS).coerceIn(0, 5) / 5f,
                beat = (ms / 600 % 840).toInt(),
            )
        }
    }
}

/**
 * The cop in front of the city, drawn one bitmap pixel per art pixel. Scale it up without filtering.
 * He holds up his hand when he shouts.
 */
fun drawScene(height: Int, isNight: Boolean, mood: Mood, frame: Frame = Frame.STILL): Bitmap {
    val hand = mood == Mood.SHOUTING
    val sky = if (isNight) Palette.NIGHT_SKY else Palette.DAY_SKY
    val city = if (isNight) Palette.NIGHT_CITY else Palette.DAY_CITY
    val pixels = IntArray(SCENE_WIDTH * height) { sky.toInt() }
    fun set(x: Int, y: Int, color: Long) {
        if (x in 0 until SCENE_WIDTH && y in 0 until height) pixels[y * SCENE_WIDTH + x] = color.toInt()
    }
    fun put(sprite: Sprite, left: Int, top: Int, rows: IntRange = sprite.rows.indices, swap: (Char, Int) -> Char = { c, _ -> c }) {
        for (y in rows) sprite.rows[y].forEachIndexed { x, c -> PIXEL_COLORS[swap(c, y)]?.let { set(left + x, top + y, it) } }
    }

    val skyTop = height - 58
    if (isNight) STARS.forEachIndexed { i, (x, y) ->
        val isOut = frame.beat >= 0 && (frame.beat + i * 5) % 14 == 0
        if (!isOut) set(x, skyTop + y, Palette.CREAM)
    }
    if (isNight) put(Sprites.MOON, 59, skyTop + 19) else put(Sprites.SUN, 58, skyTop + 19)
    BUILDINGS.forEachIndexed { i, tall ->
        for (y in height - tall until height) for (x in 0 until 6) set(i * 6 + x, y, city)
        // Some windows are lit at night.
        if (isNight) for (floor in 0 until tall / 4) for (x in listOf(1, 4)) {
            if ((i * 5 + floor * 3 + x) % 4 == 0) set(i * 6 + x, height - tall + 2 + floor * 4, Palette.YELLOW)
        }
    }

    val left = if (hand) 10 else 20
    val top = height - Sprites.COP.rows.size
    val headTop = if (frame.isHeadLow) top + 1 else top
    put(Sprites.COP, left, top, Sprites.HEAD_ROWS until Sprites.COP.rows.size)
    put(Sprites.COP, left, headTop, 0 until Sprites.HEAD_ROWS)
    // The first four rows of a face are the visor, red where it is lit.
    put(mood.face, left + 4, headTop + 15) { c, y -> if (frame.isBlinking && y < 4 && c == 'R') 'Q' else c }
    if (hand && !frame.isMouthOpen) put(Sprites.SHUT_MOUTH, left + 12, headTop + 23)
    if (hand) put(Sprites.HAND, left + 33, height - (Sprites.HAND.rows.size * frame.handUp).toInt())
    if (mood == Mood.ASLEEP) {
        if (frame.beat < 0) put(Sprites.Z, left + 31, top + 4)
        else for (z in 0..1) {
            val rise = (frame.beat + z * 3) % 6
            put(Sprites.Z, left + 30 + rise % 2 + rise / 2, top + 10 - rise * 2)
        }
    }
    return Bitmap.createBitmap(pixels, SCENE_WIDTH, height, Bitmap.Config.ARGB_8888)
}

private val STARS = listOf(5 to 22, 8 to 28, 66 to 31, 48 to 19, 33 to 18, 3 to 33, 69 to 44)
private val BUILDINGS = listOf(14, 20, 16, 24, 12, 18, 15, 22, 17, 26, 13, 19)
