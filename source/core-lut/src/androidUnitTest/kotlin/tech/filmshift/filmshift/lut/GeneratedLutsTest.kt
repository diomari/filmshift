package tech.filmshift.filmshift.lut

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The .cube files in assets/luts are produced by tools/lutgen, whose writer is
 * Python and therefore cannot be checked by the generator's own tests. This is
 * the only place the real CubeParser ever sees them.
 *
 * Without it, "the LUT generator works" would rest on the Python reimplementing
 * CubeParser's rules correctly — which is exactly the kind of duplicated
 * contract that drifts silently. Regenerating with a broken writer now fails
 * verify.sh instead of failing on someone's phone.
 */
class GeneratedLutsTest {

    private val lutDir: File? = generateSequence(File(".").absoluteFile) { it.parentFile }
        .map { File(it, "assets/luts") }
        .firstOrNull { it.isDirectory }

    private fun cubes(): List<File> =
        lutDir?.listFiles { f: File -> f.extension == "cube" }?.sortedBy { it.name } ?: emptyList()

    @Test fun everyGeneratedLutParses() {
        val files = cubes()
        // Not a skip: the assets are committed, so an empty directory means the
        // repo is wrong, not that there is nothing to test.
        assertTrue(files.isNotEmpty(), "no .cube files found under assets/luts (looked from ${File(".").absolutePath})")

        for (file in files) {
            val lut = CubeParser.parse(file.readText())
                .getOrElse { fail("${file.name} does not parse: ${it.message}") }

            assertTrue(lut.size in 2..129, "${file.name}: bad size ${lut.size}")
            assertTrue(
                lut.data.size == lut.size * lut.size * lut.size * 3,
                "${file.name}: ${lut.data.size} values for size ${lut.size}"
            )
            assertTrue(
                lut.data.all { it in 0f..1f },
                "${file.name}: values outside 0..1 — the shader clamps, so this would " +
                    "silently flatten highlights on device"
            )
            assertTrue(!lut.title.isNullOrBlank(), "${file.name}: no TITLE, so it imports unnamed")
        }
    }

    /**
     * Every shipped look must match its declared `# FILMSHIFT_LOG_CONVERSION`
     * status. Most looks are Rec.709 creative grades (false); a small,
     * explicit set are genuine log-to-film converters (true) — see
     * docs/superpowers/specs/2026-08-07-log-input-luts-design.md.
     *
     * The expected set is hardcoded here rather than derived from the file's
     * own marker: that would make the check tautological (comparing the
     * marker to itself) and catch nothing. It's an intentional allowlist, not
     * a heuristic guess.
     *
     * The heuristic alone gets some Rec.709 looks wrong: it reads a mid-grey
     * shift, and bleach-steel moves mid-grey 0.248 while nightfall-teal moves
     * it 0.149, both past the 0.12 threshold. Left unchecked they would carry
     * a "log →709" badge and fire a mismatch warning on ordinary Rec.709
     * footage — a wrong warning on the app's own default looks.
     */
    @Test fun bundledLooksMatchTheirDeclaredLogConversionStatus() {
        val logConversionLooks = setOf("golden-hour", "blue-hour", "kinetic-flare")

        for (file in cubes()) {
            val text = file.readText()
            val lut = CubeParser.parse(text).getOrThrow()
            val expected = file.nameWithoutExtension in logConversionLooks

            assertTrue(
                LutClassifier.declaredLogConversion(text) == expected,
                "${file.name}: expected FILMSHIFT_LOG_CONVERSION=$expected"
            )
            assertTrue(
                LutClassifier.classify(text, lut, file.name) == expected,
                "${file.name}: expected classify()=$expected"
            )
        }
    }

    /**
     * Guards the axis order. A LUT written with blue varying fastest parses
     * fine, has the right value count, and looks like a plausible grade — it
     * just has red and blue swapped. Only a positional check catches it.
     *
     * Probed across the middle of the cube, not at the black corner: a look
     * with a crushed toe flattens the bottom of the cube to a constant, so
     * adjacent entries there are legitimately identical and prove nothing.
     * Sweeping one input axis end to end and checking the matching OUTPUT
     * channel moves furthest survives that, and survives graded LUTs coupling
     * channels through saturation and hue work.
     */
    @Test fun eachInputAxisDrivesItsOwnChannel() {
        for (file in cubes()) {
            val lut = CubeParser.parse(file.readText()).getOrThrow()
            val n = lut.size
            val mid = n / 2

            fun at(r: Int, g: Int, b: Int): FloatArray {
                val i = ((b * n + g) * n + r) * 3
                return floatArrayOf(lut.data[i], lut.data[i + 1], lut.data[i + 2])
            }

            // axis 0 is the fastest-varying index in the file, and must be red.
            val axes = listOf(
                "red" to { t: Int -> at(t, mid, mid) },
                "green" to { t: Int -> at(mid, t, mid) },
                "blue" to { t: Int -> at(mid, mid, t) }
            )

            // A monochrome LUT outputs near-equal channels, so no output channel
            // can ever "win" its own axis and the attribution check below is not
            // just failing — it is meaningless. Such a LUT still has to respond
            // to all three inputs, which is what catches a dead or collapsed
            // cube, so it gets that weaker check instead of being skipped.
            //
            // Not exact equality: a toned black-and-white print is tinted grey,
            // not neutral grey. Measured spread is 0.02 for the mono look and
            // 0.71 for the next least saturated, so 0.1 sits in a wide gap
            // rather than being tuned to one file.
            val spread = (0 until lut.data.size step 3).maxOf { i ->
                val r = lut.data[i]; val g = lut.data[i + 1]; val b = lut.data[i + 2]
                maxOf(r, g, b) - minOf(r, g, b)
            }
            val monochrome = spread < 0.1f

            axes.forEachIndexed { channel, (name, sample) ->
                val lo = sample(0)
                val hi = sample(n - 1)
                val span = FloatArray(3) { kotlin.math.abs(hi[it] - lo[it]) }

                if (monochrome) {
                    assertTrue(
                        span.max() > 0.01f,
                        "${file.name}: monochrome LUT does not respond to the $name input axis"
                    )
                    return@forEachIndexed
                }

                val own = span[channel]
                val others = span.filterIndexed { i, _ -> i != channel }.max()
                assertTrue(
                    own > others,
                    "${file.name}: sweeping the $name input axis moved another output " +
                        "channel more than $name (${span.toList()}) — axes look transposed"
                )
            }
        }
    }
}
