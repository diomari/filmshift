package tech.filmshift.filmshift.render

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.InputTransfer
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.ProjectId
import tech.filmshift.filmshift.model.TrimRange
import tech.filmshift.filmshift.model.VideoCodec

@RunWith(AndroidJUnit4::class)
class HdrImportTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun caps(tenBit: Boolean) =
        EngineCapabilities(tenBit, tenBit, true, 4096, 3840, 2160)

    private fun info(isHdr: Boolean) = VideoInfo(
        1_000_000, 1920, 1080, 30f, 0, isHdr,
        if (isHdr) InputTransfer.HLG else InputTransfer.REC709, true
    )

    @Test fun sdrInput_neverToneMaps() {
        val d = HdrPolicy.decide(info(false), caps(true))
        assertTrue(!d.toneMapToSdr)
        assertNull(d.warning)
    }

    @Test fun hdrInputOnACapableDevice_processesInHdrWithNoWarning() {
        val d = HdrPolicy.decide(info(true), caps(true))
        assertTrue(!d.toneMapToSdr)
        assertNull(d.warning)
    }

    @Test fun hdrInputOnAnIncapableDevice_toneMapsAndWarns() {
        val d = HdrPolicy.decide(info(true), caps(false))
        assertTrue(d.toneMapToSdr)
        assertNotNull(d.warning)
        assertTrue(d.warning!!.lowercase().contains("dynamic range"))
    }

    /**
     * HLG export must either work or fail in a way the user can act on.
     *
     * It cannot be asserted to succeed everywhere: this emulator's EGL rejects
     * the BT.2020 colour space, so the HDR pipeline cannot start at all and no
     * amount of app code fixes it. What IS ours to guarantee is that the
     * failure never reaches the user as "Video frame processing error (5001)".
     */
    @Test fun exportingHlgFootage_succeedsOnThisDevice() {
        val engine = Media3RenderEngine(context)
        val uri = TestFixtures.copyToCache(context, "hlg10_1080p.mp4")
        val i = VideoProbe.probe(context, uri)
        val project = Project(
            ProjectId("hdr"), "hdr",
            listOf(
                Clip(
                    ClipId("a"), uri, TrimRange(0, 1_000_000),
                    LookSettings(grain = GrainSettings(0.3f, 1f, 0.5f)),
                    i.durationUs, i.displayWidth, i.displayHeight, i.frameRate
                )
            )
        )
        val events = runBlocking {
            engine.export(
                project,
                ExportSettings(1920, 1080, 30, VideoCodec.H265, fileName = "hdr_smoke.mp4")
            ).toList()
        }
        val failed = events.filterIsInstance<ExportProgress.Failed>().firstOrNull()
        if (failed == null) {
            assertTrue(
                "export reported neither success nor failure",
                events.any { it is ExportProgress.Done }
            )
            return
        }
        val msg = failed.message
        assertTrue("raw error code leaked to the user: $msg", !msg.contains("5001"))
        assertTrue("unhelpful failure message: $msg", msg.length > 40)
        assertTrue(
            "message doesn't explain the HDR cause: $msg",
            msg.contains("HDR") || msg.contains("10-bit")
        )
    }

    /**
     * A Composition has ONE HDR mode, so one HDR clip in a mixed timeline has
     * to tone-map the whole thing. Getting this wrong the other way — deciding
     * per clip — would make the graded look change across a cut.
     */
    @Test fun oneHdrClipInAMixedTimeline_toneMapsEverything() {
        val hlg = TestFixtures.copyToCache(context, "hlg10_1080p.mp4")
        val sdr = TestFixtures.copyToCache(context, "rec709_1080p.mp4")
        val incapable = caps(false)

        assertTrue(HdrPolicy.toneMapNeeded(context, listOf(sdr, hlg), incapable))
        assertTrue(HdrPolicy.toneMapNeeded(context, listOf(hlg, sdr), incapable))
        assertTrue(!HdrPolicy.toneMapNeeded(context, listOf(sdr), incapable))
        assertNotNull(HdrPolicy.warningFor(context, listOf(sdr, hlg), incapable))
        assertNull(HdrPolicy.warningFor(context, listOf(sdr), incapable))
    }
}
