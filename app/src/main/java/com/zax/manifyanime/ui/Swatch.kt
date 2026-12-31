package com.zax.manifyanime.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Reads the colour a poster is remembered by. Pure arithmetic, so it runs in plain JVM tests. */
object Swatch {
    /** Lowest contrast allowed between white text and a slab. */
    const val CONTRAST = 7.0

    /** Dark slab in the poster's strongest hue. */
    fun slab(pixels: IntArray): Int {
        val weight = DoubleArray(24); val r = DoubleArray(24); val g = DoubleArray(24); val b = DoubleArray(24)
        for (p in pixels) {
            val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255
            val hi = max(pr, max(pg, pb)); val lo = min(pr, min(pg, pb))
            if (hi < 40 || hi == lo) continue
            val span = (hi - lo).toDouble()
            val hue = when (hi) { pr -> ((pg - pb) / span + 6) % 6; pg -> (pb - pr) / span + 2; else -> (pr - pg) / span + 4 }
            val slot = (hue * 4).toInt().coerceIn(0, 23)
            val w = (span / hi).pow(1.5) * (hi / 255.0)
            weight[slot] += w; r[slot] += pr * w; g[slot] += pg * w; b[slot] += pb * w
        }
        val best = weight.indices.maxBy { weight[it] * (liking.getOrNull(it) ?: 1.0) }
        // Black-and-white covers have no hue worth using, so they borrow a slate from the brand.
        if (weight[best] < pixels.size * .004) return darken(42.0, 54.0, 88.0)
        val red = r[best] / weight[best]; val green = g[best] / weight[best]; val blue = b[best] / weight[best]
        val top = max(red, max(green, blue)); val span = (top - min(red, min(green, blue))) / top
        val push = (span * 1.25).coerceIn(.56, .9) / span
        return darken(top - (top - red) * push, top - (top - green) * push, top - (top - blue) * push)
    }
    /** Skin and parchment tones fill many covers without being what anyone remembers, so orange to yellow counts for less. */
    private val liking = listOf(1.0, .55, .55, .45, .5, .8)
    private fun darken(red: Double, green: Double, blue: Double): Int {
        var r = red; var g = green; var b = blue
        while (contrast(r, g, b) < CONTRAST) { r *= .95; g *= .95; b *= .95 }
        return pack(r, g, b)
    }

    /** Pale version of the same hue, for numbers and small emphasis. As colourful as it can be while staying readable on the slab. */
    fun tint(slab: Int): Int {
        val r = (slab shr 16 and 255).toDouble(); val g = (slab shr 8 and 255).toDouble(); val b = (slab and 255).toDouble()
        val top = max(r, max(g, b)).coerceAtLeast(1.0); val ground = contrast(r, g, b)
        var white = .62
        while (true) {
            fun lift(v: Double) = 255 * (v / top * (1 - white) + white)
            if (white >= .97 || ground / contrast(lift(r), lift(g), lift(b)) >= 4.6) return pack(lift(r), lift(g), lift(b))
            white += .03
        }
    }

    /** Stand-in when a cover is missing: the same title always gets the same colour. */
    fun fallback(title: String): Int = covers[(title.hashCode() and 0x7fffffff) % covers.size]
    val covers = intArrayOf(0xFF0B3AA8.toInt(), 0xFF0B5563.toInt(), 0xFF7A1F4B.toInt(), 0xFF1F5238.toInt(), 0xFF7A3410.toInt(), 0xFF34406B.toInt(), 0xFF6B1F2B.toInt())

    private fun pack(r: Double, g: Double, b: Double) = 0xFF shl 24 or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
    fun contrast(r: Double, g: Double, b: Double): Double {
        fun f(v: Double) = (v / 255).let { if (it <= .03928) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }
        return 1.05 / (.2126 * f(r) + .7152 * f(g) + .0722 * f(b) + .05)
    }
}
