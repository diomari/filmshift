package tech.filmshift.filmshift.lut

/**
 * A parsed 3D LUT.
 *
 * [data] holds size³·3 floats with R varying fastest, which is both the .cube
 * file order and the memory order glTexImage3D expects — so the array uploads
 * without a repack.
 */
class CubeLut(
    val size: Int,
    val domainMin: FloatArray,
    val domainMax: FloatArray,
    val data: FloatArray,
    val title: String? = null
) {
    /** Texel data ready for GL upload. Identity today; kept as a seam. */
    fun rgbFloats(): FloatArray = data

    /**
     * Trilinear lookup, matching what `sampler3D` does on the GPU.
     *
     * CPU-side and not on the render path — it exists so the LUT shelf can show
     * each look applied to a reference frame. Nearest-neighbour would be
     * cheaper and is unusable for that: on a 33-grid it posterises a smooth
     * gradient into visible blocks, so the thumbnail would misrepresent the
     * look it is advertising.
     */
    fun sampleTrilinear(r: Float, g: Float, b: Float): FloatArray {
        fun coord(v: Float, ch: Int): Float {
            val span = domainMax[ch] - domainMin[ch]
            val n = if (span == 0f) 0f else (v - domainMin[ch]) / span
            return n.coerceIn(0f, 1f) * (size - 1)
        }

        val x = coord(r, 0)
        val y = coord(g, 1)
        val z = coord(b, 2)
        val x0 = x.toInt().coerceIn(0, size - 2)
        val y0 = y.toInt().coerceIn(0, size - 2)
        val z0 = z.toInt().coerceIn(0, size - 2)
        val fx = x - x0
        val fy = y - y0
        val fz = z - z0

        fun at(dx: Int, dy: Int, dz: Int, ch: Int): Float =
            data[(((z0 + dz) * size + (y0 + dy)) * size + (x0 + dx)) * 3 + ch]

        return FloatArray(3) { ch ->
            val c00 = at(0, 0, 0, ch) * (1 - fx) + at(1, 0, 0, ch) * fx
            val c10 = at(0, 1, 0, ch) * (1 - fx) + at(1, 1, 0, ch) * fx
            val c01 = at(0, 0, 1, ch) * (1 - fx) + at(1, 0, 1, ch) * fx
            val c11 = at(0, 1, 1, ch) * (1 - fx) + at(1, 1, 1, ch) * fx
            val c0 = c00 * (1 - fy) + c10 * fy
            val c1 = c01 * (1 - fy) + c11 * fy
            c0 * (1 - fz) + c1 * fz
        }
    }

    /** Nearest-neighbour lookup. Classifier and test use only, not the render path. */
    fun sampleNearest(r: Float, g: Float, b: Float): FloatArray {
        fun idx(v: Float, ch: Int): Int {
            val span = domainMax[ch] - domainMin[ch]
            val n = if (span == 0f) 0f else (v - domainMin[ch]) / span
            return (n * (size - 1)).toInt().coerceIn(0, size - 1)
        }
        val i = ((idx(b, 2) * size + idx(g, 1)) * size + idx(r, 0)) * 3
        return floatArrayOf(data[i], data[i + 1], data[i + 2])
    }
}
