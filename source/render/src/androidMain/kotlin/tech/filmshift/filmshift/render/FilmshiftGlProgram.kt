package tech.filmshift.filmshift.render

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import java.nio.FloatBuffer

/**
 * A minimal GL program wrapper, used instead of Media3's `GlProgram`.
 *
 * Why not `GlProgram`: its uniform binder switches on the GL uniform type and
 * has no `GL_SAMPLER_3D` case — binding one throws
 * "Unexpected uniform type: 35679". Media3's own LUT effect works around this by
 * flattening the cube into an 8-bit N x N^2 bitmap, which is exactly the
 * quantisation this app must avoid (see LutTexture). Owning ~70 lines of program
 * setup is the cheaper trade: it keeps the LUT in a float 3D texture with
 * hardware trilinear filtering, one texture fetch per pixel.
 *
 * Uniforms are applied immediately, so callers set them after [use].
 */
class FilmshiftGlProgram(context: Context, vertexAsset: String, fragmentAsset: String) {

    private val programId: Int
    private val locations = HashMap<String, Int>()
    private class AttributeBuffer(val buffer: FloatBuffer, var snapshot: FloatArray)

    private val attributeBuffers = HashMap<String, AttributeBuffer>()
    private val uniformCache = UniformCache()

    init {
        val vertex = compile(GLES20.GL_VERTEX_SHADER, context.assets.readText(vertexAsset))
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, context.assets.readText(fragmentAsset))
        programId = GLES20.glCreateProgram()
        check(programId != 0) { "glCreateProgram failed" }
        GLES20.glAttachShader(programId, vertex)
        GLES20.glAttachShader(programId, fragment)
        GLES20.glLinkProgram(programId)
        val status = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) {
            "link failed: ${GLES20.glGetProgramInfoLog(programId)}"
        }
        // Shaders are retained by the linked program; the names are no longer needed.
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
    }

    fun use() = GLES20.glUseProgram(programId)

    /** Binds a full-screen vertex attribute from a float array of homogeneous coords. */
    fun setBufferAttribute(name: String, values: FloatArray, componentSize: Int) {
        val location = locations.getOrPut("attribute:$name") {
            GLES20.glGetAttribLocation(programId, name)
        }
        if (location < 0) return
        var cached = attributeBuffers[name]
        if (cached == null || cached.snapshot.size != values.size) {
            val buffer = java.nio.ByteBuffer
                .allocateDirect(values.size * 4)
                .order(java.nio.ByteOrder.nativeOrder())
                .asFloatBuffer()
            cached = AttributeBuffer(buffer, values.copyOf())
            attributeBuffers[name] = cached
            buffer.put(values).position(0)
        } else if (!cached.snapshot.contentEquals(values)) {
            values.copyInto(cached.snapshot)
            cached.buffer.clear()
            cached.buffer.put(values).position(0)
        } else {
            cached.buffer.position(0)
        }
        // Rebind on every draw because another program may have changed shared GL state.
        GLES20.glVertexAttribPointer(location, componentSize, GLES20.GL_FLOAT, false, 0, cached.buffer)
        GLES20.glEnableVertexAttribArray(location)
    }

    fun setSampler2D(name: String, texId: Int, unit: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        setInt(name, unit)
    }

    fun setSampler3D(name: String, texId: Int, unit: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texId)
        setInt(name, unit)
    }

    fun setInt(name: String, value: Int) {
        if (!uniformCache.changedInt(name, value)) return
        locate(name) { GLES20.glUniform1i(it, value) }
    }

    fun setFloat(name: String, value: Float) {
        if (!uniformCache.changedFloat(name, value)) return
        locate(name) { GLES20.glUniform1f(it, value) }
    }

    fun setFloats(name: String, values: FloatArray) {
        if (!uniformCache.changedFloatArray(name, values)) return
        locate(name) {
            when (values.size) {
                2 -> GLES20.glUniform2fv(it, 1, values, 0)
                3 -> GLES20.glUniform3fv(it, 1, values, 0)
                4 -> GLES20.glUniform4fv(it, 1, values, 0)
                else -> error("unsupported uniform vector size ${values.size} for $name")
            }
        }
    }

    /**
     * Uploads a whole uniform array in one call — `uHueBands[4]` and friends.
     *
     * The location is queried as `name[0]`: that spelling is what every ES
     * driver accepts for an array, whereas the bare name is only guaranteed for
     * the aggregate in desktop GL.
     */
    fun setFloatArray(name: String, values: FloatArray, componentsPerElement: Int) {
        val count = values.size / componentsPerElement
        if (count == 0) return
        if (!uniformCache.changedFloatArray(name, values)) return
        locate("$name[0]") {
            when (componentsPerElement) {
                1 -> GLES20.glUniform1fv(it, count, values, 0)
                2 -> GLES20.glUniform2fv(it, count, values, 0)
                3 -> GLES20.glUniform3fv(it, count, values, 0)
                4 -> GLES20.glUniform4fv(it, count, values, 0)
                else -> error("unsupported uniform array element size $componentsPerElement for $name")
            }
        }
    }

    fun delete() = GLES20.glDeleteProgram(programId)

    /**
     * Missing uniforms are silently skipped: the GLSL compiler drops any uniform
     * an early-out branch makes unreachable, which is legal and not an error.
     */
    private inline fun locate(name: String, apply: (Int) -> Unit) {
        val location = locations.getOrPut(name) { GLES20.glGetUniformLocation(programId, name) }
        if (location >= 0) apply(location)
    }

    private fun compile(type: Int, source: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, source)
        GLES20.glCompileShader(id)
        val status = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) {
            val kind = if (type == GLES20.GL_VERTEX_SHADER) "vertex" else "fragment"
            "$kind shader compile failed: ${GLES20.glGetShaderInfoLog(id)}"
        }
        return id
    }

    private fun android.content.res.AssetManager.readText(path: String): String =
        open(path).bufferedReader().use { it.readText() }
}
