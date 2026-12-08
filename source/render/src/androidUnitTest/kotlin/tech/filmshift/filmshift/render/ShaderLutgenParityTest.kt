package tech.filmshift.filmshift.render

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The grading math now has two implementations: `tools/lutgen/lutgen.py`, which
 * bakes the nine shipped `.cube` looks, and `filmshift_fragment_es3.glsl`, which
 * grades live. The design doc's §7 commits to keeping them reconcilable in both
 * directions — a fix made on one side gets back-ported to the other.
 *
 * The real cross-check is the golden-frame comparison of a `GradeSettings`
 * against the baked LUT of the same look, and that needs a GPU. This test is
 * the part that can run on every commit: it pins the shared *constants* — the
 * numbers that silently change the meaning of a look if one file is edited
 * alone. It cannot catch a restructured algorithm, only a drifted number, which
 * is the failure that has actually happened to files like these.
 */
class ShaderLutgenParityTest {

    private val python by lazy { repoFile("tools/lutgen/lutgen.py").readText() }
    private val glsl by lazy {
        repoFile("render/src/androidMain/assets/shaders/filmshift_fragment_es3.glsl").readText()
    }

    @Test fun logEncodingBrackets_match() {
        assertEquals(
            python.floatAfter("""LOG_MIN_EV, LOG_MAX_EV = (-?[\d.]+), ([\d.]+)""", group = 1),
            glsl.floatAfter("""const float LOG_MIN_EV = (-?[\d.]+);"""),
            "log range floor"
        )
        assertEquals(
            python.floatAfter("""LOG_MIN_EV, LOG_MAX_EV = -?[\d.]+, ([\d.]+)"""),
            glsl.floatAfter("""const float LOG_MAX_EV = ([\d.]+);"""),
            "log range ceiling"
        )
    }

    /**
     * lutgen computes LOG_GREY from log2(0.18); GLSL has no compile-time log2,
     * so the shader carries the evaluated constant. That is exactly the kind of
     * hand-copied number that rots.
     */
    @Test fun midGreyConstant_matchesLog2Of18Percent() {
        val expected = kotlin.math.log2(0.18)
        val inShader = glsl.floatAfter("""const float LOG_GREY = \((-?[\d.]+) -""")
        assertTrue(
            kotlin.math.abs(inShader - expected) < 1e-6,
            "shader LOG_GREY uses $inShader for log2(0.18), which is $expected"
        )
    }

    @Test fun lumaCoefficients_match() {
        val py = python.floatsAfter("""LUMA = np\.array\(\[([\d., ]+)\]""")
        val gl = glsl.floatsAfter("""const vec3 LUMA = vec3\(([\d., ]+)\);""")
        assertEquals(py, gl, "Rec.709 luma weights")
    }

    /** The white-balance gains: warm/cool on R and B, green/magenta on G. */
    @Test fun whiteBalanceGains_match() {
        val py = python.floatsAfter(
            """1\.0 \+ (0\.\d+) \* temp,\s*\n\s*1\.0 \+ (0\.\d+) \* tint \* -1\.0 \+ (0\.\d+) \* temp,"""
        )
        val gl = glsl.floatsAfter(
            """1\.0 \+ (0\.\d+) \* temp,\s*\n\s*1\.0 - (0\.\d+) \* tint \+ (0\.\d+) \* temp,"""
        )
        assertEquals(py, gl, "temp/tint channel gains")
    }

    /**
     * The saturation gate that keeps hue-dependent stages off the neutral axis.
     * lutgen's comment is explicit that 0.30 is set by what a 33-grid can
     * store, not by taste — so a live grade using a different width would stop
     * matching its own baked LUT near greys.
     */
    @Test fun neutralAxisGateWidth_matches() {
        assertEquals(
            python.floatAfter("""gate = np\.clip\(s0 / ([\d.]+),"""),
            glsl.floatAfter("""float gate = clamp\(hsv\.y / ([\d.]+),"""),
            "hue gate width"
        )
    }

    @Test fun skinProtectHue_andWidthMatch() {
        val py = python.floatsAfter("""protect = hue_weight\(h, ([\d.]+), ([\d.]+)\)""")
        val gl = glsl.floatsAfter("""hueWeight\(h, ([\d.]+), ([\d.]+)\)""")
        assertEquals(py, gl, "skin hue centre and falloff")
    }

    /** The toe/shoulder blend window either side of mid-grey. */
    @Test fun toneCurveBlendWindow_matches() {
        val py = python.floatsAfter("""t = np\.clip\(\(L - \(LOG_GREY - ([\d.]+)\)\) / ([\d.]+),""")
        val gl = glsl.floatsAfter("""clamp\(\(L - \(LOG_GREY - ([\d.]+)\)\) / ([\d.]+),""")
        assertEquals(py, gl, "s-curve blend window")
    }

    /** Split tone's shadow/highlight key, and the 0.5 hue normalisation. */
    @Test fun splitToneKey_matches() {
        assertEquals(
            python.floatsAfter("""t = np\.clip\(\(luma - balance\) \* ([\d.]+) \+ ([\d.]+),"""),
            glsl.floatsAfter("""clamp\(\(luma - uSplitBalance\) \* ([\d.]+) \+ ([\d.]+),"""),
            "split tone luma key"
        )
        assertEquals(
            python.floatAfter("""return c / max\(c\.mean\(\), 1e-6\) \* ([\d.]+)"""),
            glsl.floatAfter("""max\(\(c\.r \+ c\.g \+ c\.b\) / 3\.0, 1e-6\) \* ([\d.]+)"""),
            "hue-only normalisation"
        )
    }

    // ---- helpers ----

    private fun String.floatAfter(pattern: String, group: Int = 1): Double =
        floatsAfter(pattern)[group - 1]

    private fun String.floatsAfter(pattern: String): List<Double> {
        val m = Regex(pattern).find(this)
            ?: fail("pattern not found, so one of the two files was restructured: $pattern")
        return m.groupValues.drop(1).flatMap { value ->
            value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { it.toDouble() }
        }
    }

    /**
     * Gradle runs unit tests with the module directory as the working
     * directory, but that is a convention rather than a promise, so the repo
     * root is found by walking up to the marker instead of assuming a depth.
     */
    private fun repoFile(path: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, path)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        fail("could not find $path from ${File(".").absolutePath}")
    }
}
