package com.xnotes.core.pencil

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Efnotes: the tooth of the paper a pencil runs over. A square of heights that tiles the whole page,
 * fixed to the page and not to the stroke, so two strokes over one spot meet the same bumps.
 *
 * The heights are spread evenly over 0..255, which makes the ink's density exactly the share of paper
 * it reaches. Each level halves the one before it and is spread evenly again, so zoomed out the grain
 * grows finer without the line growing darker or paler.
 */
object PencilGrain {

    /** Texels along a side of level 0. */
    const val SIZE = 256

    /** Texels per content pixel at level 0. */
    const val PER_PX = 4

    /** Content pixels the tile spans; a canvas chunk is a whole number of them. */
    const val SPAN = SIZE / PER_PX

    const val LEVELS = 4

    /** Heights row by row, level 0 first, each level half the side of the last. */
    val levels: Array<ByteArray> by lazy { build() }

    /** The level drawn at [res] samples per content pixel. */
    fun levelFor(res: Double): Int {
        var level = 0
        var texels = PER_PX.toDouble()
        // To the nearest halving, so a level is never stretched or squeezed by more than half a step.
        while (level < LEVELS - 1 && texels > res * SQRT2) {
            texels /= 2
            level++
        }
        return level
    }

    private const val SQRT2 = 1.4142135623730951

    /** The bumps' two sizes, in content pixels, and how much of the coarse one there is. */
    private const val FINE = 0.8
    private const val COARSE = 1.52
    private const val COARSE_SHARE = 0.55f

    /** What a size is multiplied by for the sizes left out above it: no blotches, only grain. */
    private const val BLOTCH = 2.4

    private fun build(): Array<ByteArray> {
        val fine = band(noise(0x5DEECE66DL), FINE)
        val coarse = band(noise(0x2545F491L), COARSE)
        var field = FloatArray(SIZE * SIZE) { fine[it] + COARSE_SHARE * coarse[it] }
        var side = SIZE
        return Array(LEVELS) { level ->
            if (level > 0) {
                field = halved(field, side)
                side /= 2
            }
            spread(field)
        }
    }

    /** White noise, the same on every device. */
    private fun noise(seed: Long): FloatArray {
        var x = seed
        return FloatArray(SIZE * SIZE) {
            x = x xor (x shl 13)
            x = x xor (x ushr 7)
            x = x xor (x shl 17)
            (x ushr 40).toFloat() / (1 shl 24) - 0.5f
        }
    }

    /** [src] with only its bumps about [size] content pixels across left in, at unit strength. */
    private fun band(src: FloatArray, size: Double): FloatArray {
        val s = size * PER_PX / (PI * sqrt(2.0))
        val wide = blurred(src, s * sqrt(1.0 + BLOTCH * BLOTCH))
        val out = blurred(src, s)
        var power = 0.0
        for (i in out.indices) {
            out[i] -= wide[i]
            power += out[i] * out[i]
        }
        val gain = (1.0 / sqrt(power / out.size)).toFloat()
        for (i in out.indices) out[i] *= gain
        return out
    }

    /** A Gaussian blur of [sigma] texels, wrapping at the edges so the tile meets itself. */
    private fun blurred(src: FloatArray, sigma: Double): FloatArray {
        val reach = ceil(sigma * 3).toInt().coerceAtLeast(1)
        val k = FloatArray(2 * reach + 1) { exp(-0.5 * (it - reach) * (it - reach) / (sigma * sigma)).toFloat() }
        val sum = k.sum()
        for (i in k.indices) k[i] /= sum
        val across = FloatArray(src.size)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            var v = 0f
            for (i in k.indices) v += k[i] * src[y * SIZE + ((x + i - reach) and (SIZE - 1))]
            across[y * SIZE + x] = v
        }
        val out = FloatArray(src.size)
        for (i in k.indices) for (y in 0 until SIZE) {
            val from = ((y + i - reach) and (SIZE - 1)) * SIZE
            val to = y * SIZE
            for (x in 0 until SIZE) out[to + x] += k[i] * across[from + x]
        }
        return out
    }

    private fun halved(src: FloatArray, side: Int): FloatArray {
        val half = side / 2
        return FloatArray(half * half) {
            val at = (it / half) * 2 * side + (it % half) * 2
            (src[at] + src[at + 1] + src[at + side] + src[at + side + 1]) / 4f
        }
    }

    /** [field] by rank, so every height from 0 to 255 is as common as the next. */
    private fun spread(field: FloatArray): ByteArray {
        val sorted = field.copyOf()
        sorted.sort()
        return ByteArray(field.size) {
            val at = sorted.binarySearch(field[it])
            ((at.coerceAtLeast(0).toLong() * 256) / field.size).toInt().toByte()
        }
    }
}
