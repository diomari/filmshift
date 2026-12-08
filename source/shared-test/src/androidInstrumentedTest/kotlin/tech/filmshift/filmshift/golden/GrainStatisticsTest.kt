package tech.filmshift.filmshift.golden

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.render.ShaderTestHarness
import kotlin.math.abs

/**
 * Grain is noise, so it gets statistical assertions rather than ΔE ones.
 * These catch the failures that actually happen: grain that vanishes, grain
 * that shifts the exposure, grain whose size stops responding to the slider.
 */
@RunWith(AndroidJUnit4::class)
class GrainStatisticsTest {

    private lateinit var harness: ShaderTestHarness

    @Before fun setUp() {
        harness = ShaderTestHarness(InstrumentationRegistry.getInstrumentation().context)
    }
    @After fun tearDown() = harness.release()

    private fun mean(plane: ByteArray) =
        plane.sumOf { (it.toInt() and 0xFF).toDouble() } / plane.size

    @Test
    fun grainDoesNotShiftExposure() {
        val plain = harness.renderPlane(0x80, LookSettings())
        val grained = harness.renderPlane(0x80, LookSettings(grain = GrainSettings(0.6f, 1f, 0.5f)))
        assertTrue(
            "grain moved the mean by more than 1 code value",
            abs(mean(plain) - mean(grained)) < 1.0
        )
    }

    @Test
    fun intensitySliderMonotonicallyIncreasesGrain() {
        val sigmas = listOf(0.2f, 0.4f, 0.6f, 0.8f).map { i ->
            harness.stdDev(harness.renderPlane(0x80, LookSettings(grain = GrainSettings(i, 1f, 0.5f))))
        }
        assertTrue(
            "grain intensity is not monotonic: $sigmas",
            sigmas.zipWithNext().all { (a, b) -> b > a }
        )
    }

    @Test
    fun grainOff_isPerfectlyFlat() {
        val plane = harness.renderPlane(0x80, LookSettings(grain = GrainSettings.OFF))
        assertTrue(harness.stdDev(plane) < 0.5)
    }

    @Test
    fun largerGrainSizeProducesLowerSpatialFrequency() {
        // Coarser grain -> neighbouring pixels correlate more -> smaller mean
        // absolute difference between horizontally adjacent pixels.
        fun adjacentDelta(size: Float): Double {
            val w = 256
            val plane = harness.renderPlane(
                0x80, LookSettings(grain = GrainSettings(0.8f, size, 0.5f)),
                width = w, height = w
            )
            var sum = 0.0
            var n = 0
            for (y in 0 until w) for (x in 0 until w - 1) {
                sum += abs((plane[y * w + x].toInt() and 0xFF) - (plane[y * w + x + 1].toInt() and 0xFF))
                n++
            }
            return sum / n
        }
        assertTrue(
            "grain size slider has no effect on spatial frequency",
            adjacentDelta(4f) < adjacentDelta(1f)
        )
    }
}
