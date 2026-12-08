package tech.filmshift.filmshift.render

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.Flow
import tech.filmshift.filmshift.lut.CubeLut
import tech.filmshift.filmshift.model.LutId
import tech.filmshift.filmshift.model.Project
import java.util.concurrent.ConcurrentHashMap

@UnstableApi
class Media3RenderEngine(private val context: Context) : RenderEngine {

    private val luts = ConcurrentHashMap<LutId, CubeLut>()

    fun lutFor(id: LutId?): CubeLut? = id?.let { luts[it] }

    override fun uploadLut(id: LutId, lut: CubeLut): LutHandle {
        luts[id] = lut
        return LutHandle(id)
    }

    override fun releaseLut(handle: LutHandle) { luts.remove(handle.id) }

    /**
     * Where previews read their pixels from.
     *
     * Set once at startup by the app to a resolver backed by generated proxies;
     * left as [PreviewSourceResolver.Original] it changes nothing. Export does
     * not read this field — see `PreviewSourceResolver`.
     */
    var previewSourceResolver: PreviewSourceResolver = PreviewSourceResolver.Original

    override fun createPreview(project: Project): PreviewController =
        ExoPreviewController(context, this, project, previewSourceResolver)

    override fun export(project: Project, settings: ExportSettings): Flow<ExportProgress> =
        TransformerExportJob(context, this).run(project, settings)

    override fun capabilities(): EngineCapabilities {
        val maxTexture = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTexture, 0)
        val h265 = EncoderSupport.supportsEncoding(MimeTypes.VIDEO_H265)
        val tenBit = EncoderSupport.supportsTenBit(MimeTypes.VIDEO_H265)
        return EngineCapabilities(
            supportsHdrEditing = tenBit,
            supportsTenBitGl = tenBit,
            supportsH265Encoding = h265,
            maxTextureSize = if (maxTexture[0] > 0) maxTexture[0] else 4096,
            maxEncodeWidth = EncoderSupport.maxWidth(MimeTypes.VIDEO_H265),
            maxEncodeHeight = EncoderSupport.maxHeight(MimeTypes.VIDEO_H265)
        )
    }
}
