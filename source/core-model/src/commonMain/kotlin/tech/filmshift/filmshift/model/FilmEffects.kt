package tech.filmshift.filmshift.model

import kotlinx.serialization.Serializable

/** A warm red-orange, matching real film halation's characteristic bleed color. */
const val FILM_RED_ORANGE: Int = 0xE8623C

/**
 * One instance of the shared glow primitive (tap -> downsample+blur -> composite,
 * see render/GlowStages.kt) — used directly for Bloom and Halation, and twice
 * (with fixed/simplified parameters) inside DiffusionSettings for Mist's glow
 * component.
 */
@Serializable
data class GlowSettings(
    val threshold: Float = 0.8f,   // 0..1, brightness cutoff for what counts as a highlight
    val radius: Float = 0.3f,      // 0..1, maps to downsample level — not a literal pixel radius
    val tint: Int = 0xFFFFFF,      // packed 0xRRGGBB; Bloom defaults neutral, Halation warm
    val opacity: Float = 0f        // 0 = off
) {
    val isOn: Boolean get() = opacity > 0f
}

/** Overall softening — blurs the whole frame with no threshold, blended back at [strength]. */
@Serializable
data class DetailSettings(
    val strength: Float = 0f       // 0..1
) {
    val isOn: Boolean get() = strength > 0f
}

/**
 * The classic diffusion-filter look: whole-image soften + highlight glow +
 * black lift, combined. [blur] and [glow] are each 0..1 "how much of this
 * component" knobs scaled by the overall [opacity] — see render/GlowStages.kt
 * for how they map onto the shared glow primitive.
 */
@Serializable
data class DiffusionSettings(
    val blur: Float = 0f,          // whole-image softening component
    val glow: Float = 0f,          // highlight glow component
    val blackLift: Float = 0f,     // 0..1, raises the shadow floor — cheap, no new GL pass
    val opacity: Float = 0f        // overall effect strength
) {
    val isOn: Boolean get() = opacity > 0f
}

@Serializable
data class FilmEffectsSettings(
    val detail: DetailSettings = DetailSettings(),
    val bloom: GlowSettings = GlowSettings(opacity = 0f),
    val diffusion: DiffusionSettings = DiffusionSettings(),
    val halation: GlowSettings = GlowSettings(opacity = 0f, tint = FILM_RED_ORANGE)
) {
    /** True if any of the four effects would add a GL pass to the chain — see
     * the plan's Global Constraints on why toggling this requires a rebuild. */
    val anyOn: Boolean get() = detail.isOn || bloom.isOn || diffusion.isOn || halation.isOn
}
