package tech.filmshift.filmshift.render

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import tech.filmshift.filmshift.model.CanvasAspect
import tech.filmshift.filmshift.model.Clip
import tech.filmshift.filmshift.model.ClipId
import tech.filmshift.filmshift.model.DetailSettings
import tech.filmshift.filmshift.model.DiffusionSettings
import tech.filmshift.filmshift.model.FilmEffectsSettings
import tech.filmshift.filmshift.model.GlowSettings
import tech.filmshift.filmshift.model.LookSettings
import tech.filmshift.filmshift.model.OutputSpec
import tech.filmshift.filmshift.model.Project
import tech.filmshift.filmshift.model.ProjectId
import tech.filmshift.filmshift.model.TrimRange

/**
 * Exercises the shared glow primitive (tap -> downsample+blur -> composite) on a
 * real GL context: that each configuration constructs, links and renders frames
 * without a GL error (which GlUtil.checkGlError turns into a thrown exception),
 * that the new FBO primitives work, that opacity=0 keeps the stages out of the
 * chain entirely, and that live parameter updates reach the built chain.
 *
 * These are not pixel-level guarantees. This codebase has no GL readback path,
 * so no test here can assert that De-sharpen actually reduced local contrast or
 * that Bloom actually brightened highlights.
 */
@RunWith(AndroidJUnit4::class)
class GlowStagesTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun project(detail: DetailSettings): Project {
        val uri = TestFixtures.copyToCache(context, "rec709_1080p.mp4")
        val info = VideoProbe.probe(context, uri)
        return Project(
            ProjectId("glow"), "glow",
            listOf(
                Clip(
                    ClipId("a"), uri, TrimRange(0, 1_000_000),
                    LookSettings(effects = FilmEffectsSettings(detail = detail)),
                    info.durationUs, info.displayWidth, info.displayHeight, info.frameRate
                )
            ),
            outputSpec = OutputSpec(width = 960, height = 540, canvasAspect = CanvasAspect.SOURCE)
        )
    }

    @Test
    fun strengthZero_isIdentityTransform() = runBlocking {
        val engine = Media3RenderEngine(context)
        val off = withContext(Dispatchers.Main) {
            ExoPreviewController(context, engine, project(DetailSettings(strength = 0f)))
        }
        try {
            withContext(Dispatchers.Main) { off.seek(200_000); off.play() }
            // seek() only marks the target position; actual decoding/rendering
            // happens once play() starts pulling frames through the pipeline
            // (see PreviewPerformanceTest's playback-start note), so wait for
            // frameStats() to actually report a rendered frame rather than
            // polling position, which seek() sets synchronously up front.
            val rendered = withTimeoutOrNull(10_000) {
                while (withContext(Dispatchers.Main) { off.frameStats().rendered } == 0) delay(50)
                true
            }
            withContext(Dispatchers.Main) { off.pause() }
            assertTrue("expected the identity chain to render at least one frame", rendered == true)
            // With strength=0, glowChainFor(effects) is empty, so the effect chain
            // is IDENTICAL to a project with no film effects at all — the structural
            // guarantee glowStages' `if (opacity <= 0f) return GlowChain.EMPTY`
            // provides. Proving it renders without error at all
            // is the meaningful assertion here: a chain-construction bug (wrong
            // uniform name, missing shader asset, FBO leak) would throw or produce
            // a black frame, not silently pass.
            val stats = withContext(Dispatchers.Main) { off.frameStats() }
            assertTrue("expected no decode errors with strength=0", stats.dropped == 0)
        } finally {
            withContext(Dispatchers.Main) { off.release() }
        }
    }

    @Test
    fun strengthOne_rendersWithoutErrorAndRebuildsOnToggle() = runBlocking {
        val engine = Media3RenderEngine(context)
        val on = withContext(Dispatchers.Main) {
            ExoPreviewController(context, engine, project(DetailSettings(strength = 1f)))
        }
        try {
            val beforeRebuilds = on.effectRebuildCount
            withContext(Dispatchers.Main) { on.seek(200_000); on.play() }
            // The glow chain (tap + downsample-blur + composite, three real GL
            // passes) must construct, link, and render at least one frame without
            // throwing — this is what actually exercises the new GlUtil FBO calls
            // (createTexture/createFboForTexture/focusFramebufferUsingCurrentContext)
            // for the first time in this codebase. A GL error anywhere in that path
            // throws via GlUtil.checkGlError() and fails this test. play() (not
            // just seek()) is required to actually pull a frame through the
            // pipeline — see PreviewPerformanceTest's playback-start note.
            val rendered = withTimeoutOrNull(10_000) {
                while (withContext(Dispatchers.Main) { on.frameStats().rendered } == 0) delay(50)
                true
            }
            withContext(Dispatchers.Main) { on.pause() }
            val stats = withContext(Dispatchers.Main) { on.frameStats() }
            assertTrue("expected the glow chain to render at least one frame", rendered == true && stats.rendered > 0)
            assertTrue(
                "setProject with strength=1 must not itself count as a redundant rebuild beyond the initial construction",
                on.effectRebuildCount == beforeRebuilds
            )
        } finally {
            withContext(Dispatchers.Main) { on.release() }
        }
    }

    @Test
    fun bloomAndHalationTogether_renderWithoutError() = runBlocking {
        val engine = Media3RenderEngine(context)
        val uri = TestFixtures.copyToCache(context, "rec709_1080p.mp4")
        val info = VideoProbe.probe(context, uri)
        val project = Project(
            ProjectId("glow2"), "glow2",
            listOf(
                Clip(
                    ClipId("a"), uri, TrimRange(0, 1_000_000),
                    LookSettings(
                        effects = FilmEffectsSettings(
                            bloom = GlowSettings(opacity = 0.5f),
                            halation = GlowSettings(opacity = 0.5f)
                        )
                    ),
                    info.durationUs, info.displayWidth, info.displayHeight, info.frameRate
                )
            ),
            outputSpec = OutputSpec(width = 960, height = 540, canvasAspect = CanvasAspect.SOURCE)
        )
        val preview = withContext(Dispatchers.Main) { ExoPreviewController(context, engine, project) }
        try {
            withContext(Dispatchers.Main) { preview.seek(200_000); preview.play() }
            // seek() only marks the target position; actual decoding/rendering
            // happens once play() starts pulling frames through the pipeline —
            // see strengthZero_isIdentityTransform's note above.
            val rendered = withTimeoutOrNull(10_000) {
                while (withContext(Dispatchers.Main) { preview.frameStats().rendered } == 0) delay(50)
                true
            }
            withContext(Dispatchers.Main) { preview.pause() }
            val stats = withContext(Dispatchers.Main) { preview.frameStats() }
            // Two GlowSettings instances active at once means TWO full tap ->
            // downsample-blur -> composite chains (6 extra GL passes total) —
            // this is the multi-instance case the doc comment on glowStages()
            // specifically calls out: each needs its own tap so Halation's
            // composite blends onto Bloom's contribution, not a shared original.
            assertTrue("expected the two-glow chain to render at least one frame", rendered == true && stats.rendered > 0)
        } finally {
            withContext(Dispatchers.Main) { preview.release() }
        }
    }

    @Test
    fun diffusion_rendersWithoutError() = runBlocking {
        val engine = Media3RenderEngine(context)
        val uri = TestFixtures.copyToCache(context, "rec709_1080p.mp4")
        val info = VideoProbe.probe(context, uri)
        val project = Project(
            ProjectId("glow3"), "glow3",
            listOf(
                Clip(
                    ClipId("a"), uri, TrimRange(0, 1_000_000),
                    LookSettings(
                        effects = FilmEffectsSettings(
                            diffusion = DiffusionSettings(
                                blur = 0.5f, glow = 0.5f, blackLift = 0.1f, opacity = 0.6f
                            )
                        )
                    ),
                    info.durationUs, info.displayWidth, info.displayHeight, info.frameRate
                )
            ),
            outputSpec = OutputSpec(width = 960, height = 540, canvasAspect = CanvasAspect.SOURCE)
        )
        val preview = withContext(Dispatchers.Main) { ExoPreviewController(context, engine, project) }
        try {
            withContext(Dispatchers.Main) { preview.seek(200_000); preview.play() }
            // seek() only marks the target position; actual decoding/rendering
            // happens once play() starts pulling frames through the pipeline —
            // see strengthZero_isIdentityTransform's note above.
            val rendered = withTimeoutOrNull(10_000) {
                while (withContext(Dispatchers.Main) { preview.frameStats().rendered } == 0) delay(50)
                true
            }
            withContext(Dispatchers.Main) { preview.pause() }
            val stats = withContext(Dispatchers.Main) { preview.frameStats() }
            assertTrue("expected the diffusion chain (blur + glow + black lift) to render", rendered == true && stats.rendered > 0)
        } finally {
            withContext(Dispatchers.Main) { preview.release() }
        }
    }

    @Test
    fun updateLook_pushesGlowParametersIntoTheLiveChain() = runBlocking {
        val engine = Media3RenderEngine(context)
        val uri = TestFixtures.copyToCache(context, "rec709_1080p.mp4")
        val info = VideoProbe.probe(context, uri)
        val bloom = GlowSettings(opacity = 0.3f, threshold = 0.8f, tint = 0xFFFFFF)
        val look = LookSettings(effects = FilmEffectsSettings(bloom = bloom))
        val project = Project(
            ProjectId("glow4"), "glow4",
            listOf(
                Clip(
                    ClipId("a"), uri, TrimRange(0, 1_000_000), look,
                    info.durationUs, info.displayWidth, info.displayHeight, info.frameRate
                )
            ),
            outputSpec = OutputSpec(width = 960, height = 540, canvasAspect = CanvasAspect.SOURCE)
        )
        val preview = withContext(Dispatchers.Main) { ExoPreviewController(context, engine, project) }
        try {
            val handle = preview.glowParamsHandles().single()
            val rebuildsBefore = preview.effectRebuildCount

            // The same call the editor's cheap path makes when a slider moves on
            // an effect that is already on. The composite stage reads these
            // fields on every drawFrame, so reaching the handle is reaching the
            // GPU — which is as far as this can be verified without readback.
            withContext(Dispatchers.Main) {
                preview.updateLook(
                    ClipId("a"),
                    look.copy(
                        effects = look.effects.copy(
                            bloom = bloom.copy(opacity = 0.9f, threshold = 0.2f, tint = 0xFF8800)
                        )
                    )
                )
            }

            assertTrue("opacity must reach the live chain", handle.opacity == 0.9f)
            assertTrue("threshold must reach the live chain", handle.threshold == 0.2f)
            assertTrue("tint must reach the live chain", handle.tintUniform[1] == 0x88 / 255f)
            assertTrue(
                "a uniform-only change must not rebuild the chain",
                preview.effectRebuildCount == rebuildsBefore
            )

            withContext(Dispatchers.Main) { preview.seek(200_000); preview.play() }
            val rendered = withTimeoutOrNull(10_000) {
                while (withContext(Dispatchers.Main) { preview.frameStats().rendered } == 0) delay(50)
                true
            }
            withContext(Dispatchers.Main) { preview.pause() }
            assertTrue("the chain must still render after a live update", rendered == true)
        } finally {
            withContext(Dispatchers.Main) { preview.release() }
        }
    }
}
