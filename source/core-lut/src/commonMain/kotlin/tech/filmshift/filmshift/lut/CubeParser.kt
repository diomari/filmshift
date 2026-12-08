package tech.filmshift.filmshift.lut

object CubeParser {

    private val WS = Regex("\\s+")

    /** U+FEFF. Windows-exported LUTs often carry one and choke naive parsers. */
    private const val BOM = "﻿"

    fun parse(text: String): Result<CubeLut> = runCatching {
        var size = -1
        var title: String? = null
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        val values = ArrayList<Float>(35937 * 3)

        for (raw in text.lineSequence()) {
            val line = raw.removePrefix(BOM).trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            when {
                line.startsWith("TITLE") ->
                    title = line.substringAfter("TITLE").trim().trim('"')

                line.startsWith("LUT_3D_SIZE") ->
                    size = line.split(WS)[1].toInt()

                line.startsWith("LUT_1D_SIZE") ->
                    error("1D LUTs are not supported. Filmshift needs a 3D .cube LUT.")

                line.startsWith("DOMAIN_MIN") ->
                    domainMin = line.split(WS).drop(1).map { it.toFloat() }.toFloatArray()

                line.startsWith("DOMAIN_MAX") ->
                    domainMax = line.split(WS).drop(1).map { it.toFloat() }.toFloatArray()

                else -> {
                    val parts = line.split(WS)
                    require(parts.size == 3) { "Malformed data line: \"$line\"" }
                    parts.forEach { values.add(it.toFloat()) }
                }
            }
        }

        require(size in 2..129) { "Unsupported LUT size: $size" }
        require(domainMin.size == 3 && domainMax.size == 3) {
            "DOMAIN_MIN/DOMAIN_MAX need three components"
        }
        val expected = size * size * size * 3
        require(values.size == expected) {
            "Expected $expected values for size $size, found ${values.size}"
        }
        CubeLut(size, domainMin, domainMax, values.toFloatArray(), title)
    }
}
