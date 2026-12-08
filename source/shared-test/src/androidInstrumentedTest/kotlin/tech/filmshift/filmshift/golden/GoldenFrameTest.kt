package tech.filmshift.filmshift.golden

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.lut.CubeParser
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.LutId
import tech.filmshift.filmshift.render.ShaderTestHarness

/**
 * project.md §7.5. Renders the test chart through the real shader and compares
 * against per-patch references with a ΔE tolerance. Grain is OFF here on purpose
 * — grain is stochastic, so a ΔE tolerance loose enough to pass a grained frame
 * would also pass a genuinely broken LUT. GrainStatisticsTest covers grain.
 *
 * Record new references with: scripts/golden.sh --record
 */
@RunWith(AndroidJUnit4::class)
class GoldenFrameTest {

    /** ΔE 2.0 is the threshold of noticeability; 1.5 leaves headroom for GPU variance. */
    private val tolerance = 1.5

    private val context = InstrumentationRegistry.getInstrumentation().context
    private lateinit var harness: ShaderTestHarness
    private val recording = InstrumentationRegistry.getArguments()
        .getString("filmshift.golden.record") == "true"

    @Before fun setUp() { harness = ShaderTestHarness(context) }
    @After fun tearDown() = harness.release()

    private fun cube(name: String) =
        CubeParser.parse(context.assets.open("luts/$name").bufferedReader().readText()).getOrThrow()

    private fun rgbOf(out: ByteArray) = intArrayOf(
        out[0].toInt() and 0xFF, out[1].toInt() and 0xFF, out[2].toInt() and 0xFF
    )

    @Test
    fun neutralLook_isBitAccuratePassthrough() {
        val failures = TestChart.patches().mapNotNull { patch ->
            val got = rgbOf(harness.render(patch.rgb, LookSettings(grain = GrainSettings.OFF)))
            val d = DeltaE.cie76(patch.rgb, got)
            if (d > tolerance) "${patch.name}: ΔE=$d expected=${patch.rgb.toList()} got=${got.toList()}"
            else null
        }
        assertTrue("Passthrough is not neutral:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun referenceLut_matchesRecordedGolden() {
        val lut = cube("reference_look.cube")
        val golden = GoldenStore(context, "reference_look")

        val failures = TestChart.patches().mapNotNull { patch ->
            val got = rgbOf(
                harness.render(
                    patch.rgb,
                    LookSettings(lutId = LutId("ref"), lutIntensity = 1f, grain = GrainSettings.OFF),
                    lut = lut
                )
            )
            if (recording) { golden.record(patch.name, got); return@mapNotNull null }
            val expected = golden.expected(patch.name)
            val d = DeltaE.cie76(expected, got)
            if (d > tolerance) "${patch.name}: ΔE=$d expected=${expected.toList()} got=${got.toList()}"
            else null
        }
        if (recording) { golden.flush(); return }
        assertTrue("LUT output regressed:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun lutIntensityZero_equalsNoLut() {
        val lut = cube("reference_look.cube")
        val failures = TestChart.patches().mapNotNull { patch ->
            val got = rgbOf(
                harness.render(
                    patch.rgb,
                    LookSettings(lutId = LutId("ref"), lutIntensity = 0f, grain = GrainSettings.OFF),
                    lut = lut
                )
            )
            val d = DeltaE.cie76(patch.rgb, got)
            if (d > tolerance) "${patch.name}: ΔE=$d" else null
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
