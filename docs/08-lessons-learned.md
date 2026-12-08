# 08 — Lessons learned (legacy app)

Each of these cost real debugging time in the legacy repo. Most are explained in
comments in the `source/` files; this is the index.

## Why the legacy app became unstable

Not root-caused crash by crash. These are the structural causes, all removed by the lean design:

1. **Effect-chain rebuilds at runtime.** Glow on/off and radius changes called
   `setVideoEffects` again, which tears down and recreates the GL graph while frames are
   in flight. Debounces were added (`f2687e0`) — that hides the race; it doesn't remove it.
   → Lean: fixed chain shape, all live parameters as uniforms.
2. **Too much concurrent media work.** Thumbnail extraction, waveform decoding,
   proxy transcoding, `MediaMetadataRetriever` pools and a priority work queue competed
   with the preview decoder for codec instances and memory. Codec instances are a small,
   device-specific hard limit.
   → Lean: preview decoder + (later) export only. Preview released before export.
3. **Playlist routing complexity.** One effect chain over a multi-item playlist needed
   `TimelineLookSource` and main-thread clip tracking, because frame timestamps switch
   coordinate systems after a seek (documented in `LookSource.kt`).
   → Lean: one item, one state.
4. **Every LUT parsed and held in memory** for the whole session.
   → Lean: lazy + LRU(4), cap at 65³.
5. **Surface teardown freezes.** `release()` waited on surface detach during Compose disposal
   (2.6 s main-thread freeze measured).
   → Lean: `setDetachSurfaceTimeoutMs(200)` and `clearVideoSurface()` before `release()`.

## GL

- **Media3 `GlProgram` can't bind `sampler3D`** ("Unexpected uniform type: 35679").
  Use our own `FilmshiftGlProgram`. Media3's own LUT effect flattens to an 8-bit 2D texture — banding.
- **LUT as `GL_RGB16F` 3D texture**, never RGBA8. Banding in skies otherwise.
- **Texel-center inset** in `lutLookup()`: `n * (N-1)/N + 1/(2N)`. Without it black/white shift measurably.
- **`precision highp sampler3D;`** is mandatory on ES 3.0 drivers (compile error S0032), though desktop GL accepts its absence.
- **Uniforms optimized out** by the compiler return location -1: skip silently, don't throw.
- **Array uniforms**: look up `name[0]`, not `name`.
- **Bind the 3D sampler even when unused** (texture 0). Unbound `sampler3D` sampling is undefined on some drivers.
- **Leave texture unit 0 active** after drawing — the next Media3 stage may assume it.
- **Glow composite `configure()` must return the tapped (full) size**, not its small input,
  or the rest of the chain runs at 1/factor resolution.
- **Each glow instance needs its own tap**, or a later effect discards an earlier one's contribution.
- **Changing a stage's output size requires a chain rebuild** (texture pool sized at `configure`).
  This is why glow spread must be a sampling-offset uniform, not the downsample factor.
- `UniformCache` skips redundant uploads; cheap and worth keeping.

## Color

- **`WORKING_COLOR_SPACE_ORIGINAL`** is required for correct `.cube` lookups (display-referred input).
- **Preview can't easily get it**: `ExoPlayer.Builder` (1.8.0) has no `setVideoFrameProcessorFactory`;
  the hand-wired `PlaybackVideoGraphWrapper` path compiled but never left `STATE_BUFFERING`.
  Suspects (from `media3-api-notes.md`): the `FrameTimingEvaluator` that never force-releases;
  the surface not reaching the custom `VideoSink`; `setVideoEffects` not routing into a
  caller-built graph. Measured consequence: 13 code values of blue divergence on a Pixel 8.
- **Grain seed from presentation timestamp**, never a frame counter.
- **Golden references prove regression, not correctness** — they were recorded from the
  pipeline itself, and `reference_look.cube` is synthetic. Verify a few patches against
  Resolve once.

## Media3 / Transformer

- **`callbackFlow` hung**: the completion callback fires on Main and a `launch` inside it
  never ran. Bridge callbacks into a `CompletableDeferred`; emit only from the `flow {}` body.
- Transformer must be **built, started, polled and cancelled on a Looper thread** (Main).
- Cancel in `finally` with `NonCancellable + Dispatchers.Main`, delete the temp file.
- **Encoder fallback silently lowers bitrate.** Report `ExportResult.averageVideoBitrate`, not the request.
- **`ExportResult` width/height may be encoded-landscape** for portrait output. Probe the file for display size.
- `setPortraitEncodingEnabled(false)`: Media3 encodes portrait via a landscape encoder + rotation metadata (compatible).
- `FrameTimingEvaluator.DEFAULT` doesn't exist in 1.8.0, despite older docs.
- **HDR**: some EGLs reject BT.2020 (`EGL_BAD_ATTRIBUTE`) → frame processor fails →
  decoder fails to configure → error 5001. HLG export failed on both legacy test devices.
  Contained with a message; not solved.

## Probing

- **AVC files carry no `KEY_COLOR_TRANSFER`** on Android (HEVC does). Treat untagged 8-bit video as Rec.709.
- Log footage is usually tagged bt709 too — rely on the LUT classifier for mismatch warnings, not the tag.
- **`MediaMetadataRetriever` width/height came back already rotated** on a Pixel 8 build.
  Use `MediaExtractor`'s `KEY_WIDTH/KEY_HEIGHT` (raw encoded dims) + the rotation key.
- Frame rate: prefer capture fps, then extractor fps, fallback 30.
- Probing is best-effort: zeroes, not exceptions.

## Android

- **Photo-picker grants expire with the Activity** unless you call `takePersistableUriPermission`.
- minSdk 29 → MediaStore insert with `IS_PENDING`, no storage permission needed.
- `assets.srcDir(taskProvider)` registers the dir but **no task dependency** → stale LUTs shipped.
  Use `androidComponents.onVariants { variant.sources.assets?.addGeneratedSourceDirectory(...) }`.
- Pointing assets at the repo `assets/` folder ships ~2 MB of contact sheets. Sync only `*.cube` + thumb source.
- Measuring preview fps: `dumpsys gfxinfo` measures the UI thread, not the video surface;
  `SurfaceFlinger --latency` is empty for BLAST layers on Android 16. Use ExoPlayer `DecoderCounters`.
- Emulator GL is a software rasterizer: no performance claim from it, ever.

## LUTs

- **Declare log conversion in the file** (`# FILMSHIFT_LOG_CONVERSION true`). The mid-grey
  heuristic false-positived on two high-contrast creative looks.
- **Built-in LUT ids derive from the filename** so saved state survives reinstall; built-ins are never persisted to the index.
- **Log-conversion LUT thumbnails** need a simulated log input frame or they render crushed.
- Windows-exported `.cube` files often start with a BOM.
- Shelf order is curated (warm, forgiving looks first); alphabetical opens on the harshest look.

## Process

- Big "maximalist" plans (editor-speed-reliability, scale-performance) produced lots of
  infrastructure for problems the product didn't need to have. Prefer cutting the feature.
- Keep a hard line count budget per module (see `05`).
