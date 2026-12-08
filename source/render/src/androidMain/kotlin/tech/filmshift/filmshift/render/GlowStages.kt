package tech.filmshift.filmshift.render

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.Effect
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import tech.filmshift.filmshift.model.DetailSettings
import tech.filmshift.filmshift.model.DiffusionSettings
import tech.filmshift.filmshift.model.FilmEffectsSettings
import tech.filmshift.filmshift.model.GlowSettings

/** Blend mode for the composite stage — additive glow vs. a normal soften mix. */
enum class GlowBlendMode { ADDITIVE, MIX }

/**
 * Holds a copy of one glow instance's pre-blur frame so its composite stage can
 * blend the blurred layer back onto it, along with that frame's dimensions.
 * One handle per [glowStages] call — see that function's doc for why each
 * instance needs its own tap rather than sharing one across multiple
 * simultaneous effects.
 *
 * [width]/[height] are the resolution the chain was running at when this
 * instance tapped it, i.e. BEFORE the downsample-blur stage shrinks the frame.
 * The composite stage returns them from its own `configure` so the chain
 * recovers full resolution after each glow instance folds its contribution in.
 */
class FrameTapHandle {
    @Volatile var texId: Int = 0
        internal set
    @Volatile var width: Int = 1
        internal set
    @Volatile var height: Int = 1
        internal set
}

/**
 * Live-updatable parameters for one glow instance, read fresh on every
 * `drawFrame` — this is what lets a slider on an ALREADY-ON effect change the
 * preview without rebuilding the effect chain.
 *
 * [radius] is deliberately NOT live. It drives the downsample factor, which
 * decides the downsample-blur stage's OUTPUT SIZE, and Media3 fixes a
 * GlShaderProgram's output size at `configure` time (the texture pool is sized
 * from it). Changing radius therefore requires a full chain rebuild, exactly
 * like toggling an effect on or off — see EditorViewModel.updateFilmEffects,
 * which routes radius changes through the rebuild path for this reason.
 */
class GlowParamsHandle(
    threshold: Float,
    val radius: Float,
    tint: Int,
    opacity: Float
) {
    @Volatile var threshold: Float = threshold
    @Volatile var opacity: Float = opacity
    /** Atomic reference publication from the UI thread to the GL thread. */
    @Volatile internal var tintUniform = rgbFloats(tint)
        private set

    internal fun setTint(rgb: Int) {
        // Tint edits are rare; one tiny allocation here is preferable to a
        // partially-written RGB triple being observed by the GL thread.
        tintUniform = rgbFloats(rgb)
    }

    private fun rgbFloats(rgb: Int) = floatArrayOf(
        ((rgb shr 16) and 0xFF) / 255f,
        ((rgb shr 8) and 0xFF) / 255f,
        (rgb and 0xFF) / 255f
    )

    /** Shrink applied before blurring — fixed for this instance's lifetime. */
    internal val downsampleFactor: Int =
        (2 + (radius.coerceIn(0f, 1f) * 6f).toInt()).coerceIn(2, 8)
}

/**
 * Passes the frame through unchanged (for the chain to continue), and
 * separately mirrors the same content into [handle]'s held texture.
 *
 * No FBO focus needs restoring after the second draw: the next chain stage's
 * own queueInputFrame focuses its own fresh output FBO before its drawFrame
 * runs, independent of whatever this stage leaves bound.
 */
@UnstableApi
class FrameTapEffect(private val handle: FrameTapHandle) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        FrameTapShaderProgram(context, useHdr, handle)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
private class FrameTapShaderProgram(
    context: Context,
    useHdr: Boolean,
    private val handle: FrameTapHandle
) : BaseGlShaderProgram(useHdr, 1) {

    private val program = FilmshiftGlProgram(
        context, "shaders/tap_vertex_es3.glsl", "shaders/tap_fragment_es3.glsl"
    )
    private var width = 1
    private var height = 1
    private var heldFboId = 0

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth.coerceAtLeast(1)
        height = inputHeight.coerceAtLeast(1)
        releaseHeldTexture()
        val texId = GlUtil.createTexture(width, height, true)
        heldFboId = GlUtil.createFboForTexture(texId)
        handle.texId = texId
        handle.width = width
        handle.height = height
        return Size(width, height)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        program.use()
        program.setSampler2D("uTexSampler", inputTexId, 0)
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
        // Draw 1: the chain's real output — the framework already focused it.
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()

        // Draw 2: identical content, into our own held texture.
        GlUtil.focusFramebufferUsingCurrentContext(heldFboId, width, height)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    private fun releaseHeldTexture() {
        if (heldFboId != 0) {
            GlUtil.deleteFbo(heldFboId)
            heldFboId = 0
        }
        if (handle.texId != 0) {
            GlUtil.deleteTexture(handle.texId)
            handle.texId = 0
        }
    }

    override fun release() {
        super.release()
        program.delete()
        releaseHeldTexture()
    }
}

/** Downsamples while thresholding (bright-pass) and box-blurring in one pass. */
@UnstableApi
class GlowDownsampleBlurEffect(private val params: GlowParamsHandle) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        GlowDownsampleBlurShaderProgram(context, useHdr, params)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
private class GlowDownsampleBlurShaderProgram(
    context: Context,
    useHdr: Boolean,
    private val params: GlowParamsHandle
) : BaseGlShaderProgram(useHdr, 1) {

    private val program = FilmshiftGlProgram(
        context, "shaders/tap_vertex_es3.glsl", "shaders/glow_downsample_blur_es3.glsl"
    )
    private var inputWidth = 1
    private var inputHeight = 1
    private val inputSize = FloatArray(2) { 1f }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        inputSize[0] = this.inputWidth.toFloat()
        inputSize[1] = this.inputHeight.toFloat()
        val outW = (this.inputWidth / params.downsampleFactor).coerceAtLeast(2)
        val outH = (this.inputHeight / params.downsampleFactor).coerceAtLeast(2)
        return Size(outW, outH)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        program.use()
        program.setSampler2D("uTexSampler", inputTexId, 0)
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
        program.setFloats("uInputSize", inputSize)
        program.setFloat("uThreshold", params.threshold)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        program.delete()
    }
}

/** Blends a blurred layer back onto [handle]'s tapped pre-blur frame. */
@UnstableApi
class GlowCompositeEffect(
    private val handle: FrameTapHandle,
    private val params: GlowParamsHandle,
    private val blendMode: GlowBlendMode
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        GlowCompositeShaderProgram(context, useHdr, handle, params, blendMode)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
private class GlowCompositeShaderProgram(
    context: Context,
    useHdr: Boolean,
    private val handle: FrameTapHandle,
    private val params: GlowParamsHandle,
    private val blendMode: GlowBlendMode
) : BaseGlShaderProgram(useHdr, 1) {

    private val program = FilmshiftGlProgram(
        context, "shaders/tap_vertex_es3.glsl", "shaders/glow_composite_es3.glsl"
    )

    /**
     * This stage's INPUT is the deliberately-shrunken downsample-blur output, so
     * inputWidth/inputHeight are the SMALL size — returning them would leave the
     * whole rest of the chain running at 1/factor resolution (and collapse to a
     * few pixels once several effects stack). The tap knows the resolution the
     * chain was at before the shrink, and that is what the chain must continue
     * at. Both samplers are normalized vUv reads, so the small blur simply
     * upsamples via GL's bilinear filtering at the larger raster.
     */
    override fun configure(inputWidth: Int, inputHeight: Int): Size =
        Size(handle.width, handle.height)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        program.use()
        program.setSampler2D("uTexSampler", inputTexId, 0)
        program.setSampler2D("uOriginal", handle.texId, 1)
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
        program.setFloats("uTint", params.tintUniform)
        program.setFloat("uOpacity", params.opacity)
        program.setInt("uBlendMode", if (blendMode == GlowBlendMode.MIX) 1 else 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        program.delete()
    }
}

/**
 * One glow instance's parameters, before any GL object exists.
 *
 * [threshold] 0 blurs the whole frame (De-sharpen, Mist's blur component);
 * >0 bright-passes before blurring (Bloom, Halation, Mist's glow component).
 * [radius] trades quality for cost via the downsample factor — a larger
 * apparent radius costs the same as a small one, since it only changes how far
 * the frame is shrunk before blurring, not how many texels are sampled.
 */
data class GlowSpec(
    val threshold: Float,
    val radius: Float,
    /** Packed 0xRRGGBB, matching SplitTone and GlowSettings.tint. */
    val tint: Int,
    val opacity: Float,
    val blendMode: GlowBlendMode
)

/**
 * The GL effects for a set of glow instances plus the handles that keep their
 * live parameters writable after the chain is built. [handles] is parallel to
 * the spec list it was built from, which is what makes a later live update able
 * to address them without re-deriving chain order.
 */
@UnstableApi
class GlowChain(val effects: List<Effect>, val handles: List<GlowParamsHandle>) {
    operator fun plus(other: GlowChain): GlowChain =
        GlowChain(effects + other.effects, handles + other.handles)

    companion object {
        val EMPTY = GlowChain(emptyList(), emptyList())
    }
}

/**
 * One reusable "glow chain segment": tap the current frame, downsample+blur
 * (optionally bright-pass thresholded), then composite the blurred layer back
 * onto the tap. Returns an empty chain when the spec's opacity is 0 — an effect
 * that is off costs nothing.
 *
 * Each call gets its OWN [FrameTapHandle] and therefore its own tap, even when
 * chained back-to-back for multiple simultaneous effects (e.g. Bloom then
 * Halation): each effect's composite must blend onto whatever the chain holds
 * at THAT point (including any earlier effect's contribution), not onto a
 * single frame tapped once before any of them ran — otherwise a later effect's
 * composite would silently discard an earlier one's contribution.
 */
@UnstableApi
fun glowStages(spec: GlowSpec): GlowChain {
    if (spec.opacity <= 0f) return GlowChain.EMPTY
    val tap = FrameTapHandle()
    val params = GlowParamsHandle(spec.threshold, spec.radius, spec.tint, spec.opacity)
    return GlowChain(
        listOf(
            FrameTapEffect(tap),
            GlowDownsampleBlurEffect(params),
            GlowCompositeEffect(tap, params, spec.blendMode)
        ),
        listOf(params)
    )
}

private const val NEUTRAL_TINT = 0xFFFFFF

/** De-sharpen: whole-frame soften at a fixed radius, mixed back at [detail]'s strength. */
fun detailGlowSpec(detail: DetailSettings): GlowSpec = GlowSpec(
    threshold = 0f,
    radius = 0.5f,
    tint = NEUTRAL_TINT,
    opacity = detail.strength,
    blendMode = GlowBlendMode.MIX
)

fun glowSettingsSpec(glow: GlowSettings, blendMode: GlowBlendMode): GlowSpec = GlowSpec(
    threshold = glow.threshold,
    radius = glow.radius,
    tint = glow.tint,
    opacity = glow.opacity,
    blendMode = blendMode
)

/**
 * Mist/Diffusion is two glow instances: a whole-image soften and a highlight
 * glow. Fixed threshold/radius for the glow component — per the design spec,
 * Mist deliberately exposes one "glow" knob rather than a full GlowSettings, to
 * keep it from becoming "Bloom configured a second way."
 */
fun diffusionGlowSpecs(diffusion: DiffusionSettings): List<GlowSpec> = listOf(
    GlowSpec(
        threshold = 0f,
        radius = diffusion.blur,
        tint = NEUTRAL_TINT,
        opacity = diffusion.opacity * diffusion.blur,
        blendMode = GlowBlendMode.MIX
    ),
    GlowSpec(
        threshold = 0.85f,
        radius = 0.4f,
        tint = NEUTRAL_TINT,
        opacity = diffusion.opacity * diffusion.glow,
        blendMode = GlowBlendMode.ADDITIVE
    )
)

/**
 * Every glow instance a clip's film effects call for, in chain order, including
 * the ones whose opacity is 0 (those contribute no stages). This single
 * definition of order is what lets a live parameter update address the handles
 * a previous build produced.
 */
fun glowSpecsFor(effects: FilmEffectsSettings): List<GlowSpec> =
    listOf(detailGlowSpec(effects.detail), glowSettingsSpec(effects.bloom, GlowBlendMode.ADDITIVE)) +
        diffusionGlowSpecs(effects.diffusion) +
        glowSettingsSpec(effects.halation, GlowBlendMode.ADDITIVE)

/**
 * Pushes the live-updatable parameters of [effects] into an already-built
 * chain's handles, so an adjustment to an already-on effect reaches the GPU
 * without a rebuild.
 *
 * Silently does nothing if the shape changed (a different number of active
 * instances), because that case is a rebuild, not a live update — the caller
 * decides which path applies. Radius is not live; see [GlowParamsHandle].
 */
@UnstableApi
fun GlowChain.applyLiveParams(effects: FilmEffectsSettings) {
    val active = glowSpecsFor(effects).filter { it.opacity > 0f }
    if (active.size != handles.size) return
    active.forEachIndexed { i, spec ->
        handles[i].threshold = spec.threshold
        handles[i].setTint(spec.tint)
        handles[i].opacity = spec.opacity
    }
}
