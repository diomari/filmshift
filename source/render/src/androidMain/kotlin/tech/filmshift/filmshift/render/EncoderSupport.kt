package tech.filmshift.filmshift.render

import android.media.MediaCodecInfo
import android.media.MediaCodecList

/** Thin wrapper over MediaCodecList so capability probing is testable and cached. */
object EncoderSupport {

    private val encoders: List<MediaCodecInfo> by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }
        }.getOrElse { emptyList() }
    }

    private fun caps(mime: String): MediaCodecInfo.CodecCapabilities? =
        encoders.firstOrNull { info -> info.supportedTypes.any { it.equals(mime, true) } }
            ?.let { runCatching { it.getCapabilitiesForType(mime) }.getOrNull() }

    fun supportsEncoding(mime: String): Boolean = caps(mime) != null

    fun supportsTenBit(mime: String): Boolean {
        val c = caps(mime) ?: return false
        return c.colorFormats.any { it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUVP010 }
    }

    fun maxWidth(mime: String): Int = caps(mime)?.videoCapabilities?.supportedWidths?.upper ?: 1920
    fun maxHeight(mime: String): Int = caps(mime)?.videoCapabilities?.supportedHeights?.upper ?: 1080
}
