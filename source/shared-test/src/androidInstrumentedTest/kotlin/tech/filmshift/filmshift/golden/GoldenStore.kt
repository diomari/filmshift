package tech.filmshift.filmshift.golden

import android.content.Context
import java.io.File

/**
 * References are stored as a flat "name r g b" text file rather than PNGs:
 * a failing diff is then readable in the test output without pulling an image.
 * scripts/golden.sh --record regenerates them.
 */
class GoldenStore(private val context: Context, private val name: String) {

    private val recorded = LinkedHashMap<String, IntArray>()

    private val reference: Map<String, IntArray> by lazy {
        runCatching {
            context.assets.open("golden/$name.txt").bufferedReader().readLines()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .associate { line ->
                    val p = line.trim().split(Regex("\\s+"))
                    p[0] to intArrayOf(p[1].toInt(), p[2].toInt(), p[3].toInt())
                }
        }.getOrElse { emptyMap() }
    }

    fun expected(patch: String): IntArray =
        reference[patch] ?: error("No golden reference for '$patch'. Run scripts/golden.sh --record")

    fun record(patch: String, rgb: IntArray) { recorded[patch] = rgb }

    fun flush() {
        val dir = File(context.externalMediaDirs.first(), "golden").apply { mkdirs() }
        File(dir, "$name.txt").writeText(
            recorded.entries.joinToString("\n") { (k, v) -> "$k ${v[0]} ${v[1]} ${v[2]}" }
        )
    }
}
