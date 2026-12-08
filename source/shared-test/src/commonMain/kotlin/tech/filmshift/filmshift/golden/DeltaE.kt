package tech.filmshift.filmshift.golden

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * CIE76 colour difference over sRGB byte triplets. Good enough to catch a
 * colour-space misconfiguration, which is the class of bug project.md §7 is
 * about — not a substitute for a CIEDE2000 implementation in a colour tool.
 */
object DeltaE {

    private fun linearise(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    fun srgbToLab(rgb: IntArray): DoubleArray {
        val r = linearise(rgb[0] / 255.0)
        val g = linearise(rgb[1] / 255.0)
        val b = linearise(rgb[2] / 255.0)

        // sRGB -> XYZ (D65)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / 1.00000
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883

        fun f(t: Double) = if (t > 0.008856) cbrt(t) else (7.787 * t) + (16.0 / 116.0)
        val fx = f(x); val fy = f(y); val fz = f(z)

        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    fun cie76(a: IntArray, b: IntArray): Double {
        val la = srgbToLab(a); val lb = srgbToLab(b)
        val dl = la[0] - lb[0]; val da = la[1] - lb[1]; val db = la[2] - lb[2]
        return sqrt(dl * dl + da * da + db * db)
    }
}
