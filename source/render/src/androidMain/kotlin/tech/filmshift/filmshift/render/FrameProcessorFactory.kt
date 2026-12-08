package tech.filmshift.filmshift.render

import android.content.Context
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultVideoFrameProcessor
import androidx.media3.effect.SingleInputVideoGraph
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.PlaybackVideoGraphWrapper
import androidx.media3.exoplayer.video.VideoFrameReleaseControl
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * project.md §7.1, the highest-risk configuration in the project.
 *
 * A .cube LUT is authored against display-referred Rec.709 values. If the frame
 * processor linearises before our shader runs, every LUT lookup is wrong — and
 * wrong in a way that looks plausible, which is worse. WORKING_COLOR_SPACE_ORIGINAL
 * keeps values in the source's own (non-linearised) space.
 *
 * This is the ONLY place this is configured. Both the preview and the export path
 * call it, so they cannot be configured differently. Task 9's golden-frame suite
 * asserts the result rather than trusting this comment.
 */
@UnstableApi
object FrameProcessorFactory {

    fun create(): DefaultVideoFrameProcessor.Factory =
        DefaultVideoFrameProcessor.Factory.Builder()
            .setSdrWorkingColorSpace(DefaultVideoFrameProcessor.WORKING_COLOR_SPACE_ORIGINAL)
            .build()

    /**
     * The colour space preview actually gets today: `ExoPlayer.Builder(context).build()`
     * (see [ExoPreviewController]) never calls [create], so playback runs on Media3's
     * reflectively-constructed default factory, i.e. WORKING_COLOR_SPACE_DEFAULT.
     *
     * Exists only so PreviewExportParityTest can measure whether that divergence from
     * [create]'s WORKING_COLOR_SPACE_ORIGINAL actually changes pixel output for this
     * app's effect chain — it must not be wired into the real export path.
     */
    fun createDefault(): DefaultVideoFrameProcessor.Factory =
        DefaultVideoFrameProcessor.Factory.Builder()
            .setSdrWorkingColorSpace(DefaultVideoFrameProcessor.WORKING_COLOR_SPACE_DEFAULT)
            .build()

    /**
     * The preview half of the same decision.
     *
     * VERIFIED 2026-08-03 against Media3 1.8.0 (docs/media3-api-notes.md):
     * ExoPlayer.Builder has NO setVideoFrameProcessorFactory. Playback builds its
     * own graph inside PlaybackVideoGraphWrapper using a reflectively-created
     * default factory — i.e. the DEFAULT working colour space, not ours. Left
     * alone, preview and export would use different colour spaces, which is
     * exactly risk R1.
     *
     * So the frame processor factory is threaded into playback by hand:
     *   DefaultVideoFrameProcessor.Factory
     *     -> SingleInputVideoGraph.Factory
     *     -> PlaybackVideoGraphWrapper -> VideoSink
     *     -> MediaCodecVideoRenderer -> RenderersFactory -> ExoPlayer.Builder
     */
    fun previewRenderersFactory(context: Context): RenderersFactory {
        val releaseControl = VideoFrameReleaseControl(
            context,
            PassThroughFrameTiming,
            /* allowedJoiningTimeMs= */ 0L
        )
        val wrapper = PlaybackVideoGraphWrapper.Builder(context, releaseControl)
            .setVideoGraphFactory(SingleInputVideoGraph.Factory(create()))
            .build()

        return object : DefaultRenderersFactory(context) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                out.add(
                    MediaCodecVideoRenderer.Builder(context)
                        .setMediaCodecSelector(mediaCodecSelector)
                        .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                        .setEnableDecoderFallback(enableDecoderFallback)
                        .setEventHandler(eventHandler)
                        .setEventListener(eventListener)
                        .setVideoSink(wrapper.getSink(0))
                        .build()
                )
            }
        }
    }

    /**
     * VERIFIED 2026-08-03: the plan assumed `FrameTimingEvaluator.DEFAULT`, which
     * does NOT exist in Media3 1.8.0 — the interface declares only the three
     * methods below. This is the documented fallback: render every frame, drop
     * nothing. An editor preview should show the user each frame it was given
     * rather than silently skip under load, which would misrepresent the export.
     */
    private object PassThroughFrameTiming : VideoFrameReleaseControl.FrameTimingEvaluator {
        override fun shouldForceReleaseFrame(earlyUs: Long, elapsedSinceLastReleaseUs: Long) = false
        override fun shouldDropFrame(earlyUs: Long, elapsedRealtimeUs: Long, isLast: Boolean) = false
        override fun shouldIgnoreFrame(
            earlyUs: Long,
            positionUs: Long,
            elapsedRealtimeUs: Long,
            isLast: Boolean,
            treatDroppedBuffersAsSkipped: Boolean
        ) = false
    }
}
