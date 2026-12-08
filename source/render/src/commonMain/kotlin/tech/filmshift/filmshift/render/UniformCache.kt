package tech.filmshift.filmshift.render

/**
 * Tracks the last value pushed for each uniform name so [FilmshiftGlProgram]
 * can skip the GL call when nothing changed since the previous frame.
 *
 * FilmshiftShaderProgram.kt intentionally repacks every uniform on every
 * drawFrame — that's what makes a slider drag cheap (no rebuild, no
 * recompile). But steady-state playback repacks and re-uploads the same ~30
 * values every single frame too. This cache makes that redundant work a
 * no-op without changing the "always repack" call site at all.
 */
class UniformCache {
    private class FloatValue(var initialized: Boolean = false, var value: Float = 0f)
    private class IntValue(var initialized: Boolean = false, var value: Int = 0)

    private val floats = HashMap<String, FloatValue>()
    private val ints = HashMap<String, IntValue>()
    private val floatArrays = HashMap<String, FloatArray>()

    fun changedFloat(name: String, value: Float): Boolean {
        val cached = floats.getOrPut(name) { FloatValue() }
        if (cached.initialized && cached.value == value) return false
        cached.initialized = true
        cached.value = value
        return true
    }

    fun changedInt(name: String, value: Int): Boolean {
        val cached = ints.getOrPut(name) { IntValue() }
        if (cached.initialized && cached.value == value) return false
        cached.initialized = true
        cached.value = value
        return true
    }

    /** Copies [values] into retained storage so a caller can safely mutate its array afterward. */
    fun changedFloatArray(name: String, values: FloatArray): Boolean {
        val last = floatArrays[name]
        if (last != null && last.size == values.size) {
            if (last.contentEquals(values)) return false
            values.copyInto(last)
        } else {
            floatArrays[name] = values.copyOf()
        }
        return true
    }
}
