package tech.filmshift.filmshift.lut

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Builds a valid identity .cube of the given size. */
internal fun identityCube(size: Int, header: String = ""): String = buildString {
    if (header.isNotEmpty()) appendLine(header)
    appendLine("LUT_3D_SIZE $size")
    val d = (size - 1).toFloat()
    for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
        appendLine("${r / d} ${g / d} ${b / d}")
    }
}

class CubeParserTest {

    @Test
    fun parses_size33_identity() {
        val lut = CubeParser.parse(identityCube(33)).getOrThrow()
        assertEquals(33, lut.size)
        assertEquals(33 * 33 * 33 * 3, lut.data.size)
        // R varies fastest: texel index 1 is (r=1, g=0, b=0)
        assertEquals(1f / 32f, lut.data[3], 1e-5f)
        assertEquals(0f, lut.data[4], 1e-5f)
    }

    @Test
    fun parses_sizes17And65_bothAppearInTheWild() {
        assertEquals(17, CubeParser.parse(identityCube(17)).getOrThrow().size)
        assertEquals(65, CubeParser.parse(identityCube(65)).getOrThrow().size)
    }

    @Test
    fun stripsBom_andHandlesCrlf() {
        val text = "﻿" + identityCube(2).replace("\n", "\r\n")
        assertEquals(2, CubeParser.parse(text).getOrThrow().size)
    }

    @Test
    fun readsTitle_withQuotesAndSpaces() {
        val lut = CubeParser.parse(identityCube(2, "TITLE \"Kodak 2383 D65\"")).getOrThrow()
        assertEquals("Kodak 2383 D65", lut.title)
    }

    @Test
    fun readsDomainMinMax() {
        val text = "DOMAIN_MIN 0.0 0.0 0.0\nDOMAIN_MAX 4.0 4.0 4.0\n" + identityCube(2)
        val lut = CubeParser.parse(text).getOrThrow()
        assertEquals(4f, lut.domainMax[0], 1e-5f)
        assertEquals(0f, lut.domainMin[0], 1e-5f)
    }

    @Test
    fun ignoresCommentsAndBlankLines() {
        val text = "# exported by Resolve\n\n" + identityCube(2) + "\n# trailing\n"
        assertEquals(2, CubeParser.parse(text).getOrThrow().size)
    }

    @Test
    fun rejects1dLut_withAClearMessage() {
        val err = CubeParser.parse("LUT_1D_SIZE 1024\n0 0 0\n").exceptionOrNull()!!
        assertContains(err.message!!, "1D")
    }

    @Test
    fun rejects_wrongValueCount() {
        val truncated = identityCube(17).lines().dropLast(20).joinToString("\n")
        val err = CubeParser.parse(truncated).exceptionOrNull()!!
        assertContains(err.message!!, "Expected")
    }

    @Test
    fun rejects_missingSize() {
        assertTrue(CubeParser.parse("0.0 0.0 0.0\n").isFailure)
    }

    @Test
    fun rejects_nonNumericData() {
        val text = "LUT_3D_SIZE 2\n" + "abc def ghi\n".repeat(8)
        assertTrue(CubeParser.parse(text).isFailure)
    }

    @Test
    fun rgbFloats_matchesGlTexImage3dLayout() {
        val lut = CubeParser.parse(identityCube(4)).getOrThrow()
        val floats = lut.rgbFloats()
        assertEquals(4 * 4 * 4 * 3, floats.size)
        // last texel is (1,1,1)
        assertEquals(1f, floats[floats.size - 3], 1e-5f)
        assertEquals(1f, floats[floats.size - 1], 1e-5f)
    }
}
