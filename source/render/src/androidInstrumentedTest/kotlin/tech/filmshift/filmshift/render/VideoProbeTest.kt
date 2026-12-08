package tech.filmshift.filmshift.render

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.model.InputTransfer

@RunWith(AndroidJUnit4::class)
class VideoProbeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun probes_rec709_clip() {
        val info = VideoProbe.probe(context, TestFixtures.copyToCache(context, "rec709_1080p.mp4"))
        assertEquals(1920, info.width)
        assertEquals(1080, info.height)
        assertTrue(info.durationUs > 0)
        assertTrue("frame rate was ${info.frameRate}", info.frameRate > 20f)
        assertFalse(info.isHdr)
        // This clip carries no colour tag — Android exposes KEY_COLOR_TRANSFER
        // for HEVC but not AVC. Untagged 8-bit must still read as Rec.709.
        assertEquals(InputTransfer.REC709, info.transfer)
        assertTrue(info.hasAudio)
    }

    @Test
    fun probes_hlg10_clip_andTagsItAsLog() {
        val info = VideoProbe.probe(context, TestFixtures.copyToCache(context, "hlg10_1080p.mp4"))
        assertTrue(info.isHdr)
        assertEquals(InputTransfer.HLG, info.transfer)
        assertTrue(info.transfer.isLog)
    }

    @Test
    fun realRotationMetadataIsAppliedToDisplayDimensions() {
        val info = VideoProbe.probe(
            context,
            TestFixtures.copyToCache(context, "rec709_1080p_rotate90.mp4")
        )
        assertEquals(1920, info.width)
        assertEquals(1080, info.height)
        assertEquals(90, info.rotationDegrees)
        assertEquals(1080, info.displayWidth)
        assertEquals(1920, info.displayHeight)
    }

    @Test
    fun unreadableUri_doesNotCrash() {
        // Task 17 depends on this: a deleted source must surface as a usable
        // zero-value probe, not an exception from the import path.
        val info = VideoProbe.probe(context, "file:///does/not/exist.mp4")
        assertEquals(0, info.width)
        assertEquals(InputTransfer.UNKNOWN, info.transfer)
    }
}
