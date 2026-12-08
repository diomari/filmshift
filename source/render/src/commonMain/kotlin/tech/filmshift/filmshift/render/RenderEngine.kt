package tech.filmshift.filmshift.render

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import tech.filmshift.filmshift.lut.CubeLut
import tech.filmshift.filmshift.model.AudioSettings
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.LutId
import tech.filmshift.filmshift.model.Project

/** Opaque reference to a LUT the engine has accepted. */
data class LutHandle(val id: LutId)

interface RenderEngine {
    /** Attach a live preview, with the same effects the export will use. */
    fun createPreview(project: Project): PreviewController

    /** Render the project to a file. Progress via Flow; collect to run. */
    fun export(project: Project, settings: ExportSettings): Flow<ExportProgress>

    /** Register a parsed LUT with the engine. Cheap; GL upload is deferred. */
    fun uploadLut(id: LutId, lut: CubeLut): LutHandle

    fun releaseLut(handle: LutHandle)

    /** Engine capability probe — 10-bit support, max texture size, HDR handling. */
    fun capabilities(): EngineCapabilities
}

interface PreviewController {
    val position: StateFlow<Long>
    val isPlaying: StateFlow<Boolean>
    val durationUs: StateFlow<Long>

    /**
     * True while the player is decoding towards a frame it hasn't produced
     * yet — most visibly after [setProject] rebuilds the pipeline or a
     * [seek] lands on an uncached position. Without this, a paused preview
     * keeps showing its last rendered frame during that window with no
     * signal that a fresher one is on the way, which reads as a stale value
     * (e.g. an old rotation) rather than as "still loading."
     */
    val isBuffering: StateFlow<Boolean>

    /** Approximate/keyframe-oriented seek used while a scrub gesture is active. */
    fun seek(positionUs: Long)

    /** Exact terminal seek after a gesture. Implementations may override decoder seek parameters. */
    fun seekExact(positionUs: Long) = seek(positionUs)
    fun play()
    fun pause()

    /**
     * MUST be cheap: uniform mutation only, never a pipeline rebuild.
     * Dragging a grain slider calls this at display rate.
     */
    fun updateLook(clipId: ClipId, look: LookSettings)

    /** Cheap per-clip audio mutation; must not rebuild the video pipeline. */
    fun updateAudio(clipId: ClipId, audio: AudioSettings)

    /** Rebuild required — clip list changed (add/split/delete/reorder/trim). */
    fun setProject(project: Project)

    /** Bypass all effects, for tap-and-hold before/after. Uniform-cheap too. */
    fun setBypass(bypass: Boolean)

    /**
     * Split-screen before/after comparison: NONE renders normally,
     * VERTICAL/HORIZONTAL show the original on one half and the graded
     * result on the other. Uniform-cheap, like [setBypass].
     */
    fun setSplitMode(mode: SplitMode)

    fun release()
}
