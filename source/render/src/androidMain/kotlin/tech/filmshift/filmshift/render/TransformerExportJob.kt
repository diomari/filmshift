package tech.filmshift.filmshift.render

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.DefaultGainProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.effect.DefaultVideoFrameProcessor
import androidx.media3.effect.FrameDropEffect
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.VideoCodec
import java.io.File

@UnstableApi
class TransformerExportJob(
    private val context: Context,
    private val engine: Media3RenderEngine
) {

    /**
     * A plain `flow { }` rather than `callbackFlow`.
     *
     * The callbackFlow version hung: Transformer's completion callback fires on
     * the main thread, and a `launch` issued from inside that callback — a child
     * of the producer scope suspended in `awaitClose` — never ran its body, so
     * the channel was never closed and the collector waited forever. Bridging the
     * callback into a CompletableDeferred and keeping every emission on the
     * flow's own coroutine removes that whole class of problem.
     */
    /**
     * [frameProcessorFactory] defaults to the production configuration
     * ([FrameProcessorFactory.create], WORKING_COLOR_SPACE_ORIGINAL) and should not be
     * overridden outside of PreviewExportParityTest, which uses this seam to measure
     * project.md §7.1/R1 rather than duplicating this whole method's Transformer wiring.
     */
    fun run(
        project: Project,
        settings: ExportSettings,
        frameProcessorFactory: DefaultVideoFrameProcessor.Factory = FrameProcessorFactory.create()
    ): Flow<ExportProgress> = flow {
        require(project.clips.isNotEmpty()) { "Nothing to export: the timeline is empty" }
        emit(ExportProgress.Preparing)

        val grainOn = project.clips.any { it.look.enabled && it.look.grain.isOn }
        val bitrate = BitratePolicy.bitrateFor(
            settings.width, settings.height, settings.frameRate,
            grainOn, settings.codec, settings.bitrateOverride
        )

        val tempFile = File(context.cacheDir, "export_${System.currentTimeMillis()}.mp4")
        val outcome = CompletableDeferred<Result<ExportResult>>()

        // Transformer must be built, started, polled and cancelled on a Looper thread.
        val transformer = withContext(Dispatchers.Main) {
            val editedItems = project.clips.map { clip ->
                val (_, look) = EffectsBuilder.build(engine, clip)
                // One shared canvas shader performs the user quarter-turn and
                // scale-to-fit after the look. Preview uses the same pass, so
                // padding, rotation and grain scaling cannot drift.
                // Conforms every clip to the project's chosen export fps: without this
                // the encoder just inherits each source clip's native frame rate, so a
                // 60fps source silently ignores a 24/30fps selection.
                val effects = look + CanvasEffects.export(clip, settings) +
                    EffectsBuilder.glowChainFor(
                        if (clip.look.enabled) clip.look.effects else tech.filmshift.filmshift.model.FilmEffectsSettings()
                    ).effects +
                    FrameDropEffect.createDefaultFrameDropEffect(settings.frameRate.toFloat())
                val item = MediaItem.Builder()
                    .setUri(Uri.parse(clip.sourceUri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trim.startUs / 1000)
                            .setEndPositionMs(clip.trim.endUs / 1000)
                            .build()
                    )
                    .build()

                val gain = if (clip.audio.enabled) clip.audio.volume.coerceIn(0f, 1f) else 0f
                val audioProcessors = if (clip.hasAudio == false) emptyList() else listOf(
                    GainProcessor(DefaultGainProvider.Builder(gain).build())
                )
                EditedMediaItem.Builder(item)
                    .setEffects(Effects(audioProcessors, effects))
                    // Known-silent sources avoid asking Transformer to manufacture
                    // an audio track. Muted clips retain a zero-gain track so their
                    // duration remains continuous within the sequence.
                    .setRemoveAudio(clip.hasAudio == false)
                    .build()
            }

            // §7.4. The same call ExoPreviewController makes, so a timeline
            // that previews tone-mapped also exports tone-mapped.
            val toneMap = HdrPolicy.toneMapNeeded(
                context, project.clips.map { it.sourceUri }, engine.capabilities()
            )

            val composition = Composition.Builder(
                EditedMediaItemSequence.Builder(editedItems).build()
            ).setHdrMode(
                if (toneMap) Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL
                else Composition.HDR_MODE_KEEP_HDR
            ).build()

            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(bitrate).build()
                )
                .setEnableFallback(true)
                .build()

            Transformer.Builder(context)
                // Media3's compatibility path encodes portrait frames through
                // landscape-capable encoders and writes rotation metadata.
                .setPortraitEncodingEnabled(false)
                .setVideoMimeType(
                    if (settings.codec == VideoCodec.H265) MimeTypes.VIDEO_H265
                    else MimeTypes.VIDEO_H264
                )
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .setVideoFrameProcessorFactory(frameProcessorFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) {
                        outcome.complete(Result.success(result))
                    }

                    override fun onError(
                        composition: Composition,
                        result: ExportResult,
                        exception: ExportException
                    ) {
                        outcome.complete(Result.failure(exception))
                    }
                })
                .build()
                .also { it.start(composition, tempFile.absolutePath) }
        }

        try {
            val holder = ProgressHolder()
            while (!outcome.isCompleted) {
                val state = withContext(Dispatchers.Main) { transformer.getProgress(holder) }
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    emit(ExportProgress.Running(holder.progress / 100f))
                }
                delay(200)
            }

            outcome.await()
                .onSuccess { result ->
                    // ExportResult axes may be encoded-landscape for portrait
                    // output. Probe display dimensions before publishing so the
                    // UI compares like with like and never reports a false fallback.
                    val actual = withContext(Dispatchers.IO) {
                        VideoProbe.probe(context, Uri.fromFile(tempFile).toString())
                    }
                    val published = withContext(Dispatchers.IO) {
                        runCatching { MediaStorePublisher.publish(context, tempFile, settings.fileName) }
                    }
                    published
                        .onSuccess { uri ->
                            // The ACTUAL encoded bitrate, not the requested one.
                            // DefaultEncoderFactory has fallback enabled, so a
                            // device whose encoder cannot meet the §9 floor
                            // quietly produces something lower — and a silent
                            // violation of an "enforced" floor is worse than a
                            // loud one. Task 15's sheet reports what came out.
                            emit(
                                ExportProgress.Done(
                                    uri = uri,
                                    bytes = result.fileSizeBytes,
                                    bitrate = result.averageVideoBitrate.takeIf { it > 0 }
                                        ?: bitrate,
                                    width = actual.displayWidth.takeIf { it > 0 } ?: result.width,
                                    height = actual.displayHeight.takeIf { it > 0 } ?: result.height,
                                    requestedBitrate = bitrate
                                )
                            )
                        }
                        .onFailure { e ->
                            emit(
                                ExportProgress.Failed(
                                    "Export finished but could not be saved to your gallery.", e
                                )
                            )
                        }
                }
                .onFailure { e ->
                    tempFile.delete()
                    val message = (e as? ExportException)?.friendlyMessage()
                        ?: "Export failed. ${e.message ?: ""}".trim()
                    emit(ExportProgress.Failed(message, e))
                }
        } finally {
            // Collector cancellation must still stop the encoder and clean up.
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching { transformer.cancel() }
            }
            if (tempFile.exists()) tempFile.delete()
        }
    }
}

/** Turns a codec stack trace into something a user can act on. */
@UnstableApi
private fun ExportException.friendlyMessage(): String = when (errorCode) {
    ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
    ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED ->
        "This device can't encode at the requested settings. Try 1080p, or switch to H.264."
    ExportException.ERROR_CODE_DECODER_INIT_FAILED,
    ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
        "One of your clips uses a format this device can't decode."
    ExportException.ERROR_CODE_IO_FILE_NOT_FOUND ->
        "A source clip is missing. It may have been deleted since you imported it."
    ExportException.ERROR_CODE_IO_NO_PERMISSION ->
        "Filmshift couldn't read one of your clips. Re-import it from the picker."

    // Seen on a device whose EGL rejects the BT.2020 colour space: the HDR
    // tone-mapping pipeline cannot start, the frame processor releases its
    // surface, and the decoder then fails to configure. "Video frame
    // processing error" tells the user nothing they can act on.
    ExportException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ->
        "This device couldn't process one of your clips — this usually means " +
            "10-bit HDR footage on graphics hardware that can't handle it. " +
            "Try exporting without HDR clips."

    ExportException.ERROR_CODE_MUXING_FAILED,
    ExportException.ERROR_CODE_MUXING_TIMEOUT ->
        "Filmshift couldn't write the output file. Check you have free storage and try again."

    else -> "Export failed ($errorCode). ${message ?: ""}".trim()
}
