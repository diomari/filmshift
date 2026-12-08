package tech.filmshift.filmshift.render

import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.FilmEffectsSettings
import tech.filmshift.filmshift.model.normalizeRotation
import kotlin.math.roundToLong

/**
 * The one function that turns a Clip's look into Media3 effects.
 *
 * Both TransformerExportJob and ExoPreviewController call it, which is the
 * structural answer to project.md R1 (preview/export colour divergence): there
 * is no second code path that could drift.
 *
 * Adjustments, LUT and grain all live inside FilmshiftEffect's single shader, in
 * that fixed order — see filmshift_fragment_es3.glsl.
 */
@UnstableApi
object EffectsBuilder {

    fun build(engine: Media3RenderEngine, clip: Clip): Pair<LookState, List<Effect>> {
        val state = LookState(clip.look, rotationDegrees = normalizeRotation(clip.rotationDegrees)).apply {
            setLut(engine.lutFor(clip.look.lutId))
        }
        return state to effectsFor(state, clip)
    }

    /**
     * The effect chain for a clip, reading from a caller-owned [state].
     *
     * The preview needs this because ExoPlayer applies one chain to the whole
     * playlist: it passes a TimelineLookSource that routes each frame to its
     * own clip's parameters. Export still uses [build] and one state per item.
     * Both arrive at the same FilmshiftEffect here, which is what R1 actually
     * requires.
     */
    fun effectsFor(source: LookSource, clip: Clip): List<Effect> {
        val frameDurationUs =
            (1_000_000.0 / clip.frameRate.coerceAtLeast(1f)).roundToLong()
        return listOf(FilmshiftEffect(source, frameDurationUs))
    }

    /**
     * Preview-only chain. Downscale oversized decoder output before the LUT,
     * grade and grain shader so 4K footage does not pay four times the pixels
     * only to be reduced by the later canvas pass. Export intentionally keeps
     * [effectsFor] at source resolution.
     */
    fun previewEffectsFor(source: LookSource, clip: Clip): List<Effect> {
        val grading = effectsFor(source, clip)
        val shortSide = minOf(clip.width, clip.height)
        return if (shortSide > PREVIEW_SHORT_SIDE && clip.width > 0 && clip.height > 0) {
            listOf(Presentation.createForShortSide(PREVIEW_SHORT_SIDE)) + grading
        } else {
            grading
        }
    }

    internal const val PREVIEW_SHORT_SIDE = 1080

    /**
     * Glow-family effects for a clip's current film-effects settings, plus the
     * handles that keep their live parameters writable afterwards. Called AFTER
     * canvas effects at both call sites (ExoPreviewController.setProject,
     * TransformerExportJob): the glow stages soften and bloom the finished,
     * canvas-composited frame, which is the order a real diffusion filter sits
     * in front of the lens.
     */
    fun glowChainFor(effects: FilmEffectsSettings): GlowChain =
        glowSpecsFor(effects).fold(GlowChain.EMPTY) { acc, spec -> acc + glowStages(spec) }
}
