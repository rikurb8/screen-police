package dev.riku.screenpolice

import android.graphics.Bitmap

const val SCENE_WIDTH = 72

/**
 * The cop in front of the city, drawn one bitmap pixel per art pixel. Scale it up without filtering.
 * With [hand] he holds up his hand.
 */
fun drawScene(height: Int, isNight: Boolean, mood: Mood, hand: Boolean): Bitmap {
    val sky = if (isNight) Palette.NIGHT_SKY else Palette.DAY_SKY
    val city = if (isNight) Palette.NIGHT_CITY else Palette.DAY_CITY
    val pixels = IntArray(SCENE_WIDTH * height) { sky.toInt() }
    fun set(x: Int, y: Int, color: Long) {
        if (x in 0 until SCENE_WIDTH && y in 0 until height) pixels[y * SCENE_WIDTH + x] = color.toInt()
    }
    fun put(sprite: Sprite, left: Int, top: Int) = sprite.rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, c -> PIXEL_COLORS[c]?.let { set(left + x, top + y, it) } }
    }

    val skyTop = height - 58
    if (isNight) STARS.forEach { (x, y) -> set(x, skyTop + y, Palette.CREAM) }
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
    put(Sprites.COP, left, top)
    put(mood.face, left + 4, top + 15)
    if (hand) put(Sprites.HAND, left + 33, height - Sprites.HAND.rows.size)
    return Bitmap.createBitmap(pixels, SCENE_WIDTH, height, Bitmap.Config.ARGB_8888)
}

private val STARS = listOf(5 to 22, 8 to 28, 66 to 31, 48 to 19, 33 to 18, 3 to 33, 69 to 44)
private val BUILDINGS = listOf(14, 20, 16, 24, 12, 18, 15, 22, 17, 26, 13, 19)
