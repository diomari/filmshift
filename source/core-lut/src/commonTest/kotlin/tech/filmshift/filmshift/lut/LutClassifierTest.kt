package tech.filmshift.filmshift.lut

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun cube(size: Int, transform: (Float) -> Float): CubeLut {
    val d = (size - 1).toFloat()
    val data = FloatArray(size * size * size * 3)
    var i = 0
    for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
        data[i++] = transform(r / d)
        data[i++] = transform(g / d)
        data[i++] = transform(b / d)
    }
    return CubeLut(size, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f), data)
}

class LutClassifierTest {

    @Test
    fun declaredCategory_readsPortraitMetadataCaseInsensitively() {
        assertEquals(
            "portrait",
            LutClassifier.declaredCategory("# filmshift_category PoRtRaIt\nLUT_3D_SIZE 2")
        )
    }

    @Test
    fun declaredCategory_isNullWhenMetadataIsAbsent() {
        assertNull(LutClassifier.declaredCategory("TITLE \"Look\"\nLUT_3D_SIZE 2"))
    }

    @Test
    fun identityLut_isNotALogConversion() {
        assertFalse(LutClassifier.looksLikeLogConversion(cube(17) { it }, "MyLook.cube"))
    }

    @Test
    fun lutThatLiftsMidGreyStrongly_isALogConversion() {
        // A conversion moves mid-grey a long way; a creative look rarely does.
        val conversion = cube(17) { v -> (v * v).coerceIn(0f, 1f) }
        assertTrue(LutClassifier.looksLikeLogConversion(conversion, "look.cube"))
    }

    @Test
    fun filenameMentioningALogFormat_isALogConversion() {
        assertTrue(LutClassifier.looksLikeLogConversion(cube(17) { it }, "SLog3_to_Rec709.cube"))
        assertTrue(LutClassifier.looksLikeLogConversion(cube(17) { it }, "vlog-to-709.CUBE"))
    }

    @Test
    fun titleMentioningALogFormat_isALogConversion() {
        val lut = CubeLut(
            2, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f),
            FloatArray(24), title = "C-Log3 to Rec.709"
        )
        assertTrue(LutClassifier.looksLikeLogConversion(lut, "untitled.cube"))
    }
}
