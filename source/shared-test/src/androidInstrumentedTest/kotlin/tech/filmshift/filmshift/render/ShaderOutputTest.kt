package tech.filmshift.filmshift.render

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.lut.CubeParser
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.LutId
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ShaderOutputTest {

    private lateinit var harness: ShaderTestHarness

    @Before fun setUp() {
        harness = ShaderTestHarness(InstrumentationRegistry.getInstrumentation().context)
    }
    @After fun tearDown() = harness.release()

    /** A .cube that inverts every channel — trivially checkable. */
    private fun invertCube(size: Int = 17) = buildString {
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            appendLine("${1f - r / d} ${1f - g / d} ${1f - b / d}")
        }
    }

    /** A look with a LUT assigned. The id is what gates the shader's LUT branch. */
    private fun graded(intensity: Float) =
        LookSettings(lutId = LutId("test"), lutIntensity = intensity)

    private fun channel(out: ByteArray, i: Int): Double = (out[i].toInt() and 0xFF).toDouble()

    @Test
    fun neutralLook_isAPassthrough() {
        val out = harness.render(
            inputRgb = intArrayOf(0x40, 0x80, 0xC0),
            look = LookSettings()
        )
        assertEquals(0x40.toDouble(), channel(out, 0), 2.0)
        assertEquals(0x80.toDouble(), channel(out, 1), 2.0)
        assertEquals(0xC0.toDouble(), channel(out, 2), 2.0)
    }

    @Test
    fun lutAtFullIntensity_isApplied() {
        val lut = CubeParser.parse(invertCube()).getOrThrow()
        val out = harness.render(
            inputRgb = intArrayOf(0x40, 0x80, 0xC0),
            look = graded(1f),
            lut = lut
        )
        assertEquals((0xFF - 0x40).toDouble(), channel(out, 0), 3.0)
        assertEquals((0xFF - 0xC0).toDouble(), channel(out, 2), 3.0)
    }

    @Test
    fun lutAtHalfIntensity_isHalfwayBetweenSourceAndGraded() {
        val lut = CubeParser.parse(invertCube()).getOrThrow()
        val out = harness.render(
            inputRgb = intArrayOf(0x40, 0x40, 0x40),
            look = graded(0.5f),
            lut = lut
        )
        // mix(0x40, 0xBF, 0.5) ~= 0x7F
        assertEquals(0x7F.toDouble(), channel(out, 0), 4.0)
    }

    @Test
    fun bypass_ignoresEverything() {
        val lut = CubeParser.parse(invertCube()).getOrThrow()
        val out = harness.render(
            inputRgb = intArrayOf(0x40, 0x40, 0x40),
            look = graded(1f).copy(grain = GrainSettings.DEFAULT_ON),
            lut = lut,
            bypass = true
        )
        assertEquals(0x40.toDouble(), channel(out, 0), 2.0)
    }

    @Test
    fun grain_isDeterministicForAGivenTimestamp() {
        val look = LookSettings(grain = GrainSettings(0.8f, 1f, 0.5f))
        val a = harness.render(intArrayOf(0x80, 0x80, 0x80), look, presentationTimeUs = 1_000_000)
        val b = harness.render(intArrayOf(0x80, 0x80, 0x80), look, presentationTimeUs = 1_000_000)
        assertEquals(channel(a, 0), channel(b, 0), 0.0)
        assertEquals(channel(a, 1), channel(b, 1), 0.0)
    }

    @Test
    fun grain_differsAcrossTimestamps() {
        val look = LookSettings(grain = GrainSettings(0.8f, 1f, 0.5f))
        val a = harness.renderPlane(0x80, look, presentationTimeUs = 1_000_000)
        val b = harness.renderPlane(0x80, look, presentationTimeUs = 2_000_000)
        assertTrue("grain did not animate across timestamps", a.toList() != b.toList())
    }

    @Test
    fun grain_isResolutionIndependent() {
        // Same grain size at two render resolutions must give a similar
        // grain-per-pixel frequency, i.e. similar standard deviation.
        val look = LookSettings(grain = GrainSettings(0.8f, 2f, 0.5f))
        val small = harness.stdDev(harness.renderPlane(0x80, look, width = 256, height = 256))
        val large = harness.stdDev(harness.renderPlane(0x80, look, width = 1024, height = 1024))
        assertTrue(
            "grain density changed with resolution: $small vs $large",
            abs(small - large) < 0.15 * small
        )
    }

    @Test
    fun grain_isWeakerInHighlightsThanMids() {
        val look = LookSettings(grain = GrainSettings(0.8f, 1f, 0.5f, highlightWeight = 0.1f))
        val mids = harness.stdDev(harness.renderPlane(0x80, look))
        val highs = harness.stdDev(harness.renderPlane(0xF5, look))
        assertTrue("highlights should carry less grain", highs < mids * 0.6)
    }
}
