# 02 — Architecture

## Platform decision

- **Android only**, Kotlin, **Jetpack Compose** (not Compose Multiplatform).
  The legacy app used KMP for a possible iOS port that never happened; it added
  build complexity for no shipped benefit. The `:core` module stays pure Kotlin
  (no Android imports) so an iOS port remains possible later.
- minSdk 29 (scoped MediaStore without storage permission), target/compile SDK 36.
- Media3 (ExoPlayer + Transformer + effect). **Check for the latest stable Media3
  at project start** — the legacy app pinned 1.8.0 and hit a preview-graph hang
  that may be fixed upstream (see `08-lessons-learned.md` §Color space).
- Package: `tech.filmshift.filmshift` (unchanged, so the Play listing can be reused if desired).

## Modules

```
:core     pure Kotlin (JVM tests)   model · LUT parser/classifier · BitratePolicy · TransferAdvice
:render   Android library           GL programs · shaders · Media3 effects · preview · export · probe
:app      Android application       Compose UI · ViewModels · LUT library · export service · DI
```

Three modules instead of six. Golden-frame / grain-statistics harness lives in
`:render`'s `androidTest` (the legacy `:shared-test` module is folded in).

### `:core`

```
model/
  Look.kt               the whole editable state (see below)
  InputTransfer.kt
  TransferAdvice.kt     mismatch warning text
  ExportSettings.kt     width, height, codec, fileName
  VideoInfo.kt          probe result (pure data)
lut/
  CubeParser.kt  CubeLut.kt  LutClassifier.kt      (copied from legacy core-lut)
export/
  BitratePolicy.kt                                (copied)
```

### `:render`

```
gl/
  FilmshiftGlProgram.kt   UniformCache.kt   LutTexture.kt        (copied)
effect/
  LookState.kt            AtomicReference<LookFrame>, read once per frame by GL thread
  FilmPass.kt             exposure → LUT  (BaseGlShaderProgram)
  GlowStages.kt           tap → downsample+blur → composite  (bloom, halation)
  GrainPass.kt            grain + final clamp
  EffectChain.kt          the ONE function that builds the chain for preview and export
  FrameProcessorFactory.kt
preview/
  PreviewController.kt    single ExoPlayer, single MediaItem
export/
  ExportJob.kt            single-item Transformer, Flow<ExportProgress>
  MediaStorePublisher.kt  EncoderSupport.kt  HdrPolicy.kt
probe/
  VideoProbe.kt
assets/shaders/*.glsl
```

### `:app`

```
FilmshiftApp.kt           Application: creates AppGraph (manual DI, no framework)
MainActivity.kt
ui/home/HomeScreen.kt
ui/finish/FinishScreen.kt  FinishViewModel.kt  PreviewSurface.kt
ui/finish/FilmTab.kt  GrainTab.kt  GlowTab.kt
ui/export/ExportSheet.kt  ExportViewModel.kt
data/LutLibrary.kt  LutThumbnailer.kt  LookDefaults.kt (DataStore)
export/ExportService.kt    foreground service (type mediaProcessing)
theme/
```

## The data model

One immutable value describes everything the user can change:

```kotlin
@Serializable
data class Look(
    val lutId: String? = null,           // "builtin_<file>" or "user_<uuid>"
    val lutIntensity: Float = 1f,        // 0..1
    val exposure: Float = 0f,            // stops, -2..+2, pre-LUT
    val inputTransfer: InputTransfer = InputTransfer.UNKNOWN,
    val grain: Grain = Grain.DEFAULT,
    val bloom: Glow = Glow.BLOOM_OFF,
    val halation: Glow = Glow.HALATION_OFF,
)

@Serializable
data class Grain(
    val amount: Float = 0.35f,          // 0..1, 0 = off
    val size: Float = 1.2f,             // 0.5..3 (1 ≈ fine 35mm, 3 ≈ coarse 16mm)
    val roughness: Float = 0.5f,        // 0..1
    val shadowWeight: Float = 0.6f,     // fixed in v1 UI
    val highlightWeight: Float = 0.3f,  // fixed in v1 UI
)

@Serializable
data class Glow(
    val amount: Float,                  // 0..1, 0 = off (stage still in chain; see below)
    val threshold: Float,               // 0..1
    val spread: Float,                  // 0..1, LIVE (sampling-offset scale, not downsample factor)
    val tint: Int,                      // 0xRRGGBB; bloom neutral, halation 0xE8623C (fixed)
)
```

Not in the model: bypass (a transient gesture), playback position, export state.

### Session

```kotlin
data class Session(val sourceUri: String, val info: VideoInfo, val look: Look)
```

- Held by `FinishViewModel` and mirrored into `SavedStateHandle` (URI string + `Look` JSON)
  so process death restores the screen.
- Call `takePersistableUriPermission` on the picked URI so the session survives
  process death and the export service can still read it.
- On every look change, debounce (500 ms) a write of the `Look` to DataStore as
  "last used look" → default for the next video. (Never store the URI there.)

There is **no project database**. The app does not own the user's media.

## Data flow

```
Compose slider ──► FinishViewModel.update(look) ──► StateFlow<UiState> ──► UI
                                    │
                                    └──► LookState.set(look, lut)   (AtomicReference, UI thread)
                                                     ▲
                           GL thread, every frame ───┘  FilmPass / Glow / GrainPass read snapshot
```

- Slider drags **only** write to `LookState`. No `setVideoEffects`, no shader
  compile, no allocation beyond the snapshot copy.
- Selecting a LUT: parse on `Dispatchers.IO` (cached), then `LookState.set(look, lut)`
  in one atomic write. The GL thread re-uploads the 3D texture only when the
  `CubeLut` identity changes.

## Effect chain — fixed shape

Built **once** per opened video by `EffectChain.build(state, info, forPreview)`:

```
[Presentation(shortSide=1080)]   preview only, when source short side > 1080
FilmPass                          exposure → LUT (mix by intensity), bypass-aware
Bloom:     Tap → DownsampleBlur → Composite(additive)
Halation:  Tap → DownsampleBlur → Composite(additive, red-orange)
GrainPass                         grain, final clamp, bypass-aware
```

All stages are always present. "Off" means amount = 0 → composite returns the
tapped frame. This costs a few cheap passes but **removes every runtime chain
rebuild**, which was the legacy app's main source of GL/threading instability.
Glow spread is driven by a uniform (sample offset), so the downsample factor —
and therefore every stage's output size — is constant.

If profiling shows the always-on glow is too expensive on low-end devices, the
allowed escape hatch is: rebuild the chain **only while paused**, **only on
an on/off transition** of a glow effect, debounced 300 ms. Never during a drag.

## Threading rules

| Thread | Owns |
|---|---|
| Main | ExoPlayer, Transformer (build/start/poll/cancel), ViewModels, LookState writes |
| GL (Media3 internal) | All GL objects: programs, LUT textures, FBOs. Created in `configure`/first draw, freed in `release`. |
| IO dispatcher | Probe, LUT parse, LUT import copy, thumbnail render, MediaStore publish |

Never touch GL from the main thread. Never block the main thread on GL or codec work.

## Lifecycle rules

1. **One player.** `PreviewController` owns exactly one ExoPlayer. Created when the
   Finish screen enters STARTED, released at STOPPED (`clearVideoSurface()` first,
   `setDetachSurfaceTimeoutMs(200)`). Position restored on return.
2. **Export runs in `ExportService`** (foreground, `FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING`,
   notification with progress + cancel). The preview player is released before export starts,
   so decoder/encoder instances are never contended.
3. **Export state survives the UI.** The service exposes a `StateFlow<ExportState>`;
   the UI reattaches after rotation or relaunch.
4. Nothing else runs in the background. No thumbnail queues, no waveform extraction,
   no retriever pools, no proxies.

## Error handling

- Every failure becomes a typed UI state with a human message (see the legacy
  `friendlyMessage()` mapping in `TransformerExportJob.kt`). No error is only logged.
- Unreadable source → Home screen with "Couldn't open that video" + reason.
- LUT parse failure → snackbar with the parser's message ("1D LUTs are not supported…").
- GL shader compile/link failure → fatal for the preview, but surfaced as a
  message with device info instead of a crash; log once.
- Encoder fell short of the bitrate floor → export succeeds and says so.

## Dependency injection

Manual: `AppGraph` created in `Application.onCreate`, holds `LutLibrary`,
`LookDefaults`, `VideoProbe`, `EncoderSupport`. ViewModels get it through a
`ViewModelProvider.Factory`. No Hilt/Koin — the graph is a dozen objects.
