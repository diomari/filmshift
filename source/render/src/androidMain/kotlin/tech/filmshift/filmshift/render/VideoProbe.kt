package tech.filmshift.filmshift.render

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import tech.filmshift.filmshift.model.InputTransfer

data class VideoInfo(
    val durationUs: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val rotationDegrees: Int,
    val isHdr: Boolean,
    val transfer: InputTransfer,
    val hasAudio: Boolean
) {
    /** Width/height after the container rotation is applied. */
    val displayWidth: Int get() = if (rotationDegrees % 180 == 90) height else width
    val displayHeight: Int get() = if (rotationDegrees % 180 == 90) width else height
}

/**
 * Reads what the app needs to know about a source file before it is imported.
 * project.md §7.3: auto-tagging InputTransfer here is what makes the LUT/footage
 * mismatch warning possible without asking the user anything in the common case.
 *
 * Probing is best-effort throughout. An unreadable file yields a zero-valued
 * VideoInfo rather than an exception — the import path turns that into a message,
 * and BitratePolicy already floors degenerate dimensions.
 */
object VideoProbe {

    fun probe(context: Context, uri: String): VideoInfo {
        val parsed = Uri.parse(uri)

        var duration = 0L
        var width = 0
        var height = 0
        var rotation = 0
        var captureFps = 0f
        var hasAudio = false

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, parsed)
            fun meta(key: Int) = retriever.extractMetadata(key)
            duration = (meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
            width = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            captureFps = meta(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
            hasAudio = meta(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (_: Exception) {
            // Missing or corrupt source: fall through with zeroes.
        } finally {
            runCatching { retriever.release() }
        }

        // MediaMetadataRetriever does not expose colour transfer; MediaExtractor does.
        // It also supplies width/height here instead of the retriever's: on at
        // least one Pixel 8 build METADATA_KEY_VIDEO_WIDTH/HEIGHT came back
        // already display-rotated (matching a 0°-rotation clip's dimensions on a
        // 90°-rotation clip too), which made effectiveDisplaySize() swap an
        // already-swapped size and land on a landscape canvas for a portrait
        // source. MediaFormat's KEY_WIDTH/KEY_HEIGHT are the raw encoded
        // dimensions the bitstream declares, unaffected by that inconsistency.
        var transferId = -1
        var extractorFps = 0f
        var sawVideoTrack = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, parsed, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") != true) continue
                sawVideoTrack = true
                if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                    width = format.getInteger(MediaFormat.KEY_WIDTH)
                }
                if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                    height = format.getInteger(MediaFormat.KEY_HEIGHT)
                }
                if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                    transferId = format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                }
                if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    extractorFps = runCatching {
                        format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                    }.getOrElse { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                }
                break
            }
        } catch (_: Exception) {
            // Probing is best-effort; an unreadable colour tag means UNKNOWN, not a crash.
        } finally {
            runCatching { extractor.release() }
        }

        val transfer = when (transferId) {
            MediaFormat.COLOR_TRANSFER_HLG -> InputTransfer.HLG
            MediaFormat.COLOR_TRANSFER_ST2084 -> InputTransfer.HLG   // treated as HDR-in
            MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> InputTransfer.REC709
            // VERIFIED on a Pixel 8: Android surfaces KEY_COLOR_TRANSFER for HEVC
            // but not for AVC, so most 8-bit phone footage arrives with no tag at
            // all. Untagged 8-bit video is Rec.709 by universal convention, and
            // assuming so is what makes §7.3's auto-tagging useful in the common
            // case. Log footage is normally tagged bt709 too, which is why the
            // mismatch warning (F-14) leans on LutClassifier, not on this.
            else -> if (sawVideoTrack) InputTransfer.REC709 else InputTransfer.UNKNOWN
        }

        return VideoInfo(
            durationUs = duration,
            width = width,
            height = height,
            frameRate = when {
                captureFps > 0f -> captureFps
                extractorFps > 0f -> extractorFps
                else -> 30f
            },
            rotationDegrees = rotation,
            isHdr = transfer == InputTransfer.HLG,
            transfer = transfer,
            hasAudio = hasAudio
        )
    }
}
