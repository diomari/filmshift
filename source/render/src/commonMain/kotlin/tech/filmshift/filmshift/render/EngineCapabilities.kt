package tech.filmshift.filmshift.render

data class EngineCapabilities(
    val supportsHdrEditing: Boolean,
    val supportsTenBitGl: Boolean,
    val supportsH265Encoding: Boolean,
    val maxTextureSize: Int,
    val maxEncodeWidth: Int,
    val maxEncodeHeight: Int
)
