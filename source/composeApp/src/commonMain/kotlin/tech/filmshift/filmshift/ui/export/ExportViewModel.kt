package tech.filmshift.filmshift.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tech.filmshift.filmshift.billing.FreeTierLimits
import tech.filmshift.filmshift.model.CanvasAspect
import tech.filmshift.filmshift.model.CanvasSize
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.VideoCodec
import tech.filmshift.filmshift.model.originalCanvasSize
import tech.filmshift.filmshift.model.sizeForShortSide
import tech.filmshift.filmshift.render.BitratePolicy
import tech.filmshift.filmshift.render.ExportProgress
import tech.filmshift.filmshift.render.ExportSettings
import tech.filmshift.filmshift.render.RenderEngine
import kotlin.math.min

data class ExportUiState(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val codec: VideoCodec,
    val bitrateNote: String,
    val running: Boolean = false,
    val progress: Float = 0f,
    val doneUri: String? = null,
    val error: String? = null,
    /** Set when the encoder could not deliver the §9 floor. Never silent. */
    val shortfallNote: String? = null
)

class ExportViewModel(
    private val engine: RenderEngine,
    private val project: Project,
    private val now: () -> Long = { 0L },
    /** pricing-strategy.md §3: free is capped at 1080p H.264. Checked at construction —
     * an export session is short-lived, so a mid-session entitlement change doesn't need
     * to be observed live. */
    val isPro: Boolean = true
) : ViewModel() {

    private val grainOn = project.clips.any { it.look.enabled && it.look.grain.isOn }

    /** Canvas-shaped original quality; never combines unrelated max width/height axes. */
    private val original = project.originalCanvasSize()
    val sourceWidth = original.width
    val sourceHeight = original.height

    val preset1080: Pair<Int, Int> = tier(1080).let { it.width to it.height }
    val preset4k: Pair<Int, Int> = tier(2160).let { it.width to it.height }
    val highTierLabel: String = if (preset4k.first == preset4k.second) "2160p" else "4K"

    /** A device that cannot encode H.265 must not be offered it. */
    val supportsH265 = engine.capabilities().supportsH265Encoding

    private fun exceedsFreeResolution(width: Int, height: Int) =
        !isPro && min(width, height) > FreeTierLimits.MAX_FREE_SHORT_SIDE

    private val _state = MutableStateFlow(
        settingsState(
            width = if (exceedsFreeResolution(sourceWidth, sourceHeight)) preset1080.first else sourceWidth,
            height = if (exceedsFreeResolution(sourceWidth, sourceHeight)) preset1080.second else sourceHeight,
            frameRate = project.outputSpec.frameRate.takeIf { it > 0 }
                ?: project.clips.firstOrNull()?.frameRate?.toInt()?.takeIf { it > 0 }
                ?: 30,
            codec = when {
                !isPro -> VideoCodec.H264
                supportsH265 -> project.outputSpec.codec
                else -> VideoCodec.H264
            }
        )
    )
    val state: StateFlow<ExportUiState> = _state.asStateFlow()

    private var job: Job? = null

    private fun tier(shortSide: Int): CanvasSize {
        val aspect = project.outputSpec.canvasAspect
        if (aspect != CanvasAspect.SOURCE) return aspect.sizeForShortSide(shortSide)
        val source = original
        return when {
            source.width == source.height -> CanvasSize(shortSide, shortSide)
            source.height > source.width -> CanvasSize(shortSide, shortSide * source.height / source.width)
            else -> CanvasSize(shortSide * source.width / source.height, shortSide)
        }.let { CanvasSize(it.width and -2, it.height and -2) }
    }

    private fun settingsState(width: Int, height: Int, frameRate: Int, codec: VideoCodec) =
        ExportUiState(
            width, height, frameRate, codec,
            bitrateNote = BitratePolicy.floorLabel(width, height, frameRate, grainOn, codec)
        )

    fun setResolution(width: Int, height: Int) {
        if (_state.value.running) return
        // Client-side gate only — docs/production-readiness-plan.md B-1 tracks the
        // server-side entitlement check. This still ignores an attempt to bypass the
        // paywalled UI rather than silently exporting above the free tier.
        if (exceedsFreeResolution(width, height)) return
        _state.value = settingsState(width, height, _state.value.frameRate, _state.value.codec)
    }

    fun setCodec(codec: VideoCodec) {
        if (_state.value.running) return
        if (!isPro && codec == VideoCodec.H265) return
        val s = _state.value
        _state.value = settingsState(s.width, s.height, s.frameRate, codec)
    }

    fun start() {
        val s = _state.value
        if (s.running) return
        _state.value = s.copy(running = true, progress = 0f, error = null, doneUri = null)

        job = viewModelScope.launch {
            val settings = ExportSettings(
                width = s.width, height = s.height, frameRate = s.frameRate, codec = s.codec,
                fileName = "${project.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}_${now()}.mp4"
            )
            engine.export(project, settings).collect { p ->
                _state.value = when (p) {
                    is ExportProgress.Preparing -> _state.value.copy(progress = 0f)
                    is ExportProgress.Running -> _state.value.copy(progress = p.fraction)
                    is ExportProgress.Done -> _state.value.copy(
                        running = false,
                        progress = 1f,
                        doneUri = p.uri,
                        shortfallNote = shortfallNote(p)
                    )
                    is ExportProgress.Failed ->
                        _state.value.copy(running = false, error = p.message)
                }
            }
            // A flow that ends without Done or Failed still has to clear the
            // spinner, or the sheet stays stuck on an export that is over.
            if (_state.value.running) _state.value = _state.value.copy(running = false)
        }
    }

    /**
     * §9's floors are enforced on our side, but Media3's encoder factory falls
     * back on devices that cannot meet them. Saying so is the honest thing:
     * grain encoded below the floor smears, and the user needs to know it was
     * the device rather than the app.
     */
    private fun shortfallNote(done: ExportProgress.Done): String? {
        val s = _state.value
        val sizeChanged = done.width > 0 && (done.width != s.width || done.height != s.height)
        val short = done.fellShortOfFloor
        if (!sizeChanged && !short) return null
        return buildString {
            append("This device's encoder couldn't meet the requested settings. ")
            if (sizeChanged) append("Saved at ${done.width}x${done.height}. ")
            if (short) append("Bitrate ${done.bitrate / 1_000_000} Mbps instead of ${done.requestedBitrate / 1_000_000}. ")
            append("Grain may look softer than the preview.")
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = _state.value.copy(running = false)
    }
}
