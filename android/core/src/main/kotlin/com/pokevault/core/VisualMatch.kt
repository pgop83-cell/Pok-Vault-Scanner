package com.pokevault.core

import kotlin.math.sqrt

/** Imagen en color, pequeña o grande, con los colores en 0xRRGGBB. */
class Pixels(val width: Int, val height: Int, val argb: IntArray)

/**
 * Compara la foto de la carta con los dibujos oficiales cuando el número no se puede leer.
 *
 * Trabaja con miniaturas de pocos píxeles, así que aguanta brillos, inclinación y falta de
 * enfoque, y prueba varios tamaños y posiciones porque la carta nunca está justo en el marco.
 */
object VisualMatch {
    private const val W = 24
    private const val H = 33
    // Filas donde está el dibujo en casi todas las cartas.
    private const val ART_TOP = 3
    private const val ART_BOTTOM = 18

    class Thumb internal constructor(internal val w: Int, internal val h: Int, internal val c: FloatArray)

    /** La foto preparada en los tamaños que se prueban. */
    class Photo internal constructor(internal val scales: List<Thumb>)

    fun reference(p: Pixels): Thumb = shrink(p, W, H)

    /** [cardFraction]: ancho de la carta respecto al de la foto si estuviera justo en el marco. */
    fun photo(p: Pixels, cardFraction: Float): Photo = Photo(
        listOf(0.76f, 0.82f, 0.88f, 0.94f, 1f, 1.06f, 1.12f).mapNotNull { s ->
            val w = Math.round(W / (cardFraction * s))
            val h = Math.round(w.toFloat() * p.height / p.width)
            if (w < W || h < H) null else shrink(p, w, h)
        }
    )

    /** Parecido entre -1 y 1. */
    fun score(photo: Photo, ref: Thumb): Float {
        var best = -1f
        for (t in photo.scales) for (dy in 0..t.h - H) for (dx in 0..t.w - W) {
            val art = correlation(t, dx, dy, ref, ART_TOP, ART_BOTTOM)
            if (art * 0.7f + 0.3f <= best) continue
            best = maxOf(best, art * 0.7f + correlation(t, dx, dy, ref, 0, H) * 0.3f)
        }
        return best
    }

    /** true si la primera de [ranked] (de mayor a menor) destaca lo bastante sobre la segunda. */
    fun isClear(ranked: List<Float>): Boolean {
        val best = ranked.firstOrNull() ?: return false
        return best >= MIN_SCORE && best - (ranked.getOrNull(1) ?: 0f) >= MIN_MARGIN
    }

    private const val MIN_SCORE = 0.65f
    private const val MIN_MARGIN = 0.05f

    private fun correlation(t: Thumb, dx: Int, dy: Int, ref: Thumb, y0: Int, y1: Int): Float {
        var num = 0f; var va = 0f; var vb = 0f
        val n = (y1 - y0) * W
        for (ch in 0..2) {
            var sa = 0f; var sb = 0f; var saa = 0f; var sbb = 0f; var sab = 0f
            for (y in y0 until y1) {
                var i = ((y + dy) * t.w + dx) * 3 + ch
                var j = y * W * 3 + ch
                repeat(W) {
                    val a = t.c[i]; val b = ref.c[j]
                    sa += a; sb += b; saa += a * a; sbb += b * b; sab += a * b
                    i += 3; j += 3
                }
            }
            num += sab - sa * sb / n; va += saa - sa * sa / n; vb += sbb - sb * sb / n
        }
        val d = sqrt(va.coerceAtLeast(0f) * vb.coerceAtLeast(0f))
        return if (d < 1e-4f) 0f else num / d
    }

    /** Reduce haciendo la media de cada zona. */
    private fun shrink(p: Pixels, w: Int, h: Int): Thumb {
        val out = FloatArray(w * h * 3)
        for (y in 0 until h) {
            val y0 = y * p.height / h
            val y1 = maxOf(y0 + 1, (y + 1) * p.height / h)
            for (x in 0 until w) {
                val x0 = x * p.width / w
                val x1 = maxOf(x0 + 1, (x + 1) * p.width / w)
                var r = 0L; var g = 0L; var b = 0L
                for (yy in y0 until y1) for (xx in x0 until x1) {
                    val v = p.argb[yy * p.width + xx]
                    r += v shr 16 and 255; g += v shr 8 and 255; b += v and 255
                }
                val n = (y1 - y0) * (x1 - x0) * 255f
                val o = (y * w + x) * 3
                out[o] = r / n; out[o + 1] = g / n; out[o + 2] = b / n
            }
        }
        return Thumb(w, h, out)
    }
}
