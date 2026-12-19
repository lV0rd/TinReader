package io.github.lv0rd.tinreader.reader

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.graphics.Bitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Page textures, drawn by the app itself (no image files). Each texture is a seamless tile of light and
 * dark specks laid over the theme's page color, so it works with any color.
 */
enum class PageTexture(private val res: Int) {
    PAPER(R.string.theme_paper),
    LINEN(R.string.theme_linen),
    WOOD(R.string.texture_wood),
    PARCHMENT(R.string.theme_parchment),
    STONE(R.string.texture_stone),
    WEAVE(R.string.texture_woven);

    val label: String get() = tr(res)
}

object TextureFactory {
    private const val SIZE = 384
    private val cache = HashMap<PageTexture, Bitmap>()

    /** A seamless tile: transparent where the page color shows, light or dark specks elsewhere. */
    @Synchronized
    fun tile(texture: PageTexture): Bitmap = cache.getOrPut(texture) { generate(texture) }

    private fun generate(t: PageTexture): Bitmap {
        val n = SIZE
        val px = IntArray(n * n)
        val noise = TileNoise(n, seed = t.ordinal * 7919 + 17)
        for (y in 0 until n) for (x in 0 until n) {
            // v in roughly -1..1: negative darkens, positive lightens
            val v = when (t) {
                PageTexture.PAPER -> {
                    val fine = noise.fbm(x, y, 96, 3) * 0.55
                    val cloud = noise.fbm(x, y, 6, 3) * 0.35
                    fine + cloud
                }
                PageTexture.LINEN -> {
                    // Long thin threads running across and down
                    val across = noise.fbm(x, y, 3, 2, cellsY = 128)
                    val down = noise.fbm(x + 77, y + 13, 128, 2, cellsY = 3)
                    across * 0.5 + down * 0.5 + noise.fbm(x, y, 16, 2) * 0.2
                }
                PageTexture.WOOD -> {
                    // Grain runs top to bottom, gently wobbling, with fine streaks along it
                    val wobble = noise.fbm(x, y, 2, 3, cellsY = 1) * 1.1
                    val grain = sin(2 * PI * (x * 12.0 / n + wobble))
                    grain * 0.35 + noise.fbm(x, y, 96, 2, cellsY = 3) * 0.45 + noise.fbm(x, y, 6, 2, cellsY = 1) * 0.25
                }
                PageTexture.PARCHMENT -> {
                    val mottled = noise.fbm(x, y, 5, 4) * 0.8
                    val fine = noise.fbm(x, y, 128, 2) * 0.3
                    mottled + fine
                }
                PageTexture.STONE -> {
                    val base = noise.fbm(x, y, 6, 5) * 0.45
                    val veins = (1.0 - abs(noise.fbm(x + 57, y + 31, 4, 3)) * 4.0).coerceAtLeast(0.0) * 0.25
                    base + veins + noise.value(x, y, 192) * 0.15
                }
                PageTexture.WEAVE -> {
                    val cellX = (x * 48 / n) % 2
                    val cellY = (y * 48 / n) % 2
                    val over = if ((cellX + cellY) % 2 == 0) sin(2 * PI * x * 48 / n) else sin(2 * PI * y * 48 / n)
                    over * 0.32 + noise.fbm(x, y, 32, 2) * 0.25
                }
            }.coerceIn(-1.0, 1.0)
            val alpha = (abs(v) * 110).toInt().coerceIn(0, 255)
            px[y * n + x] = if (v < 0) (alpha shl 24) else (alpha shl 24) or 0xFFFFFF
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }
}

/** Value noise that wraps around the tile edges, so tiles join without seams. */
private class TileNoise(private val size: Int, seed: Int) {
    private val table = IntArray(512).also { t ->
        val perm = (0 until 256).toMutableList()
        val rnd = java.util.Random(seed.toLong())
        perm.shuffle(rnd)
        for (i in 0 until 512) t[i] = perm[i and 255]
    }

    private fun lattice(ix: Int, iy: Int, periodX: Int, periodY: Int): Double {
        val x = ((ix % periodX) + periodX) % periodX
        val y = ((iy % periodY) + periodY) % periodY
        return table[table[x and 255] + (y and 255)] / 127.5 - 1.0
    }

    /** Smooth noise with [cells] lattice cells across the tile and [cellsY] down it (-1..1). */
    fun value(px: Int, py: Int, cells: Int, cellsY: Int = cells): Double {
        val fx = px.toDouble() * cells / size
        val fy = py.toDouble() * cellsY / size
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = smooth(fx - x0)
        val ty = smooth(fy - y0)
        val a = lattice(x0, y0, cells, cellsY)
        val b = lattice(x0 + 1, y0, cells, cellsY)
        val c = lattice(x0, y0 + 1, cells, cellsY)
        val d = lattice(x0 + 1, y0 + 1, cells, cellsY)
        return lerp(lerp(a, b, tx), lerp(c, d, tx), ty)
    }

    /** Several octaves of [value], each twice as fine and half as strong. */
    fun fbm(px: Int, py: Int, cells: Int, octaves: Int, cellsY: Int = cells): Double {
        var sum = 0.0
        var amp = 0.5
        var c = cells
        var d = cellsY
        var norm = 0.0
        repeat(octaves) {
            sum += value(px, py, c, d) * amp
            norm += amp
            amp *= 0.5
            c *= 2
            d *= 2
        }
        return sum / norm
    }

    private fun smooth(t: Double) = t * t * (3 - 2 * t)
    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
}
