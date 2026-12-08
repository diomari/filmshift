package tech.filmshift.filmshift.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import tech.filmshift.filmshift.lut.CubeLut
import kotlin.math.ln
import kotlin.math.pow

/**
 * Renders the LUT shelf thumbnails: one reference frame, graded by each LUT.
 *
 * Done on the CPU from a bundled 192x128 still rather than by grabbing a frame
 * of the user's footage. A frame from the timeline would be more relevant, but
 * it changes as the playhead moves, so chips would flicker and two looks would
 * never be compared on the same content — which is the whole point of a shelf.
 * A fixed frame makes the chips a genuine A/B.
 *
 * The source is display-referred Rec.709, the same domain the shader samples
 * most LUTs in, so no encode/decode step is needed for a creative Rec.709 look.
 * A log-conversion LUT is the exception — it expects log-encoded code values,
 * so [render] simulates a log-encoded frame first, mirroring tools/lutgen's own
 * preview tool (see generic_log_to_linear/generic_linear_to_log in lutgen.py
 * and docs/superpowers/specs/2026-08-07-log-input-luts-design.md §5). Without
 * this, a log-conversion LUT's shelf chip renders crushed and broken, because
 * it would be sampled with Rec.709 code values it was never designed for.
 */
class LutThumbnailer(private val source: Bitmap) {

    val sourceImage: ImageBitmap = source.asImageBitmap()

    private val width = source.width
    private val height = source.height
    private val pixels = IntArray(width * height).also {
        source.getPixels(it, 0, width, 0, 0, width, height)
    }

    fun render(lut: CubeLut, isLogConversion: Boolean = false): ImageBitmap {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF) / 255f
            var g = ((p shr 8) and 0xFF) / 255f
            var b = (p and 0xFF) / 255f
            if (isLogConversion) {
                r = linearToGenericLog(srgbToLinear(r))
                g = linearToGenericLog(srgbToLinear(g))
                b = linearToGenericLog(srgbToLinear(b))
            }
            val rgb = lut.sampleTrilinear(r, g, b)
            out[i] = (0xFF shl 24) or
                (channel(rgb[0]) shl 16) or
                (channel(rgb[1]) shl 8) or
                channel(rgb[2])
        }
        return Bitmap.createBitmap(out, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun channel(v: Float): Int =
        ((v.coerceIn(0f, 1f) * 255f) + 0.5f).toInt()

    companion object {
        const val ASSET = "lut-thumb-source.jpg"

        // Mirrors tools/lutgen/lutgen.py's LOG_MIN_EV/LOG_MAX_EV and
        // generic_log_to_linear/generic_linear_to_log exactly — same generic
        // approximate log curve, same 16-stop range. Kept in step deliberately;
        // see docs/superpowers/specs/2026-08-07-log-input-luts-design.md §3.
        private const val LOG_MIN_EV = -10f
        private const val LOG_MAX_EV = 6f

        private fun srgbToLinear(c: Float): Float =
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

        private fun linearToGenericLog(linear: Float): Float {
            val ev = ln(maxOf(linear, 2f.pow(LOG_MIN_EV))) / ln(2f)
            return ((ev - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV)).coerceIn(0f, 1f)
        }

        /**
         * Null if the asset is missing. The shelf then falls back to labels,
         * which is worse but works — a missing decorative asset must not stop
         * the user from applying a LUT.
         */
        fun fromAssets(context: Context): LutThumbnailer? = runCatching {
            context.assets.open(ASSET).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.let { LutThumbnailer(it) }
    }
}
