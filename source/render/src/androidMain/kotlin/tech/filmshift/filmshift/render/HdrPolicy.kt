package tech.filmshift.filmshift.render

import android.content.Context

/**
 * project.md §7.4. Device support for 10-bit GL processing is uneven, so probe
 * and degrade loudly rather than producing a silently wrong image.
 */
data class HdrDecision(val toneMapToSdr: Boolean, val warning: String?)

object HdrPolicy {

    fun decide(info: VideoInfo, caps: EngineCapabilities): HdrDecision = when {
        !info.isHdr -> HdrDecision(false, null)
        caps.supportsHdrEditing -> HdrDecision(false, null)
        else -> HdrDecision(
            toneMapToSdr = true,
            warning = "This clip is 10-bit HDR, but this device can't process it at full " +
                "precision. Filmshift reduced its dynamic range to SDR before grading."
        )
    }

    /**
     * The single decision both the preview and the export ask for.
     *
     * Calling [decide] separately in two places is how tone-mapping becomes a
     * new instance of R1 — a preview graded in SDR against an export kept in
     * HDR diverges exactly where the user can least judge it. One clip needing
     * a tone-map tone-maps the whole timeline, because a composition has one
     * HDR mode.
     */
    fun toneMapNeeded(context: Context, sourceUris: List<String>, caps: EngineCapabilities) =
        sourceUris.any { uri ->
            decide(VideoProbe.probe(context, uri), caps).toneMapToSdr
        }

    /** The first warning worth showing the user, or null. */
    fun warningFor(context: Context, sourceUris: List<String>, caps: EngineCapabilities) =
        sourceUris.firstNotNullOfOrNull { uri ->
            decide(VideoProbe.probe(context, uri), caps).warning
        }
}
