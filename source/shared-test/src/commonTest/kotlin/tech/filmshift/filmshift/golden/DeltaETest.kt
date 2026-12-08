package tech.filmshift.filmshift.golden

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeltaETest {

    @Test
    fun identicalColours_haveZeroDelta() {
        assertEquals(0.0, DeltaE.cie76(intArrayOf(120, 90, 40), intArrayOf(120, 90, 40)), 1e-9)
    }

    @Test
    fun oneCodeValueApart_isBelowTheNoticeabilityThreshold() {
        assertTrue(DeltaE.cie76(intArrayOf(128, 128, 128), intArrayOf(129, 128, 128)) < 2.0)
    }

    @Test
    fun blackVsWhite_isALargeDelta() {
        assertTrue(DeltaE.cie76(intArrayOf(0, 0, 0), intArrayOf(255, 255, 255)) > 90.0)
    }

    @Test
    fun srgbToLab_mapsMidGreyToKnownLightness() {
        val lab = DeltaE.srgbToLab(intArrayOf(128, 128, 128))
        assertEquals(53.6, lab[0], 0.5)   // L* of sRGB 128
        assertEquals(0.0, lab[1], 0.5)
        assertEquals(0.0, lab[2], 0.5)
    }

    @Test
    fun testChart_coversTheRangesThatMatter() {
        val names = TestChart.patches().map { it.name }
        assertTrue(names.any { it.startsWith("grey") })
        assertTrue(names.any { it.startsWith("skin") })
        assertTrue(names.contains("primary_red"))
        assertTrue(names.any { it.startsWith("sky") })
        assertTrue(TestChart.patches().size >= 16)
    }
}
