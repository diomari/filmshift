package tech.filmshift.filmshift.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import tech.filmshift.filmshift.lut.CubeLut

/**
 * One pass, both effects: adjustments -> LUT -> grain.
 *
 * Parameters are read from [lookSource] on every drawFrame and pushed as
 * uniforms. Nothing here is rebuilt when the user drags a slider, which is what
 * makes project.md's <100 ms interaction target reachable. The only expensive
 * operation is a LUT texture upload, and that happens only when the CubeLut
 * instance actually changes.
 */
@UnstableApi
class FilmshiftShaderProgram(
    context: Context,
    useHdr: Boolean,
    private val lookSource: LookSource,
    private val frameDurationUs: Long
) : BaseGlShaderProgram(/* useHighPrecisionColorComponents= */ useHdr, /* texturePoolCapacity= */ 1) {

    private val program = FilmshiftGlProgram(
        context,
        "shaders/filmshift_vertex_es3.glsl",
        "shaders/filmshift_fragment_es3.glsl"
    )

    companion object {
        private val LUT_DOMAIN_MIN = floatArrayOf(0f, 0f, 0f)
        private val LUT_DOMAIN_MAX = floatArrayOf(1f, 1f, 1f)

        /**
         * Test hook, called on the GL thread with every frame's presentation
         * timestamp and the parameters it was drawn with. Null in production.
         *
         * It is the only place the question "was this frame graded as its own
         * clip?" can be answered — everything above the GL thread can only say
         * what it intended.
         */
        @JvmStatic
        @Volatile
        var frameProbe: ((Long, LookFrame) -> Unit)? = null
    }

    private var outputWidth = 1
    private var outputHeight = 1
    private val outputSize = FloatArray(2) { 1f }
    private val gradeUniformCache = GradeUniformCache()

    private var lutTexture: LutTexture? = null
    private var uploadedLut: CubeLut? = null

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputWidth = inputWidth
        outputHeight = inputHeight
        outputSize[0] = inputWidth.toFloat()
        outputSize[1] = inputHeight.toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        // Asked per frame, with the frame's own timestamp: in preview that is
        // what makes a cut change grade on exactly the right frame instead of
        // whenever the main thread gets round to it.
        val frame = lookSource.frameAt(presentationTimeUs)
        frameProbe?.invoke(presentationTimeUs, frame)
        syncLutTexture(frame.lut)

        program.use()
        program.setSampler2D("uTexSampler", inputTexId, /* unit= */ 0)
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )

        val tex = lutTexture
        val lutEnabled = tex != null && frame.settings.lutId != null
        // The sampler must be bound even when unused: sampling an unbound
        // sampler3D is undefined behaviour, not a no-op, on some drivers.
        program.setSampler3D("uLut", tex?.texId ?: 0, /* unit= */ 1)
        program.setFloat("uLutSize", tex?.size?.toFloat() ?: 2f)

        val lut = frame.lut
        program.setFloats("uLutDomainMin", lut?.domainMin ?: LUT_DOMAIN_MIN)
        program.setFloats("uLutDomainMax", lut?.domainMax ?: LUT_DOMAIN_MAX)
        program.setFloat("uLutEnabled", if (lutEnabled) 1f else 0f)
        program.setFloat("uLutIntensity", frame.settings.lutIntensity.coerceIn(0f, 1f))

        val adj = frame.settings.adjustments
        program.setFloat("uExposure", adj.exposure)
        program.setFloat("uContrast", adj.contrast)
        program.setFloat("uSaturation", adj.saturation)

        setGradeUniforms(gradeUniformCache.uniformsFor(frame.settings.grade))

        val grain = frame.settings.grain
        program.setFloat(
            "uGrainIntensity",
            if (grain.enabled) grain.intensity.coerceIn(0f, 1f) else 0f
        )
        program.setFloat("uGrainSize", grain.size.coerceAtLeast(0.5f))
        program.setFloat("uRoughness", grain.roughness.coerceIn(0f, 1f))
        program.setFloat("uShadowWeight", grain.shadowWeight)
        program.setFloat("uHighlightWeight", grain.highlightWeight)
        program.setFloats("uOutputSize", outputSize)
        program.setFloat("uBlackLift", frame.settings.effects.diffusion.blackLift)

        // project.md §6.3: seed from the presentation timestamp, never a frame
        // counter, so the same timestamp always yields the same grain and
        // preview/export A-B comparison is meaningful.
        program.setFloat(
            "uFrameSeed",
            (presentationTimeUs / frameDurationUs.coerceAtLeast(1L)).toFloat()
        )

        program.setFloat("uBypass", if (frame.bypass || !frame.settings.enabled) 1f else 0f)
        program.setInt(
            "uSplitMode",
            when (frame.splitMode) {
                SplitMode.NONE -> 0
                SplitMode.VERTICAL -> 1
                SplitMode.HORIZONTAL -> 2
            }
        )
        program.setInt("uQuarterTurns", frame.rotationDegrees / 90)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, /* first= */ 0, /* count= */ 4)

        // Leave unit 0 active. Media3 chains shader programs in one context and
        // the next one in the chain may reasonably assume the default unit.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GlUtil.checkGlError()
    }

    private fun setGradeUniforms(g: GradeUniforms) {
        program.setFloat("uGradeEnabled", if (g.enabled) 1f else 0f)
        program.setFloat("uToneEnabled", if (g.toneEnabled) 1f else 0f)
        program.setFloats("uTone", g.tone)
        program.setFloats("uWhiteBalance", g.whiteBalance)
        program.setFloats("uChannelGamma", g.channelGamma)
        program.setFloat("uGradeSaturation", g.saturation)
        program.setFloat("uVibrance", g.vibrance)
        program.setFloat("uSkinProtect", g.skinProtect)

        program.setInt("uHueBandCount", g.bandCount)
        // Skipped entirely at zero bands: glUniform4fv with count 0 is a no-op
        // at best, and the loop in the shader never reads them.
        if (g.bandCount > 0) {
            program.setFloatArray("uHueBands", g.bands, /* componentsPerElement= */ 4)
            program.setFloatArray("uHueBandLum", g.bandLum, /* componentsPerElement= */ 1)
        }

        program.setFloats("uSplitShadows", g.splitShadows)
        program.setFloats("uSplitHighlights", g.splitHighlights)
        program.setFloat("uSplitBalance", g.splitBalance)
        program.setFloat("uSplitStrength", g.splitStrength)
    }

    private fun syncLutTexture(lut: CubeLut?) {
        if (lut === uploadedLut) return
        lutTexture?.delete()
        lutTexture = lut?.let { LutTexture.upload(it) }
        uploadedLut = lut
    }

    override fun release() {
        super.release()
        lutTexture?.delete()
        lutTexture = null
        uploadedLut = null
        program.delete()
    }
}
