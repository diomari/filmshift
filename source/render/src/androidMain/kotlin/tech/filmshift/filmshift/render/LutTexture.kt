package tech.filmshift.filmshift.render

import android.opengl.GLES30
import tech.filmshift.filmshift.lut.CubeLut
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * A .cube uploaded as a GL_RGB16F 3D texture. Float storage, not RGBA8:
 * an 8-bit LUT texture quantises the transform and shows as banding in skies,
 * which is exactly the footage this app is for.
 *
 * Must be constructed and deleted on the GL thread.
 */
class LutTexture private constructor(id: Int, val size: Int) {

    @Volatile
    var texId: Int = id
        private set

    fun delete() {
        if (texId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
            texId = 0
        }
    }

    companion object {
        fun upload(lut: CubeLut): LutTexture {
            val floats: FloatArray = lut.rgbFloats()
            val buffer: FloatBuffer = ByteBuffer
                .allocateDirect(floats.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(floats)
            buffer.position(0)

            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            val id = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, id)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(
                GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB16F,
                lut.size, lut.size, lut.size, 0,
                GLES30.GL_RGB, GLES30.GL_FLOAT, buffer
            )
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
            return LutTexture(id, lut.size)
        }
    }
}
