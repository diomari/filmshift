# Media3 API notes — pinned version 1.8.0

Verified 2026-08-03 by disassembling the resolved artifacts from the Gradle
cache (`javap` over `classes.jar` inside each `.aar`), not by reading javadoc.
Re-run this check on every Media3 upgrade — `project.md` R7.

Reproduce:

```bash
CACHE="$HOME/.gradle/caches/modules-2/files-2.1"
find "$CACHE/androidx.media3/media3-effect" -name '*.aar'   # unzip classes.jar, then javap
```

## Task 0 Step 11 checklist — all five CONFIRMED

| Signature | Status |
|---|---|
| `GlEffect#toGlShaderProgram(Context, boolean): GlShaderProgram` | ✅ exact (throws `VideoFrameProcessingException`) |
| `BaseGlShaderProgram#<init>(boolean, int)` | ✅ exact |
| `BaseGlShaderProgram#configure(int, int): Size` | ✅ exact (abstract) |
| `BaseGlShaderProgram#drawFrame(int, long)` | ✅ exact (abstract, throws `VideoFrameProcessingException`) |
| `DefaultVideoFrameProcessor.Factory.Builder#setSdrWorkingColorSpace(int)` | ✅ exact |

`DefaultVideoFrameProcessor` constants: `WORKING_COLOR_SPACE_DEFAULT=0`,
`WORKING_COLOR_SPACE_ORIGINAL=1`, `WORKING_COLOR_SPACE_LINEAR=2`.

## Also confirmed (used throughout Tasks 4–8)

- `GlProgram(Context, String vertexAssetPath, String fragmentAssetPath)` — asset-path
  constructor exists, plus a raw-source `GlProgram(String, String)`.
- `GlProgram`: `use()`, `delete()`, `setBufferAttribute(String, float[], int)`,
  `setSamplerTexIdUniform(String, int, int)`, `setIntUniform`, `setFloatUniform`,
  `setFloatsUniform`, `bindAttributesAndUniforms()`. All as the plan assumes.
- `GlUtil.getNormalizedCoordinateBounds()`, `GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE = 4`,
  `GlUtil.checkGlError()`.
- `Transformer.Builder`: `setVideoMimeType`, `setAudioMimeType`, `setEncoderFactory`,
  `setVideoFrameProcessorFactory(VideoFrameProcessor.Factory)`, `addListener`.
- `Transformer`: `start(Composition, String)`, `getProgress(ProgressHolder)`, `cancel()`;
  `PROGRESS_STATE_AVAILABLE = 2`.
- `Composition.Builder#setHdrMode(int)`; `HDR_MODE_KEEP_HDR=0`,
  `HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC=1`,
  `HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL=2`.
- `DefaultEncoderFactory.Builder#setRequestedVideoEncoderSettings(VideoEncoderSettings)`,
  `#setEnableFallback(boolean)`.
- `EditedMediaItemSequence.Builder(EditedMediaItem...)` and `(List<EditedMediaItem>)`.
- `ExoPlayer#setVideoEffects(List<Effect>)`.

## ⚠️ `GlProgram` cannot bind a `sampler3D` — we do not use it

Found in Task 5 on a Pixel 8, not by reading javadoc: `GlProgram.Uniform.bind()`
switches on the GL uniform type and has no `GL_SAMPLER_3D` (35679) case. Binding
one throws `IllegalStateException: Unexpected uniform type: 35679`. The
introspection happens at construction over *every* active uniform, so there is no
way to opt one out — a shader containing a `sampler3D` simply cannot use
`GlProgram`.

Media3 works around this in `SingleColorLut` by flattening the cube into an
8-bit N × N² `Bitmap` (`assets/shaders/fragment_shader_lut_es2.glsl`). That is
the quantisation `project.md` §6.1 wants avoided, and costs two texture fetches
per pixel instead of one.

**Decision:** `render` ships its own `FilmshiftGlProgram` (~70 lines: compile,
link, uniform-location cache, attribute buffer) and keeps the LUT in a
`GL_RGB16F` 3D texture with hardware trilinear filtering. Nothing in the render
path depends on `GlProgram` any more. `GlUtil` is still used
(`getNormalizedCoordinateBounds`, `HOMOGENEOUS_COORDINATE_VECTOR_SIZE`,
`checkGlError`) — it has no program-compilation helpers of its own.

Also found on-device: **ES 3.0 defines no default precision for `sampler3D`.**
`precision highp float;` does not cover it, and the omission is a hard compile
error (`S0032: no default precision defined for variable 'uLut'`). The fragment
shader declares `precision highp sampler3D;` explicitly.

## ⚠️ One correction to the plan

**`ExoPlayer.Builder` has NO `setVideoFrameProcessorFactory`.** It does not exist
in 1.8.0. `ExoPlayer.Builder` exposes only `setRenderersFactory(RenderersFactory)`
(and renderers-factory constructors). Playback builds its own video graph inside
`PlaybackVideoGraphWrapper`, which defaults to a *reflectively* constructed
`DefaultVideoFrameProcessor.Factory` — i.e. default working colour space.

This matters a lot: `project.md` §7.1 requires the preview and the export to use
the **same** working colour space. Left unconfigured, preview uses the default
and export uses `WORKING_COLOR_SPACE_ORIGINAL`, which is precisely risk R1
(preview and export colours diverge).

The supported wiring, all confirmed present in 1.8.0:

```
DefaultVideoFrameProcessor.Factory                     (setSdrWorkingColorSpace)
  └─ SingleInputVideoGraph.Factory(VideoFrameProcessor.Factory)
       └─ PlaybackVideoGraphWrapper.Builder(Context, VideoFrameReleaseControl)
            .setVideoGraphFactory(graphFactory).build()
            └─ .getSink(0): VideoSink
                 └─ MediaCodecVideoRenderer.Builder(Context).setVideoSink(sink).build()
                      └─ custom RenderersFactory
                           └─ ExoPlayer.Builder(Context, renderersFactory)
```

Supporting signatures:

- `SingleInputVideoGraph.Factory()` and `SingleInputVideoGraph.Factory(VideoFrameProcessor.Factory)`
- `PlaybackVideoGraphWrapper.Builder(Context, VideoFrameReleaseControl)`,
  `#setVideoGraphFactory(VideoGraph.Factory)`, `#build()`, `#getSink(int)`
- `VideoFrameReleaseControl(Context, VideoFrameReleaseControl.FrameTimingEvaluator, long allowedJoiningTimeMs)`
- `MediaCodecVideoRenderer.Builder(Context)#setVideoSink(VideoSink)`
- `RenderersFactory#createRenderers(Handler, VideoRendererEventListener, AudioRendererEventListener, TextOutput, MetadataOutput): Renderer[]`

**Impact:** Task 6 gains a `previewRenderersFactory()` helper next to
`FrameProcessorFactory.create()`; Task 8 Step 3's `ExoPreviewController`
constructs its player through that factory instead of the non-existent builder
method. Both are amended in the plan.

### ⚠️ …and that chain does not work (found in Task 10, on device)

Every signature above is present and the code compiles and runs, but a player
built on `previewRenderersFactory` **never leaves `STATE_BUFFERING`**. Decoders
are created (`c2.goldfish.h264.decoder`, audio) and then playback simply never
becomes ready; the preview stays black forever. A plain
`ExoPlayer.Builder(context)` on the identical project reaches `STATE_READY` and
renders immediately.

Not yet root-caused. Leading suspects, in order:

1. **`FrameTimingEvaluator`.** Ours returns `false` from all three methods (there
   is no `DEFAULT` to delegate to). If the release control never force-releases,
   the sink may never report the first frame and the renderer never goes ready.
2. **Surface plumbing.** `PlayerView` sets the surface on the *player*; with a
   custom `VideoSink` the surface has to reach the sink, and it may not.
3. **`setVideoEffects` routing.** The player's effect list may not reach a
   caller-constructed video graph at all.

`ExoPreviewController` therefore ships with the plain builder, which means
preview uses the DEFAULT SDR working colour space while export uses
`WORKING_COLOR_SPACE_ORIGINAL` — reopening risk R1. `previewRenderersFactory` is
kept because the API research in it is correct and reusable; it is simply not
wired to anything yet.

**Verification:** Task 9's golden-frame suite currently only exercises the shader
directly. Add one assertion that a frame rendered through the *preview* path
matches the same frame through the *export* path — the API asymmetry above is
exactly the kind of thing that silently regresses on upgrade.
