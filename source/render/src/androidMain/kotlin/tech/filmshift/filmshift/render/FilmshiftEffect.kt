package tech.filmshift.filmshift.render

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Factory Media3 calls to build the shader program, for both ExoPlayer preview
 * and Transformer export. Both paths read the same shader through the same
 * [lookSource] contract, which is how preview and export are structurally
 * prevented from diverging.
 */
@UnstableApi
class FilmshiftEffect(
    private val lookSource: LookSource,
    private val frameDurationUs: Long
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        FilmshiftShaderProgram(context, useHdr, lookSource, frameDurationUs)

    /** Never a no-op: bypass and grain are runtime state, not construction state. */
    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}
