package tech.filmshift.filmshift.model

import kotlinx.serialization.Serializable

enum class InputTransfer {
    UNKNOWN, REC709, SLOG3, HLG, CLOG3, VLOG;

    /** True for curves that look flat and need a conversion LUT. */
    val isLog: Boolean get() = this == SLOG3 || this == CLOG3 || this == VLOG || this == HLG
}

@Serializable
data class GrainSettings(
    val intensity: Float = 0f,        // 0..1, 0 = off
    val size: Float = 1f,             // 1.0 = fine 35mm, 3.0 = coarse 16mm
    val roughness: Float = 0.5f,      // 0..1, clumping irregularity
    val shadowWeight: Float = 0.6f,   // how much grain survives into shadows
    val highlightWeight: Float = 0.3f,
    val enabled: Boolean = true       // bypass without discarding tuned values
) {
    val isOn: Boolean get() = enabled && intensity > 0f

    companion object {
        val OFF = GrainSettings(0f, 1f, 0.5f, enabled = false)
        val DEFAULT_ON = GrainSettings(0.35f, 1.2f, 0.5f)
    }
}

/**
 * The flat, pre-LUT adjustments.
 *
 * [contrast] and [saturation] are no longer editable: the Color panel's tone
 * curve and vibrance replace them with the filmic equivalents from
 * `tools/lutgen`. They stay in the model, and stay applied by the shader, so a
 * project saved before the Color panel existed still renders the way its author
 * left it.
 */
@Serializable
data class Adjustments(
    val exposure: Float = 0f,     // stops, -2..+2
    val contrast: Float = 0f,     // -1..+1, legacy — see GradeSettings.tone
    val saturation: Float = 0f    // -1..+1, legacy — see GradeSettings.vibrance
) {
    val isNeutral: Boolean get() = exposure == 0f && contrast == 0f && saturation == 0f

    companion object { val NEUTRAL = Adjustments() }
}

@Serializable
data class LookSettings(
    val lutId: LutId? = null,
    val lutIntensity: Float = 1f,     // 0..1
    val inputTransfer: InputTransfer = InputTransfer.UNKNOWN,
    val grain: GrainSettings = GrainSettings.DEFAULT_ON,
    val adjustments: Adjustments = Adjustments.NEUTRAL,
    val grade: GradeSettings = GradeSettings.NONE,
    val effects: FilmEffectsSettings = FilmEffectsSettings(),
    /** Whole-look bypass. Settings stay intact so the look can be re-enabled instantly. */
    val enabled: Boolean = true,
    /** [SavedLook.id] this look was last applied from, so later edits can still show their lineage. */
    val appliedPresetId: String? = null
)
