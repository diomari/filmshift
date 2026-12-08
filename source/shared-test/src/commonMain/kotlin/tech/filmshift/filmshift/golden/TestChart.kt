package tech.filmshift.filmshift.golden

/**
 * The synthetic chart from project.md §7.5. Deliberately small and explicit:
 * every patch is a value someone can reason about when a test fails.
 */
data class Patch(val name: String, val r: Int, val g: Int, val b: Int) {
    val rgb: IntArray get() = intArrayOf(r, g, b)
}

object TestChart {

    fun patches(): List<Patch> = buildList {
        // Grey ramp — catches gamma and range (16-235 vs 0-255) errors.
        listOf(0, 16, 32, 64, 96, 128, 160, 192, 224, 235, 255).forEach {
            add(Patch("grey_$it", it, it, it))
        }
        // Skin tones — where a colour error is most visible to a viewer.
        add(Patch("skin_light", 235, 195, 175))
        add(Patch("skin_mid", 190, 140, 110))
        add(Patch("skin_deep", 110, 75, 55))
        // Saturated primaries and secondaries — catch matrix errors.
        add(Patch("primary_red", 220, 30, 30))
        add(Patch("primary_green", 30, 200, 60))
        add(Patch("primary_blue", 40, 60, 210))
        add(Patch("secondary_cyan", 40, 190, 200))
        add(Patch("secondary_magenta", 200, 50, 180))
        add(Patch("secondary_yellow", 225, 210, 60))
        // Sky gradient — where banding from an 8-bit LUT texture would show.
        listOf(0, 1, 2, 3, 4).forEach { i ->
            add(Patch("sky_$i", 90 + i * 8, 130 + i * 10, 200 + i * 11))
        }
    }
}
