package tech.filmshift.filmshift.render

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.lut.CubeParser

@RunWith(AndroidJUnit4::class)
class LutTextureTest {

    private lateinit var gl: OffscreenGlContext

    @Before fun setUp() { gl = OffscreenGlContext.create() }
    @After fun tearDown() { gl.release() }

    private fun identityCube(size: Int) = buildString {
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            appendLine("${r / d} ${g / d} ${b / d}")
        }
    }

    @Test
    fun upload_producesAValidTextureName() {
        val lut = CubeParser.parse(identityCube(17)).getOrThrow()
        val tex = LutTexture.upload(lut)
        assertNotEquals(0, tex.texId)
        assertEquals(17, tex.size)
        tex.delete()
    }

    @Test
    fun delete_isIdempotent() {
        val tex = LutTexture.upload(CubeParser.parse(identityCube(2)).getOrThrow())
        tex.delete(); tex.delete()
        assertEquals(0, tex.texId)
    }
}
