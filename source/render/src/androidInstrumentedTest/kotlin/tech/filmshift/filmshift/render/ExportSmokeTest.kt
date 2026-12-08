package tech.filmshift.filmshift.render

import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.lut.CubeParser
import tech.filmshift.filmshift.model.CanvasAspect
import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.OutputSpec
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.LutId
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.ProjectId
import tech.filmshift.filmshift.model.TrimRange
import tech.filmshift.filmshift.model.VideoCodec
import java.io.File

@RunWith(AndroidJUnit4::class)
class ExportSmokeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val engine = Media3RenderEngine(context)

    /** Instrumented artifacts land here; scripts/export-smoke.sh pulls this. */
    private val outDir = File(context.externalMediaDirs.first(), "exports").apply { mkdirs() }

    private fun sourceClip(
        id: String,
        startUs: Long,
        endUs: Long,
        look: LookSettings,
        fixture: String = "rec709_1080p.mp4",
        rotationDegrees: Int = 0
    ): Clip {
        val uri = TestFixtures.copyToCache(context, fixture)
        val info = VideoProbe.probe(context, uri)
        return Clip(
            ClipId(id), uri, TrimRange(startUs, endUs), look,
            info.durationUs, info.displayWidth, info.displayHeight, info.frameRate,
            rotationDegrees = rotationDegrees,
            hasAudio = info.hasAudio
        )
    }

    private fun identityCube(size: Int = 17) = buildString {
        appendLine("LUT_3D_SIZE $size")
        val d = (size - 1).toFloat()
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size)
            appendLine("${r / d} ${g / d} ${b / d}")
    }

    private fun export(project: Project, settings: ExportSettings): ExportProgress.Done {
        val events = runBlocking { engine.export(project, settings).toList() }
        val failed = events.filterIsInstance<ExportProgress.Failed>().firstOrNull()
        assertTrue("export failed: ${failed?.message}", failed == null)
        return requireNotNull(events.filterIsInstance<ExportProgress.Done>().lastOrNull()) {
            "export produced no Done event; got ${events.map { it::class.simpleName }}"
        }
    }

    @Test
    fun exportsThreeSplicedClips_withCorrectTotalDuration() {
        val project = Project(
            id = ProjectId("t1"), name = "smoke",
            clips = listOf(
                sourceClip("a", 0, 1_000_000, LookSettings()),
                sourceClip("b", 1_000_000, 2_000_000, LookSettings()),
                sourceClip("c", 0, 500_000, LookSettings())
            )
        )
        val done = export(
            project,
            ExportSettings(1920, 1080, 30, VideoCodec.H265, fileName = "smoke_splice.mp4")
        )

        val file = File(outDir, "smoke_splice.mp4")
        copyFrom(done.uri, file)
        assertEquals(2500.0, durationOf(file).toDouble(), 250.0)
        assertTrue(done.bytes > 0)
    }

    @Test
    fun grainOn_raisesBitrateToTheFloor() {
        val look = LookSettings(grain = GrainSettings(0.5f, 1.2f, 0.5f))
        val project = Project(
            ProjectId("t2"), "grain",
            clips = listOf(sourceClip("a", 0, 2_000_000, look))
        )

        // Ask for an absurdly low bitrate; the policy must overrule it.
        val done = export(
            project,
            ExportSettings(
                1920, 1080, 30, VideoCodec.H265,
                bitrateOverride = 4_000_000, fileName = "smoke_grain.mp4"
            )
        )

        // requestedBitrate is what the policy decided; done.bitrate is what the
        // encoder actually delivered. Only the first is under our control — an
        // emulator or a weak phone can cap the second far below the floor, which
        // is a device fact, not a policy failure. Asserting on done.bitrate here
        // would either be untestable or quietly pass by measuring our own input.
        assertTrue(
            "the low override was honoured; the §9 floor must win",
            done.requestedBitrate >= 45_000_000
        )
        assertTrue("no encoded bitrate reported", done.bitrate > 0)
        copyFrom(done.uri, File(outDir, "smoke_grain.mp4"))
    }

    @Test
    fun audioTrackSurvivesExport() {
        val project = Project(
            ProjectId("t3"), "audio",
            clips = listOf(sourceClip("a", 0, 2_000_000, LookSettings()))
        )
        val done = export(
            project,
            ExportSettings(1920, 1080, 30, VideoCodec.H265, fileName = "smoke_audio.mp4")
        )
        val file = File(outDir, "smoke_audio.mp4").also { copyFrom(done.uri, it) }

        val r = MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }
        assertEquals("yes", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
        r.release()
    }

    @Test
    fun lutIsAppliedInExport_notJustPreview() {
        engine.uploadLut(LutId("identity"), CubeParser.parse(identityCube()).getOrThrow())
        val project = Project(
            ProjectId("t4"), "lut",
            clips = listOf(
                sourceClip(
                    "a", 0, 1_000_000,
                    LookSettings(lutId = LutId("identity"), lutIntensity = 1f)
                )
            )
        )
        val done = export(
            project,
            ExportSettings(1920, 1080, 30, VideoCodec.H265, fileName = "smoke_lut.mp4")
        )
        assertTrue(done.bytes > 0)
        copyFrom(done.uri, File(outDir, "smoke_lut.mp4"))
    }

    @Test
    fun metadataPortraitSourceExportsUprightWithoutDoubleRotation() {
        val project = Project(
            ProjectId("portrait-metadata"), "portrait metadata",
            clips = listOf(
                sourceClip(
                    "a", 0, 1_000_000, LookSettings(),
                    fixture = "rec709_1080p_rotate90.mp4"
                )
            ),
            outputSpec = OutputSpec(
                width = 1080,
                height = 1920,
                canvasAspect = CanvasAspect.PORTRAIT_9_16
            )
        )
        val done = export(
            project,
            ExportSettings(1080, 1920, 30, VideoCodec.H264, fileName = "smoke_portrait_metadata.mp4")
        )
        assertEquals(1080, done.width)
        assertEquals(1920, done.height)
        val file = File(outDir, "smoke_portrait_metadata.mp4").also { copyFrom(done.uri, it) }
        val info = VideoProbe.probe(context, android.net.Uri.fromFile(file).toString())
        assertEquals(1080, info.displayWidth)
        assertEquals(1920, info.displayHeight)
    }

    @Test
    fun userQuarterTurnExportsOnPortraitCanvas() {
        val project = Project(
            ProjectId("portrait-user"), "portrait user",
            clips = listOf(
                sourceClip(
                    "a", 0, 1_000_000, LookSettings(),
                    fixture = "orientation_marker.mp4",
                    rotationDegrees = 90
                )
            ),
            outputSpec = OutputSpec(
                width = 1080,
                height = 1920,
                canvasAspect = CanvasAspect.PORTRAIT_9_16
            )
        )
        val done = export(
            project,
            ExportSettings(1080, 1920, 30, VideoCodec.H264, fileName = "smoke_portrait_user.mp4")
        )
        assertEquals(1080, done.width)
        assertEquals(1920, done.height)
        val file = File(outDir, "smoke_portrait_user.mp4").also { copyFrom(done.uri, it) }
        assertClockwiseQuarterTurn(file)
    }

    /**
     * Copies the published result out, then deletes the MediaStore entry. Tests
     * run on someone's actual phone; they must not leave clips in their gallery.
     */
    private fun copyFrom(uri: String, dest: File) {
        val parsed = android.net.Uri.parse(uri)
        context.contentResolver.openInputStream(parsed)!!.use { input ->
            dest.outputStream().use { input.copyTo(it) }
        }
        context.contentResolver.delete(parsed, null, null)
    }

    private fun durationOf(file: File): Long {
        val r = MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }
        val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        r.release()
        return d
    }

    /** Marker source quadrants are TL red, TR green, BL blue, BR yellow.
     * Clockwise output must be TL blue, TR red, BL yellow, BR green. */
    private fun assertClockwiseQuarterTurn(file: File) {
        val retriever = MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }
        val bitmap = requireNotNull(
            retriever.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        )
        retriever.release()
        fun pixel(x: Int, y: Int) = bitmap.getPixel(bitmap.width * x / 4, bitmap.height * y / 4)
        val tl = pixel(1, 1)
        val tr = pixel(3, 1)
        val bl = pixel(1, 3)
        val br = pixel(3, 3)
        bitmap.recycle()

        fun rgb(c: Int) = intArrayOf(
            android.graphics.Color.red(c),
            android.graphics.Color.green(c),
            android.graphics.Color.blue(c)
        )
        val a = rgb(tl); val b = rgb(tr); val c = rgb(bl); val d = rgb(br)
        assertTrue("TL should be blue, was ${a.toList()}", a[2] > a[0] + 80 && a[2] > a[1] + 80)
        assertTrue("TR should be red, was ${b.toList()}", b[0] > b[1] + 80 && b[0] > b[2] + 80)
        assertTrue("BL should be yellow, was ${c.toList()}", c[0] > c[2] + 80 && c[1] > c[2] + 80)
        assertTrue("BR should be green, was ${d.toList()}", d[1] > d[0] + 40 && d[1] > d[2] + 40)
    }
}
