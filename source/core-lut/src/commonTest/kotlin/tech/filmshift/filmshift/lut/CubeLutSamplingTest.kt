package tech.filmshift.filmshift.lut

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class CubeLutSamplingTest {

    private fun identity(size: Int) = buildString {
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size)
            appendLine("${r / d} ${g / d} ${b / d}")
    }.let { CubeParser.parse(it).getOrThrow() }

    private fun assertClose(expected: FloatArray, actual: FloatArray, tol: Float = 1e-4f) {
        val ok = expected.indices.all { abs(expected[it] - actual[it]) <= tol }
        assertTrue(ok, "expected ${expected.toList()} but was ${actual.toList()}")
    }

    @Test fun identityLut_returnsTheInput() {
        val lut = identity(17)
        for (v in listOf(0f, 0.13f, 0.5f, 0.777f, 1f)) {
            assertClose(floatArrayOf(v, v, v), lut.sampleTrilinear(v, v, v))
        }
    }

    /**
     * Off-grid and asymmetric. A transposed axis still returns the input for
     * neutral greys, so only unequal channels can catch it.
     */
    @Test fun interpolatesBetweenGridPoints_perChannel() {
        val lut = identity(5)      // grid steps of 0.25, so 0.3 is off-grid
        assertClose(floatArrayOf(0.3f, 0.62f, 0.05f), lut.sampleTrilinear(0.3f, 0.62f, 0.05f))
    }

    /**
     * The reason this exists rather than reusing sampleNearest: on a coarse
     * grid, nearest snaps a smooth ramp onto grid points and the error is a
     * whole half-cell. Trilinear must be far better, or LUT thumbnails would
     * show posterised blocks.
     */
    @Test fun trilinearIsSubstantiallyMoreAccurateThanNearest() {
        val lut = identity(5)
        var trilinear = 0f
        var nearest = 0f
        for (i in 0..100) {
            val v = i / 100f
            trilinear = maxOf(trilinear, abs(lut.sampleTrilinear(v, v, v)[0] - v))
            nearest = maxOf(nearest, abs(lut.sampleNearest(v, v, v)[0] - v))
        }
        assertTrue(trilinear < 0.01f, "trilinear error $trilinear")
        assertTrue(nearest > 0.1f, "nearest error $nearest — fixture is too fine to be a contrast")
    }

    @Test fun clampsOutOfRangeInput() {
        val lut = identity(9)
        assertClose(floatArrayOf(0f, 0f, 0f), lut.sampleTrilinear(-0.5f, -1f, 0f))
        assertClose(floatArrayOf(1f, 1f, 1f), lut.sampleTrilinear(2f, 1.5f, 1f))
    }
}
