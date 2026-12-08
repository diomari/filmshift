package tech.filmshift.filmshift.render

import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.LookSettings
import java.util.concurrent.atomic.AtomicReference

/**
 * What the shader asks, once per frame, for the parameters to draw with.
 *
 * Export answers with one clip's [LookState]. Preview answers with
 * [TimelineLookSource], because ExoPlayer applies a single effect chain to the
 * whole playlist and the frames of every clip flow through it.
 */
fun interface LookSource {
    fun frameAt(presentationTimeUs: Long): LookFrame
}

/**
 * Routes the shared preview chain to the current clip's parameters.
 *
 * ### Why this is not routed by the frame's timestamp
 *
 * It was, briefly, and the timestamps cannot carry it. Measured on a Pixel 8:
 * playing straight through a two-clip project, the effect chain sees
 * project-continuous times — clip one 0…866 ms, then clip two 1000…1966 ms.
 * **After a seek into another clip it sees that clip's own source times
 * instead.** Seeking to 6.1 s of a project whose second clip starts at 4.959 s
 * and is trimmed from source zero delivered `ts = 1375000`.
 *
 * Two coordinate systems, no way to tell them apart from inside the shader:
 * 1.375 s is a perfectly ordinary project time that belongs to clip one, so
 * every frame of clip two was drawn with clip one's grade until playback
 * happened to restart. Selecting a clip and finding it wearing the previous
 * clip's LUT is exactly what that looks like.
 *
 * So the current clip is set by the main thread, which knows unambiguously
 * which item the player is on. The cost is at automatic transitions during
 * playback: `onMediaItemTransition` arrives a message loop after the pipeline
 * has already processed the first frames of the next clip, so a few frames at
 * a cut carry the outgoing clip's grade. That window is bounded and only
 * visible while playing; being wrong about a clip until it is next played is
 * not.
 */
class TimelineLookSource : LookSource {

    private val routes = AtomicReference<List<LookState>>(emptyList())

    /**
     * Index into [routes] of the clip the player is on. Written by the main
     * thread, read by the GL thread once per frame.
     */
    @Volatile
    private var currentIndex = 0

    /**
     * Preview-wide, not per clip: bypass is the tap-and-hold gesture. Holding it
     * across a cut must keep showing the source on both sides.
     */
    @Volatile
    private var bypass = false

    /** Preview-wide, not per clip: the split-compare toggle, same shape as [bypass]. */
    @Volatile
    private var splitMode = SplitMode.NONE

    /** Rebuilt whenever the clip list or its order changes. */
    fun setClips(clips: List<Clip>, stateFor: (ClipId) -> LookState?) {
        routes.set(clips.mapNotNull { stateFor(it.id) })
        currentIndex = currentIndex.coerceIn(0, (routes.get().size - 1).coerceAtLeast(0))
    }

    /** Points the chain at the clip the player is now on. */
    fun setCurrentClip(index: Int) { currentIndex = index }

    fun setBypass(bypass: Boolean) { this.bypass = bypass }

    fun setSplitMode(mode: SplitMode) { this.splitMode = mode }

    override fun frameAt(presentationTimeUs: Long): LookFrame {
        val current = routes.get()
        val state = current.getOrNull(currentIndex)
            ?: current.firstOrNull()
            ?: return LookFrame(LookSettings(), null, bypass, splitMode)

        val frame = state.snapshot()
        // Copied only while a hold/split is active; the common path allocates
        // nothing per frame.
        return if (bypass == frame.bypass && splitMode == frame.splitMode) frame
        else frame.copy(bypass = bypass, splitMode = splitMode)
    }

    /** Test hook: the parameters the chain is drawing with right now. */
    fun current(): LookFrame = frameAt(0)
}
