package tech.filmshift.filmshift.render

import tech.filmshift.filmshift.lut.CubeLut
import tech.filmshift.filmshift.model.LookSettings
import java.util.concurrent.atomic.AtomicReference

/**
 * Immutable snapshot the GL thread reads once per frame.
 * [lut] is null when no LUT is assigned or it has not been resolved yet.
 */
data class LookFrame(
    val settings: LookSettings,
    val lut: CubeLut?,
    val bypass: Boolean,
    val splitMode: SplitMode = SplitMode.NONE,
    /** Clip's own quarter-turn rotation, normalized 0/90/180/270 — set once at construction, never mutated. */
    val rotationDegrees: Int = 0
)

/**
 * The seam that makes project.md §5.3's "updateLook must be cheap" true.
 *
 * The UI thread writes a new LookFrame; the GL thread reads it in drawFrame and
 * pushes uniforms. No effect list is rebuilt, no shader is recompiled, and
 * ExoPlayer.setVideoEffects is never called again. The LUT texture is only
 * re-uploaded when the CubeLut identity actually changes.
 */
class LookState(
    initial: LookSettings = LookSettings(),
    rotationDegrees: Int = 0
) : LookSource {

    /**
     * One clip, one state: the timestamp is irrelevant. Preview routes by
     * timestamp instead — see [TimelineLookSource].
     */
    override fun frameAt(presentationTimeUs: Long): LookFrame = snapshot()


    private val ref = AtomicReference(
        LookFrame(initial, null, bypass = false, rotationDegrees = rotationDegrees)
    )

    fun snapshot(): LookFrame = ref.get()

    fun set(settings: LookSettings) {
        while (true) {
            val old = ref.get()
            if (ref.compareAndSet(old, old.copy(settings = settings))) return
        }
    }

    fun setLut(lut: CubeLut?) {
        while (true) {
            val old = ref.get()
            if (ref.compareAndSet(old, old.copy(lut = lut))) return
        }
    }

    fun setBypass(bypass: Boolean) {
        while (true) {
            val old = ref.get()
            if (ref.compareAndSet(old, old.copy(bypass = bypass))) return
        }
    }

    /**
     * Writes settings and LUT together, in one compare-and-set.
     *
     * [set] followed by [setLut] is two publications, and the GL thread reads
     * between them: at a clip boundary that renders one frame of the next
     * clip's grade through the previous clip's LUT — a visible flash of a
     * colour neither clip has. Anywhere both change at once, this is the
     * method to use.
     */
    fun apply(settings: LookSettings, lut: CubeLut?) {
        while (true) {
            val old = ref.get()
            if (ref.compareAndSet(old, old.copy(settings = settings, lut = lut))) return
        }
    }

    /**
     * Takes [other]'s look, keeping this state's own [bypass].
     *
     * Bypass is a preview-wide gesture (tap and hold), not a property of a
     * clip, so copying a clip's parameters must not cancel a hold in progress.
     */
    fun copyLookFrom(other: LookState) {
        val source = other.snapshot()
        apply(source.settings, source.lut)
    }
}
