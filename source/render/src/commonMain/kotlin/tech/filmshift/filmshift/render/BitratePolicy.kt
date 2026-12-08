package tech.filmshift.filmshift.render

import tech.filmshift.filmshift.model.VideoCodec
import kotlin.math.roundToInt

/**
 * project.md §9. Grain is the enemy of compression: encoded too low it smears
 * into blocky mush and the user blames the app. These floors are enforced, not
 * suggested — a user override below the floor is raised to it.
 */
object BitratePolicy {

    private const val HD_PIXELS = 1920.0 * 1080.0
    private const val REFERENCE_FPS = 24.0

    private const val HD_GRAIN_OFF = 20_000_000.0
    private const val HD_GRAIN_ON = 45_000_000.0
    private const val UHD_GRAIN_ON = 100_000_000.0

    /** H.264 retains grain worse; give it headroom rather than a nicer warning. */
    private const val H264_MULTIPLIER = 1.35

    fun bitrateFor(
        width: Int,
        height: Int,
        frameRate: Int,
        grainOn: Boolean,
        codec: VideoCodec,
        override: Int?
    ): Int {
        val floor = floorFor(width, height, frameRate, grainOn, codec)
        return if (override != null && override > floor) override else floor
    }

    fun floorFor(
        width: Int,
        height: Int,
        frameRate: Int,
        grainOn: Boolean,
        codec: VideoCodec
    ): Int {
        val pixels = (width.toDouble() * height.toDouble()).coerceAtLeast(1.0)
        val scale = pixels / HD_PIXELS

        // Anchored on the three published rows, interpolated by pixel count.
        val base = when {
            !grainOn -> HD_GRAIN_OFF * scale
            scale <= 1.0 -> HD_GRAIN_ON * scale
            // 1080p -> 4K is 4x the pixels but only ~2.2x the bits at the published rows.
            else -> HD_GRAIN_ON + (UHD_GRAIN_ON - HD_GRAIN_ON) * ((scale - 1.0) / 3.0)
        }

        val fpsScaled = base * (frameRate.coerceAtLeast(1) / REFERENCE_FPS).coerceAtLeast(1.0)
        val codecScaled = if (codec == VideoCodec.H264) fpsScaled * H264_MULTIPLIER else fpsScaled
        // A degenerate size must still produce a usable encoder setting.
        return codecScaled.roundToInt().coerceAtLeast(1_000_000)
    }

    /** One line for the export sheet. Users accept big files when they know why. */
    fun floorLabel(
        width: Int,
        height: Int,
        frameRate: Int,
        grainOn: Boolean,
        codec: VideoCodec
    ): String {
        val mbps = floorFor(width, height, frameRate, grainOn, codec) / 1_000_000
        return if (grainOn) {
            "Grain is on, so export is locked to at least $mbps Mbps. Lower bitrates " +
                "smear grain into blocks."
        } else {
            "Exporting at $mbps Mbps."
        }
    }
}
