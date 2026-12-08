package tech.filmshift.filmshift.render

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tech.filmshift.filmshift.model.AudioSettings
import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.normalizeRotation
import tech.filmshift.filmshift.model.startOfUs
import tech.filmshift.filmshift.model.totalDurationUs

/**
 * Live preview over ExoPlayer.
 *
 * One playlist item per clip, with the clip's trim expressed as ExoPlayer
 * clipping — so splice and trim are free and instant, exactly as they are in
 * export. Effects come from EffectsBuilder, the same function the export path
 * uses, so what the user sees is what they get.
 *
 * All methods must be called on the main thread.
 */
@UnstableApi
class ExoPreviewController(
    context: Context,
    private val engine: Media3RenderEngine,
    initialProject: Project,
    /**
     * Where the preview reads each clip from. Defaults to the original file;
     * the app supplies one that prefers a generated proxy where there is one.
     * Export has no equivalent and always reads originals.
     */
    private val sourceResolver: PreviewSourceResolver = PreviewSourceResolver.Original
) : PreviewController {

    /**
     * ⚠️ KNOWN GAP (R1): this is a plain player, so preview runs at Media3's
     * DEFAULT SDR working colour space while export runs WORKING_COLOR_SPACE_ORIGINAL.
     *
     * FrameProcessorFactory.previewRenderersFactory exists to close that gap and
     * every API in it is verified present in 1.8.0 — but a player built on it
     * never leaves STATE_BUFFERING on device, so the preview showed nothing at
     * all. A preview that is colour-correct and blank is worth less than one that
     * works, so this ships while the graph wiring is finished.
     *
     * See docs/golden-frames.md. The guard is `playbackActuallyAdvances` plus the
     * preview-vs-export parity assertion that is still to be written.
     */
    /**
     * `setDetachSurfaceTimeoutMs` capped well below Media3's ~2s default.
     *
     * Measured 2026-09-10 on a Pixel 8: leaving the editor threw
     * `ExoTimeoutException: Detaching surface timed out` then `Player release
     * timed out` from [release], immediately followed by a 159-frame
     * (~2.6s) main-thread freeze — `release()` runs on the same Compose
     * disposal pass that tears down `PreviewSurface`'s `PlayerView`, and that
     * teardown is itself synchronous on the main thread, so whatever this
     * waits for cannot be produced any faster by waiting longer. A short
     * ceiling bounds the worst case; [release] also detaches the surface
     * explicitly first so the common case never reaches this timeout at all.
     */
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setDetachSurfaceTimeoutMs(200)
        .build()

    private val handler = Handler(Looper.getMainLooper())

    /** One LookState per clip, addressed by ClipId — the uniform write targets. */
    private val lookStates = LinkedHashMap<ClipId, LookState>()

    /**
     * ExoPlayer applies ONE effect chain across the whole playlist, so this is
     * what the shader asks for parameters, once per frame.
     *
     * It used to be a LookState aliasing the first clip's, which meant every
     * transition wrote that clip's parameters over clip one's stored look.
     * Owning the routing separately is what makes "the chain the shader reads"
     * and "what this clip is graded to" two different things.
     *
     * Declared above the init block deliberately: construction calls
     * setProject, which touches this.
     */
    private val lookSource = TimelineLookSource()
    private val canvasSource = TimelineCanvasSource()

    /**
     * The glow chain currently in the player, and the clip it was built from.
     *
     * Unlike LookState there is only ever ONE of these, because glow effects are
     * chain STRUCTURE rather than uniforms and ExoPlayer applies one chain to the
     * whole playlist — see the limitation note in setProject.
     */
    private var glowChain: GlowChain = GlowChain.EMPTY
    private var glowChainClipId: ClipId? = null

    private var clips: List<Clip> = emptyList()

    /**
     * Everything the GL effect chain's *shape* depends on.
     *
     * The chain is rebuilt only when one of these changes. Grades, LUTs and
     * grain are deliberately absent: they are uniforms routed per frame
     * through [lookSource], so changing them must not cost a rebuild.
     *
     * Rotation appears as "does any clip have one" rather than per clip,
     * because that is exactly what `CanvasEffects.preview` branches on — the
     * individual angles are routed per frame through [canvasSource].
     */
    private data class EffectsKey(
        val firstClipId: ClipId?,
        val firstFrameRate: Float,
        val firstEffects: tech.filmshift.filmshift.model.FilmEffectsSettings?,
        val outputSpec: tech.filmshift.filmshift.model.OutputSpec,
        val anyRotation: Boolean,
        val isEmpty: Boolean
    ) {
        companion object {
            fun of(project: Project): EffectsKey {
                val first = project.clips.firstOrNull()
                return EffectsKey(
                    firstClipId = first?.id,
                    firstFrameRate = first?.frameRate ?: 0f,
                    firstEffects = first?.let {
                        if (it.look.enabled) it.look.effects
                        else tech.filmshift.filmshift.model.FilmEffectsSettings()
                    },
                    outputSpec = project.outputSpec,
                    anyRotation = project.clips.any { normalizeRotation(it.rotationDegrees) != 0 },
                    isEmpty = project.clips.isEmpty()
                )
            }
        }
    }

    private var lastEffectsKey: EffectsKey? = null

    /** Test hook: counts how often the effect chain was rebuilt. */
    @Volatile var effectRebuildCount: Int = 0
        private set

    /** Test hook: counts how often the whole playlist was re-prepared. */
    @Volatile var playlistRebuildCount: Int = 0
        private set

    private val _position = MutableStateFlow(0L)
    override val position: StateFlow<Long> = _position.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _durationUs = MutableStateFlow(0L)
    override val durationUs: StateFlow<Long> = _durationUs.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val ticker = object : Runnable {
        override fun run() {
            _position.value = projectPositionUs()
            handler.postDelayed(this, 33)
        }
    }

    init {
        // Registered ONCE. Adding listeners inside setProject would leak one per
        // timeline edit, and every stale listener would keep firing.
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                _isPlaying.value = playing
                // No legitimate clip-to-clip transition happens while paused —
                // see TimelineCanvasSource's isPlaying doc.
                canvasSource.setPlaying(playing)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                android.util.Log.e("FilmshiftPreview", "player error: ${error.errorCodeName}", error)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                lookSource.setCurrentClip(player.currentMediaItemIndex)
                // The GL stream boundary normally routes this before the first
                // incoming frame. The callback is a fallback for devices that
                // do not signal a boundary between playlist items.
                canvasSource.setCurrentClip(
                    player.currentMediaItemIndex,
                    explicitDiscontinuity = false
                )
                applyAudioFor(player.currentMediaItemIndex)
                // A paused player renders nothing, so without this the swap is
                // invisible: stepping from clip to clip in the timeline left the
                // previous clip's grade on screen until the next slider touch.
                scheduleRefresh()
            }
        })
        setProject(initialProject)
        handler.post(ticker)
    }

    /** Test hook: the per-clip state a look edit is written into. */
    fun lookStateFor(clipId: ClipId): LookState? = lookStates[clipId]

    /** Test hook: the live glow parameters the composite stages read per frame. */
    fun glowParamsHandles(): List<GlowParamsHandle> = glowChain.handles

    /** Test hook: the parameters the shaders are drawing with right now. */
    fun activeLook(): LookFrame = lookSource.current()
    fun activeCanvas(): CanvasFrame = canvasSource.current()

    /**
     * Frames the video pipeline actually rendered and dropped, for the §11
     * preview target (30 fps, 24 fps floor).
     *
     * This exists because neither method the plan suggested can measure it:
     * `dumpsys gfxinfo` reports the HWUI/Compose thread, not the video surface,
     * and `dumpsys SurfaceFlinger --latency` returns no frame rows for the
     * BLAST layers on Android 16. ExoPlayer's own counters are the ground
     * truth, and they work on every device.
     */
    data class FrameStats(val rendered: Int, val dropped: Int) {
        fun fpsOver(elapsedMs: Long): Double =
            if (elapsedMs <= 0) 0.0 else rendered * 1000.0 / elapsedMs
    }

    fun frameStats(): FrameStats = player.videoDecoderCounters.let {
        if (it == null) FrameStats(0, 0)
        else FrameStats(it.renderedOutputBufferCount, it.droppedBufferCount)
    }

    private fun mediaItemFor(clip: Clip): MediaItem = MediaItem.Builder()
        .setUri(Uri.parse(sourceResolver.resolve(clip).uri))
        .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.trim.startUs / 1000)
                .setEndPositionMs(clip.trim.endUs / 1000)
                .build()
        )
        .build()

    /**
     * Identity over what the preview will actually decode.
     *
     * A clip whose proxy has just finished generating resolves to a different
     * file than it did a moment ago, and that must read as "replace this one
     * item" rather than as no change at all.
     */
    private fun previewIdentity(clip: Clip): ItemIdentity =
        Triple(sourceResolver.resolve(clip).uri, clip.trim.startUs, clip.trim.endUs)

    /**
     * What the player is currently decoding, per clip.
     *
     * Recorded rather than re-derived, because the resolver's answer changes
     * underneath us: a proxy finishing generation changes what a clip resolves
     * to without changing the clip. Comparing the current resolution against
     * itself would report no change and the proxy would never be picked up.
     */
    private var loadedIdentities: Map<ClipId, ItemIdentity> = emptyMap()

    private fun loadedIdentity(clip: Clip): ItemIdentity =
        loadedIdentities[clip.id] ?: previewIdentity(clip)

    override fun setProject(project: Project) {
        val previous = clips
        val delta = playlistDelta(
            old = previous,
            new = project.clips,
            oldIdentity = ::loadedIdentity,
            newIdentity = ::previewIdentity
        )
        val effectsKey = EffectsKey.of(project)
        val effectsChanged = effectsKey != lastEffectsKey

        clips = project.clips
        // Recorded before any player call, so the next diff compares against
        // what this one is about to load.
        loadedIdentities = clips.associate { it.id to previewIdentity(it) }
        _durationUs.value = clips.totalDurationUs()

        lookStates.clear()
        clips.forEach { clip ->
            lookStates[clip.id] = EffectsBuilder.build(engine, clip).first
        }
        // Routing table first: a frame can arrive as soon as the player is
        // given items, and it must find its clip.
        lookSource.setClips(clips) { lookStates[it] }
        canvasSource.setClips(
            clips,
            // Only a full rebuild abandons the stream the player is on, so only
            // a rebuild produces the spurious boundary this suppresses.
            replacingActiveStream = delta == PlaylistDelta.Rebuild && player.mediaItemCount > 0,
            // The rotation of the file being decoded, which for a proxy is not
            // necessarily the clip's own tag — see PreviewSource.
            rotationFor = { sourceResolver.resolve(it).rotationDegrees }
        )

        // Applying the narrowest playlist operation the edit needs.
        //
        // The old code always ran the Rebuild branch, which re-opens every
        // clip's extractor — so trimming one clip in a twenty-clip project
        // paid for twenty. Every branch above it leaves the player's existing
        // sources alone. See docs/editor-scale-performance-plan.md §2.1.
        when (delta) {
            is PlaylistDelta.None -> Unit

            is PlaylistDelta.Move -> player.moveMediaItem(delta.from, delta.to)

            is PlaylistDelta.ReplaceItems ->
                delta.indices.forEach { player.replaceMediaItem(it, mediaItemFor(clips[it])) }

            is PlaylistDelta.Rebuild -> {
                // setMediaItems parks the player on item 0; EditorViewModel
                // seeks back afterwards and that seek re-points both routers.
                lookSource.setCurrentClip(0)
                canvasSource.setCurrentClip(0, explicitDiscontinuity = false)
                rebuildPlaylist()
            }
        }

        if (delta != PlaylistDelta.Rebuild && !effectsChanged) {
            // Nothing structural changed and the chain's shape is the same, so
            // the new grades are already live through the routing tables above.
            lastEffectsKey = effectsKey
            dropRefreshAnchor()
            return
        }

        lastEffectsKey = effectsKey
        applyEffects(project)
    }

    /** The full path: re-open every source. Only for genuinely structural edits. */
    private fun rebuildPlaylist() {
        player.setMediaItems(clips.map(::mediaItemFor))
        applyAudioFor(0)
        player.prepare()
        playlistRebuildCount++
    }

    /**
     * Rebuild the GL effect chain.
     *
     * Separate from the playlist because the two change independently: a
     * rotate or an output-spec change needs a new chain over the same sources,
     * and a reorder needs the same chain over moved sources.
     */
    private fun applyEffects(project: Project) {
        val first = clips.firstOrNull()
        // KNOWN LIMITATION — film effects preview from clip 1 only.
        //
        // Glow effects are chain STRUCTURE (a tap/blur/composite triple per
        // instance), not uniforms, so unlike LUT/grade/grain they cannot be
        // routed per frame through lookSource: one playlist gets one chain.
        // Export builds a chain per clip and so is per-clip correct, which means
        // a multi-clip project whose clips have DIFFERENT film effects previews
        // clip 1's effects throughout and exports each clip's own. This is an
        // accepted limitation of the current design, not an oversight; the
        // practical mitigation is the editor's "apply to all clips" action
        // (EditorViewModel.applyFilmEffectsToAllClips).
        //
        // KNOWN LIMITATION — bypass and split-compare do not reach these stages.
        // uBypass/uSplitMode are resolved inside the grading shader, which runs
        // BEFORE these stages, so the "original" half of a compare gesture is
        // still softened/bloomed by them. Most visible with De-sharpen and Mist,
        // where both halves end up soft. Same root cause: these are separate
        // chain passes, and bypass lives in the single-pass grading shader.
        glowChain = first?.let {
            EffectsBuilder.glowChainFor(
                if (it.look.enabled) it.look.effects else tech.filmshift.filmshift.model.FilmEffectsSettings()
            )
        } ?: GlowChain.EMPTY
        glowChainClipId = first?.id
        // One chain for the playlist; it routes per frame — see lookSource.
        // The clip is passed only for its frame rate, which sets the grain
        // seed's quantisation.
        player.setVideoEffects(
            first?.let { clip ->
                EffectsBuilder.previewEffectsFor(lookSource, clip) +
                    CanvasEffects.preview(project, canvasSource) +
                    glowChain.effects
            } ?: emptyList()
        )
        dropRefreshAnchor()
        effectRebuildCount++
    }

    /**
     * Re-render the current frame after a uniform-only change.
     *
     * A paused player produces no frames, so writing a uniform changes nothing
     * on screen until playback resumes — and grading is done paused. Seeking to
     * the current position resets the renderers and pushes one fresh frame
     * through the effect chain.
     *
     * Debounced because a slider drag calls updateLook at display rate and each
     * seek costs a decode. 40 ms coalesces a drag into ~25 refreshes a second
     * while staying inside the 100 ms budget of project.md §10.3.
     */
    private var refreshAnchorMs = -1L
    private var refreshToggle = false

    private val refresh: Runnable = Runnable {
        if (player.isPlaying || player.mediaItemCount == 0) return@Runnable
        // A seek issued while the player is still buffering (e.g. right after
        // prepare(), or the transient re-buffer most seeks themselves cause)
        // is silently dropped: ExoPlayer resolves it against a decoder that
        // is not ready yet and no frame ever reaches the surface. Retrying
        // once the player is actually READY is what turns that dropped edit
        // into a redraw instead of leaving the previous frame on screen.
        if (player.playbackState != Player.STATE_READY) {
            handler.postDelayed(refresh, 40)
            return@Runnable
        }
        // ExoPlayer skips a seek to the position it is already at, so a plain
        // seekTo(currentPosition) renders nothing at all. Alternating 1 ms
        // either side of a fixed anchor forces a real seek every time without
        // the position creeping forward over a long slider drag.
        if (refreshAnchorMs < 0) refreshAnchorMs = player.currentPosition
        refreshToggle = !refreshToggle
        player.seekTo(
            player.currentMediaItemIndex,
            refreshAnchorMs + if (refreshToggle) 1L else 0L
        )
    }

    private fun scheduleRefresh() {
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, 40)
    }

    /** Any real position change invalidates the refresh anchor. */
    private fun dropRefreshAnchor() {
        refreshAnchorMs = -1L
    }

    override fun updateLook(clipId: ClipId, look: LookSettings) {
        clips = clips.map { if (it.id == clipId) it.copy(look = look) else it }
        val state = lookStates[clipId] ?: return
        val lut = engine.lutFor(look.lutId)
        state.apply(look, lut)
        // Film-effect parameters that are plain uniforms (threshold, tint,
        // opacity) live on the built chain's handles rather than on LookState,
        // since the chain is per-playlist and LookState is per-clip. Radius is
        // not live — see GlowParamsHandle.
        if (clipId == glowChainClipId) {
            glowChain.applyLiveParams(
                if (look.enabled) look.effects else tech.filmshift.filmshift.model.FilmEffectsSettings()
            )
        }
        // If this clip is the one on screen, push the same values into the live
        // chain. Deliberately NO setVideoEffects call. project.md §5.3.
        if (clips.getOrNull(player.currentMediaItemIndex)?.id == clipId) {
            // The state above IS what the shader reads for this clip's frames;
            // all that is left is to make the paused player draw one.
            scheduleRefresh()
        }
    }

    override fun updateAudio(clipId: ClipId, audio: AudioSettings) {
        clips = clips.map { if (it.id == clipId) it.copy(audio = audio) else it }
        if (clips.getOrNull(player.currentMediaItemIndex)?.id == clipId) {
            applyAudioFor(player.currentMediaItemIndex)
        }
    }

    private fun applyAudioFor(index: Int) {
        val clip = clips.getOrNull(index)
        player.volume = if (clip == null || clip.hasAudio == false || !clip.audio.enabled) 0f
        else clip.audio.volume.coerceIn(0f, 1f)
    }

    override fun setBypass(bypass: Boolean) {
        // Bypass is a property of the gesture rather than of a clip, so it
        // lives on the router and applies to whichever clip's frames arrive
        // while the hold lasts.
        lookSource.setBypass(bypass)
        scheduleRefresh()
    }

    override fun setSplitMode(mode: SplitMode) {
        // Same shape as setBypass: a preview-wide gesture, not a clip
        // property, so it lives on the router.
        lookSource.setSplitMode(mode)
        scheduleRefresh()
    }

    override fun seek(positionUs: Long) {
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        seekInternal(positionUs)
    }

    override fun seekExact(positionUs: Long) {
        player.setSeekParameters(SeekParameters.EXACT)
        seekInternal(positionUs)
    }

    private fun seekInternal(positionUs: Long) {
        dropRefreshAnchor()
        val head = clips.locateOrNull(positionUs) ?: return
        // Before the seek, not after: the seek renders a frame immediately and
        // onMediaItemTransition arrives a message loop later, so a swap made in
        // the callback lands one frame too late — which the user sees as the
        // previous clip's grade on the clip they just selected.
        lookSource.setCurrentClip(head.first)
        canvasSource.setCurrentClip(head.first, explicitDiscontinuity = true)
        player.seekTo(head.first, head.second / 1000)
        _position.value = positionUs
    }

    override fun play() { dropRefreshAnchor(); player.play() }
    override fun pause() { player.pause() }

    override fun release() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(refresh)
        // Explicit and ahead of release()'s own implicit detach: PreviewSurface's
        // PlayerView also nulls its player on Compose disposal, but that and this
        // DisposableEffect are siblings under the same removed subtree, and
        // nothing guarantees the PlayerView's teardown runs first. Detaching here
        // makes it unconditional instead of relying on that ordering.
        runCatching { player.clearVideoSurface() }
        player.release()
    }

    private fun projectPositionUs(): Long {
        val index = player.currentMediaItemIndex
        if (index !in clips.indices) return 0
        // Clamped because the player's playlist and [clips] are updated from
        // two places and can disagree for a frame after an edit. Seen on a slow
        // device: the transport read 00:19.7 / 00:16.3, and the timeline drew
        // its playhead past the end of the strip.
        return (clips.startOfUs(index) + player.currentPosition * 1000)
            .coerceIn(0, clips.totalDurationUs())
    }

    /** (playlistIndex, offsetInClipUs) for a project-time position. */
    private fun List<Clip>.locateOrNull(positionUs: Long): Pair<Int, Long>? {
        var acc = 0L
        forEachIndexed { i, clip ->
            val d = clip.trim.durationUs
            if (positionUs < acc + d) return i to (positionUs - acc)
            acc += d
        }
        return if (isEmpty()) null else lastIndex to last().trim.durationUs
    }
}
