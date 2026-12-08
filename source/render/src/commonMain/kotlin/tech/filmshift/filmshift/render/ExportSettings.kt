package tech.filmshift.filmshift.render

import tech.filmshift.filmshift.model.VideoCodec

data class ExportSettings(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val codec: VideoCodec,
    /** Raised to the BitratePolicy floor if it sits below it. */
    val bitrateOverride: Int? = null,
    val fileName: String
)

sealed interface ExportProgress {
    data object Preparing : ExportProgress
    data class Running(val fraction: Float) : ExportProgress
    /**
     * [uri] is the MediaStore entry the file was published to.
     *
     * [bitrate], [width] and [height] are what the encoder ACTUALLY produced,
     * which is not always what was asked for: Media3's encoder factory falls
     * back on devices that cannot meet the request. [requestedBitrate] is the
     * §9 floor that was asked for, so the UI can tell the user when the device
     * came up short instead of silently handing them a worse file.
     */
    data class Done(
        val uri: String,
        val bytes: Long,
        val bitrate: Int,
        val width: Int = 0,
        val height: Int = 0,
        val requestedBitrate: Int = bitrate
    ) : ExportProgress {
        val fellShortOfFloor: Boolean get() = bitrate > 0 && bitrate < requestedBitrate * 0.9
    }
    data class Failed(val message: String, val cause: Throwable?) : ExportProgress
}
