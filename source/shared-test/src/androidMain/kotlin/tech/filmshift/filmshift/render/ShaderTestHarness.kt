package tech.filmshift.filmshift.render

import android.content.Context
import android.opengl.GLES30
import tech.filmshift.filmshift.lut.CubeLut
import tech.filmshift.filmshift.model.LookSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Renders one frame through FilmshiftShaderProgram into an offscreen FBO and
 * reads it back, so shader behaviour can be asserted without a player, a codec,
 * or a file. Everything here runs on the calling (instrumentation) thread with
 * a current EGL context.
 */
class ShaderTestHarness(private val context: Context) {

    private val gl = OffscreenGlContext.create()

    fun release() = gl.release()

    fun render(
        inputRgb: IntArray,
        look: LookSettings,
        lut: CubeLut? = null,
        bypass: Boolean = false,
        presentationTimeUs: Long = 0,
        width: Int = 64,
        height: Int = 64
    ): ByteArray {
        val plane = renderPlaneBytes(inputRgb, look, lut, bypass, presentationTimeUs, width, height)
        val centre = ((height / 2) * width + width / 2) * 4
        return plane.copyOfRange(centre, centre + 4)
    }

    /** Full luminance plane (one byte per pixel, red channel) for statistics. */
    fun renderPlane(
        grey: Int,
        look: LookSettings,
        lut: CubeLut? = null,
        presentationTimeUs: Long = 0,
        width: Int = 256,
        height: Int = 256
    ): ByteArray {
        val rgba = renderPlaneBytes(
            intArrayOf(grey, grey, grey), look, lut, false,
            presentationTimeUs, width, height
        )
        return ByteArray(width * height) { rgba[it * 4] }
    }

    /**
     * Renders an arbitrary ARGB image through the shader and returns ARGB.
     * Used by the visual dump, so a human can look at the result rather than
     * only at assertions.
     */
    fun renderArgb(
        src: IntArray,
        width: Int,
        height: Int,
        look: LookSettings,
        lut: CubeLut? = null,
        bypass: Boolean = false,
        presentationTimeUs: Long = 0
    ): IntArray {
        val rgba = renderBytes(
            textureFromArgb(width, height, src), look, lut, bypass,
            presentationTimeUs, width, height
        )
        return IntArray(width * height) { i ->
            val r = rgba[i * 4].toInt() and 0xFF
            val g = rgba[i * 4 + 1].toInt() and 0xFF
            val b = rgba[i * 4 + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    fun stdDev(plane: ByteArray): Double {
        val mean = plane.sumOf { (it.toInt() and 0xFF).toDouble() } / plane.size
        val v = plane.sumOf { val d = (it.toInt() and 0xFF) - mean; d * d } / plane.size
        return sqrt(v)
    }

    private fun renderPlaneBytes(
        inputRgb: IntArray,
        look: LookSettings,
        lut: CubeLut?,
        bypass: Boolean,
        presentationTimeUs: Long,
        width: Int,
        height: Int
    ): ByteArray = renderBytes(
        solidTexture(width, height, inputRgb), look, lut, bypass,
        presentationTimeUs, width, height
    )

    private fun renderBytes(
        inputTex: Int,
        look: LookSettings,
        lut: CubeLut?,
        bypass: Boolean,
        presentationTimeUs: Long,
        width: Int,
        height: Int
    ): ByteArray {
        val state = LookState(look).apply { setLut(lut); setBypass(bypass) }
        val program = FilmshiftShaderProgram(
            context, useHdr = false, lookSource = state,
            frameDurationUs = 41_667L
        )
        program.configure(width, height)

        val fbo = IntArray(1); GLES30.glGenFramebuffers(1, fbo, 0)
        val outTex = solidTexture(width, height, intArrayOf(0, 0, 0))
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, outTex, 0
        )
        check(
            GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) ==
                GLES30.GL_FRAMEBUFFER_COMPLETE
        ) { "incomplete framebuffer at ${width}x$height" }
        GLES30.glViewport(0, 0, width, height)

        program.drawFrame(inputTex, presentationTimeUs)
        GLES30.glFinish()

        val buf = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        val out = ByteArray(width * height * 4)
        buf.position(0); buf.get(out)

        program.release()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDeleteFramebuffers(1, fbo, 0)
        GLES30.glDeleteTextures(2, intArrayOf(inputTex, outTex), 0)
        return out
    }

    private fun solidTexture(width: Int, height: Int, rgb: IntArray): Int {
        val px = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        repeat(width * height) {
            px.put(rgb[0].toByte()); px.put(rgb[1].toByte()); px.put(rgb[2].toByte()); px.put(0xFF.toByte())
        }
        return uploadRgba(width, height, px)
    }

    private fun textureFromArgb(width: Int, height: Int, argb: IntArray): Int {
        val px = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        for (c in argb) {
            px.put(((c shr 16) and 0xFF).toByte())
            px.put(((c shr 8) and 0xFF).toByte())
            px.put((c and 0xFF).toByte())
            px.put(0xFF.toByte())
        }
        return uploadRgba(width, height, px)
    }

    private fun uploadRgba(width: Int, height: Int, px: ByteBuffer): Int {
        px.position(0)
        val ids = IntArray(1); GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px
        )
        return ids[0]
    }
}
