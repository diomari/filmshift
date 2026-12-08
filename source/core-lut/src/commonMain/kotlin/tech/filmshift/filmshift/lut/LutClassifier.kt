package tech.filmshift.filmshift.lut

import kotlin.math.abs

/**
 * Heuristics for project.md §7.3: guess whether a .cube is a log-conversion LUT,
 * so the UI can warn on a log/Rec.709 mismatch.
 *
 * These feed a warning, never a block. The user may know something we don't.
 */
object LutClassifier {

    private val CATEGORY =
        Regex("""^#\s*FILMSHIFT_CATEGORY\s+([a-z0-9_-]+)\s*$""", RegexOption.IGNORE_CASE)

    private val LOG_TOKENS = listOf(
        "slog", "s-log", "clog", "c-log", "vlog", "v-log", "log3", "logc",
        "hlg", "dlog", "d-log", "flog", "f-log", "motioncam", "mcraw",
        "applelog", "apple-log", "proreslog", "to709", "to_709", "to-709", "rec709from"
    )

    /** Mid-grey in a typical log encoding. */
    private const val LOG_MID_GREY = 0.41f

    /** A conversion moves mid-grey more than this. Creative looks rarely do. */
    private const val MID_GREY_SHIFT_THRESHOLD = 0.12f

    /**
     * A `# FILMSHIFT_LOG_CONVERSION true|false` comment, if the file declares
     * one. Written by tools/lutgen, which knows the answer outright.
     */
    private val DECLARED =
        Regex("""^#\s*FILMSHIFT_LOG_CONVERSION\s+(true|false)\s*$""", RegexOption.IGNORE_CASE)

    fun declaredLogConversion(cubeText: String): Boolean? = cubeText.lineSequence()
        .firstNotNullOfOrNull { DECLARED.find(it.trim())?.groupValues?.get(1) }
        ?.lowercase()?.toBooleanStrict()

    /** Filmshift-authored shelf category. Unknown values remain unclassified. */
    fun declaredCategory(cubeText: String): String? = cubeText.lineSequence()
        .firstNotNullOfOrNull { CATEGORY.find(it.trim())?.groupValues?.get(1) }
        ?.lowercase()

    /**
     * Prefer what the file declares; fall back to the heuristic.
     *
     * The heuristic reads a mid-grey shift, and a high-contrast creative look
     * shifts mid-grey by as much as a log conversion does — two of the bundled
     * looks tripped it, which would have put a "log →709" badge on them and
     * fired a mismatch warning on ordinary Rec.709 footage.
     */
    fun classify(cubeText: String, lut: CubeLut, fileName: String): Boolean =
        declaredLogConversion(cubeText) ?: looksLikeLogConversion(lut, fileName)

    fun looksLikeLogConversion(lut: CubeLut, fileName: String): Boolean {
        val haystack = (fileName + " " + (lut.title ?: "")).lowercase().replace(" ", "")
        if (LOG_TOKENS.any { it in haystack }) return true

        val out = lut.sampleNearest(LOG_MID_GREY, LOG_MID_GREY, LOG_MID_GREY)
        val luma = 0.2126f * out[0] + 0.7152f * out[1] + 0.0722f * out[2]
        return abs(luma - LOG_MID_GREY) > MID_GREY_SHIFT_THRESHOLD
    }
}
