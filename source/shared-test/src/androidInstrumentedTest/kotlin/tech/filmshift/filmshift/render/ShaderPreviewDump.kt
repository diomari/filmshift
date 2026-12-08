package tech.filmshift.filmshift.render

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.lut.CubeParser
import tech.filmshift.filmshift.model.Adjustments
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.LutId
import java.io.File

/**
 * Not an assertion — a human check. Renders one synthetic frame under several
 * looks and writes PNGs to the device, so the shader can be *looked at* long
 * before there is an app to look at it in.
 *
 * Run via `scripts/shader-preview.sh`, which pulls the PNGs to
 * `build/shader-preview/`.
 */
@RunWith(AndroidJUnit4::class)
class ShaderPreviewDump {

    private lateinit var harness: ShaderTestHarness

    @Before fun setUp() {
        harness = ShaderTestHarness(InstrumentationRegistry.getInstrumentation().context)
    }
    @After fun tearDown() = harness.release()

    private val width = 960
    private val height = 540

    /**
     * A flat, low-contrast frame standing in for log footage: a broad sky-like
     * vertical ramp (where banding and grain are most visible) crossed by a
     * horizontal luminance ramp, plus a row of saturated patches.
     */
    private fun logLikeFrame(): IntArray = IntArray(width * height) { i ->
        val x = i % width
        val y = i / width
        val hx = x.toFloat() / width
        val vy = y.toFloat() / height

        if (vy > 0.82f) {
            // Colour patches along the bottom, to make a LUT's hue shifts obvious.
            val patch = (hx * 6f).toInt().coerceIn(0, 5)
            val c = when (patch) {
                0 -> intArrayOf(180, 120, 110)   // skin
                1 -> intArrayOf(120, 150, 120)   // foliage
                2 -> intArrayOf(110, 130, 170)   // sky
                3 -> intArrayOf(170, 150, 110)   // warm highlight
                4 -> intArrayOf(90, 90, 95)      // neutral shadow
                else -> intArrayOf(140, 140, 140) // mid grey
            }
            argb(c[0], c[1], c[2])
        } else {
            // Log-ish: compressed into the 0.15..0.75 range, slightly cool.
            val luma = 0.15f + (0.35f * hx + 0.45f * (1f - vy)) * 0.6f
            val r = (luma * 255f * 0.97f).toInt()
            val g = (luma * 255f).toInt()
            val b = (luma * 255f * 1.05f).toInt()
            argb(r, g, b)
        }
    }

    private fun argb(r: Int, g: Int, b: Int) =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** A plausible creative look: lifted shadows, warm highlights, teal shadows. */
    private fun filmLookCube(size: Int = 33) = buildString {
        appendLine("TITLE \"Filmshift Preview Look\"")
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            val rf = r / d
            val gf = g / d
            val bf = b / d
            // S-curve for contrast, then split-tone.
            fun s(v: Float) = v * v * (3f - 2f * v)
            val lift = 0.04f
            val or = (s(rf) * 1.06f + lift * 0.6f).coerceIn(0f, 1f)
            val og = (s(gf) * 1.00f + lift * 0.8f).coerceIn(0f, 1f)
            val ob = (s(bf) * 0.94f + lift * 1.4f).coerceIn(0f, 1f)
            appendLine("$or $og $ob")
        }
    }

    @Test
    fun dumpLooks() {
        val lut = CubeParser.parse(filmLookCube()).getOrThrow()
        val src = logLikeFrame()
        // externalMediaDirs, not getExternalFilesDir: on API 30+ the adb shell
        // user cannot read another app's Android/data, so the script could not
        // pull the results. Android/media is readable.
        val dir = File(
            InstrumentationRegistry.getInstrumentation().targetContext
                .externalMediaDirs.first(),
            "shader-preview"
        ).apply { mkdirs(); listFiles()?.forEach { it.delete() } }

        fun dump(name: String, look: LookSettings, useLut: Boolean = true) {
            val out = harness.renderArgb(
                src, width, height, look,
                lut = if (useLut) lut else null,
                presentationTimeUs = 1_000_000
            )
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            // GL reads back bottom-row-first; flip so the PNG is right way up.
            val flipped = IntArray(out.size)
            for (y in 0 until height) {
                System.arraycopy(out, (height - 1 - y) * width, flipped, y * width, width)
            }
            bmp.setPixels(flipped, 0, width, 0, 0, width, height)
            File(dir, "$name.png").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bmp.recycle()
        }

        val graded = LookSettings(lutId = LutId("preview"), lutIntensity = 1f)

        dump("00-source", LookSettings(), useLut = false)
        dump("01-lut-only", graded)
        dump("02-lut-grain-subtle", graded.copy(grain = GrainSettings(0.35f, 1.2f, 0.5f)))
        dump("03-lut-grain-heavy", graded.copy(grain = GrainSettings(0.9f, 2.5f, 0.8f)))
        dump("04-grain-only", LookSettings(grain = GrainSettings(0.6f, 1.5f, 0.5f)), useLut = false)
        dump(
            "05-full-look",
            graded.copy(
                grain = GrainSettings(0.45f, 1.4f, 0.6f),
                adjustments = Adjustments(exposure = 0.3f, contrast = 0.15f, saturation = -0.1f)
            )
        )

        println("shader preview written to ${dir.absolutePath}")
    }
}
