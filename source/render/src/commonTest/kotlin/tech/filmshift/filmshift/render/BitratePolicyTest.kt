package tech.filmshift.filmshift.render

import tech.filmshift.filmshift.model.VideoCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BitratePolicyTest {

    @Test
    fun hd_grainOff_is20Mbps() {
        assertEquals(20_000_000, BitratePolicy.bitrateFor(1920, 1080, 24, false, VideoCodec.H265, null))
    }

    @Test
    fun hd_grainOn_is45Mbps() {
        assertEquals(45_000_000, BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H265, null))
    }

    @Test
    fun uhd_grainOn_is100Mbps() {
        assertEquals(100_000_000, BitratePolicy.bitrateFor(3840, 2160, 24, true, VideoCodec.H265, null))
    }

    @Test
    fun higherFrameRateScalesTheFloor() {
        val at24 = BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H265, null)
        val at60 = BitratePolicy.bitrateFor(1920, 1080, 60, true, VideoCodec.H265, null)
        assertTrue(at60 > at24)
    }

    @Test
    fun h264NeedsMoreBitsForTheSameGrain() {
        val h265 = BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H265, null)
        val h264 = BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H264, null)
        assertTrue(h264 > h265)
    }

    @Test
    fun anOverrideBelowTheFloorIsRaisedToTheFloor() {
        // The user cannot ship grain into mud. project.md §9: non-negotiable.
        assertEquals(
            45_000_000,
            BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H265, 8_000_000)
        )
    }

    @Test
    fun anOverrideAboveTheFloorIsHonoured() {
        assertEquals(
            80_000_000,
            BitratePolicy.bitrateFor(1920, 1080, 24, true, VideoCodec.H265, 80_000_000)
        )
    }

    @Test
    fun grainOffIsCheaperThanGrainOnAtTheSameSize() {
        val off = BitratePolicy.floorFor(1920, 1080, 24, false, VideoCodec.H265)
        val on = BitratePolicy.floorFor(1920, 1080, 24, true, VideoCodec.H265)
        assertTrue(on > off)
    }

    @Test
    fun degenerateDimensionsDoNotProduceZeroOrNegativeBitrate() {
        assertTrue(BitratePolicy.floorFor(0, 0, 0, false, VideoCodec.H265) > 0)
    }

    @Test
    fun floorLabel_explainsWhyTheFileIsLarge() {
        val label = BitratePolicy.floorLabel(1920, 1080, 24, true, VideoCodec.H265)
        assertTrue(label.contains("45"))
        assertTrue(label.lowercase().contains("grain"))
    }
}
