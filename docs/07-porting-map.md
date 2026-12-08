# 07 — Porting map

Every file under `source/`, what to do with it, and where it lands in the new repo.

**KEEP**: copy as is (fix package/imports only). **TRIM**: copy, then delete the
parts named. **REWRITE**: read for behavior and pitfalls, write fresh and much smaller.
**REF**: reference only, don't port.

New-repo paths are relative to module roots: `core/`, `render/`, `app/`.

## Core (pure Kotlin)

| Source | Action | Target | Notes |
|---|---|---|---|
| `core-lut/.../CubeParser.kt` | TRIM | `core/.../lut/CubeParser.kt` | size cap `2..129` → `2..65` |
| `core-lut/.../CubeLut.kt` | KEEP | `core/.../lut/CubeLut.kt` | |
| `core-lut/.../LutClassifier.kt` | KEEP | `core/.../lut/LutClassifier.kt` | |
| `core-lut/src/commonTest/**` | KEEP | `core/src/test/**` | |
| `core-lut/.../GeneratedLutsTest.kt` | KEEP | `core/src/test/**` | point at the repo's `assets/luts` |
| `core-model/.../Look.kt` | REWRITE | `core/.../model/Look.kt` | new `Look`/`Grain`/`Glow` per `02`; keep `InputTransfer` enum verbatim |
| `core-model/.../FilmEffects.kt` | REWRITE | folded into `Look.kt` | keep `FILM_RED_ORANGE = 0xE8623C`; drop Detail/Diffusion |
| `core-model/.../TransferAdvice.kt` | KEEP | `core/.../model/TransferAdvice.kt` | |
| `core-model/.../Ids.kt` | DROP | — | `lutId` is a plain `String` now |
| `core-model/**Test` | KEEP `TransferAdviceTest`; DROP `FilmEffectsTest` | | |
| `render/commonMain/.../BitratePolicy.kt` | KEEP | `core/.../export/BitratePolicy.kt` | move `VideoCodec` enum next to it |
| `render/commonMain/.../ExportSettings.kt` | TRIM | `core/.../export/ExportSettings.kt` | drop `frameRate`, `bitrateOverride` |
| `render/commonMain/.../EngineCapabilities.kt` | KEEP | `core/.../export/` | |
| `render/commonTest/.../BitratePolicyTest.kt` | KEEP | `core/src/test/**` | |

## Render (Android library)

| Source | Action | Target | Notes |
|---|---|---|---|
| `FilmshiftGlProgram.kt` | KEEP | `render/.../gl/` | |
| `render/commonMain/.../UniformCache.kt` | KEEP | `render/.../gl/` | |
| `LutTexture.kt` | KEEP | `render/.../gl/` | |
| `filmshift_vertex_es3.glsl` | KEEP | `render/src/main/assets/shaders/` | |
| `filmshift_fragment_es3.glsl` | REWRITE | `film_pass_es3.glsl` + `grain_pass_es3.glsl` | exact shaders in `03` |
| `tap_*.glsl`, `glow_composite_es3.glsl` | TRIM | same | composite: add `uBypass` |
| `glow_downsample_blur_es3.glsl` | TRIM | same | add `uSpread` (sample offset) |
| `FilmshiftShaderProgram.kt` | TRIM | `render/.../effect/FilmPass.kt` | delete grade/split/black-lift/rotation uniforms, `frameProbe` may stay as a test hook |
| — | NEW | `render/.../effect/GrainPass.kt` | modeled on FilmPass |
| `FilmshiftEffect.kt` | TRIM | `FilmPassEffect`, `GrainPassEffect` | |
| `LookState.kt` | TRIM | `render/.../effect/LookState.kt` | keep the CAS loop and atomic `apply(settings, lut)`; drop rotation/split/`copyLookFrom` |
| `LookSource.kt` | DROP | — | `TimelineLookSource` exists only for playlists |
| `GlowStages.kt` | TRIM | `render/.../effect/GlowStages.kt` | fixed factor 4; params from `LookState`; drop `GlowParamsHandle`, `applyLiveParams`, detail/diffusion specs |
| `EffectsBuilder.kt` | REWRITE | `render/.../effect/EffectChain.kt` | one `build(state, info, forPreview)`; keep the preview short-side-1080 `Presentation` |
| `FrameProcessorFactory.kt` | KEEP | `render/.../effect/` | `previewRenderersFactory` is the code that hung; retry against new Media3 |
| `ExoPreviewController.kt` | REWRITE | `render/.../preview/PreviewController.kt` | ~150 lines: one item, effects set once. Keep: `setDetachSurfaceTimeoutMs(200)`, `clearVideoSurface()` before `release()`, exact vs closest-sync seek |
| `TransformerExportJob.kt` | TRIM | `render/.../export/ExportJob.kt` | single item; keep flow+`CompletableDeferred`, Main-thread Transformer, `NonCancellable` cancel, actual-bitrate reporting, `friendlyMessage()` |
| `VideoProbe.kt` | TRIM | `render/.../probe/VideoProbe.kt` | keep extractor-derived dims and the AVC-untagged→Rec.709 rule |
| `HdrPolicy.kt` | TRIM | `render/.../export/HdrPolicy.kt` | single URI; reuse probe result instead of re-probing |
| `EncoderSupport.kt` | KEEP | `render/.../export/` | |
| `MediaStorePublisher.kt` | KEEP | `render/.../export/` | consider streaming via `FileChannel.transferTo` for 4K files |
| `Media3RenderEngine.kt`, `RenderEngine.kt` | DROP | — | interface layer for a multi-clip engine; `capabilities()` logic moves to `EncoderSupport` |
| `render/commonMain/.../SplitMode.kt` | DROP | — | split compare deferred |
| `ShaderLutgenParityTest.kt` | TRIM | `render/src/test/` | LUT cases only |
| `GlowStagesTest.kt`, `ExportSmokeTest.kt`, `PreviewExportParityTest.kt`, `VideoProbeTest.kt`, `HdrImportTest.kt` | TRIM | `render/src/androidTest/` | single clip; see `06` |
| `render/.../androidInstrumentedTest/assets/fixtures/*` | KEEP | `render/src/androidTest/assets/fixtures/` | read its README |
| `render/build.gradle.kts` | REF | | dependency list |

## Shared test harness → `render/src/androidTest`

| Source | Action |
|---|---|
| `shared-test/src/androidMain/.../OffscreenGlContext.kt`, `ShaderTestHarness.kt` | TRIM (point at FilmPass/GrainPass) |
| `shared-test/src/commonMain/.../DeltaE.kt`, `TestChart.kt` + `DeltaETest` | KEEP |
| `GoldenFrameTest.kt`, `GoldenStore.kt`, `GrainStatisticsTest.kt`, `ShaderOutputTest.kt`, `LutTextureTest.kt` | TRIM; re-record goldens |
| `ShaderPreviewDump.kt` + `scripts/golden.sh` | KEEP (dev tool) |
| `assets/luts/reference_look.cube` | KEEP (synthetic; see `golden-frames.md` caveats) |

## App

| Source | Action | Target | Notes |
|---|---|---|---|
| `data/LutLibrary.kt` | TRIM | `app/.../data/LutLibrary.kt` | keep: `SHELF_ORDER`, built-in ids from filename, user LUTs copied to `filesDir/luts` + `index.json`, built-ins never persisted. Change: lazy parse + LRU(4) instead of uploading every LUT to an engine map; cache thumbnails as PNG |
| `data/LutThumbnailer.kt` | KEEP | `app/.../data/` | log-LUT simulated input is important |
| `LutLibraryTest.kt` | TRIM | `app/src/test/` | |
| `ui/MediaPicker*.kt` | REWRITE | `app/.../ui/home/` | single `PickVisualMedia`, keep `takePersistableUriPermission` |
| `ui/LutPicker*.kt`, `ui/ShareVideo*.kt` | TRIM | `app/.../ui/` | drop expect/actual — Android only |
| `ui/theme/Theme.kt` | KEEP | `app/.../theme/` | color scheme is the reference |
| `ui/editor/panels/GrainPanel.kt`, `EffectsPanel.kt`, `PanelSlider.kt` | REF | | slider ranges and labels; rebuild per `04` |
| `ui/export/ExportSheet.kt`, `ExportViewModel.kt` | REF | | copy, size estimate, fallback messaging |
| `composeApp/build.gradle.kts` | TRIM | `app/build.gradle.kts` | keep `BundleLutsTask` + `addGeneratedSourceDirectory` wiring; drop revenuecat, CMP |
| `composeApp/proguard-rules.pro` | TRIM | `app/proguard-rules.pro` | drop RevenueCat rules |

## Build, assets, tools

| Source | Action |
|---|---|
| `gradle/libs.versions.toml`, `build.gradle.kts`, `gradle.properties`, `gradlew*`, `gradle/wrapper` | TRIM — bump versions; drop CMP, RevenueCat, iOS |
| `assets/luts/*.cube` (16) | KEEP |
| `assets/lut-thumb-source.jpg`, `assets/preview.jpg` | KEEP |
| `assets/filmshift.png` | KEEP (icon source) |
| `tools/lutgen/**`, `scripts/lutgen.sh`, `scripts/lib.sh` | KEEP |

## Docs

| Source | Action |
|---|---|
| `docs/media3-api-notes.md` | KEEP — API facts verified against 1.8.0; re-verify on upgrade |
| `docs/golden-frames.md` | KEEP — caveats still apply |
| `docs/device-matrix.md`, `device-testing.md` | REF — measurement methods |
| `docs/brainding-guide.md` | KEEP — brand |
| `docs/LEGACY_SOURCE_OF_TRUTH.md` | REF — positioning/brand sections still useful; feature sections obsolete |

## Not carried over at all (stays in the legacy repo)

Timeline (`TimelineStrip`, `TimelineGeometry`, `TimelineZoom`, `PlaylistDelta`), trim/split/delete,
canvas (`Canvas*`, `CanvasShaderProgram`), projects (`Project*`, `FileProjectStore`,
`ProjectSaveCoordinator`), saved looks (`SavedLook*`), grade panels and `Grade*`,
auto base, proxies (`Proxy*`), thumbnails/waveforms (`ThumbnailCache`, `ThumbnailDiskCache`,
`WaveformProvider`, `RetrieverPool`, `PriorityWorkQueue`, `MediaResourceBudget`),
perf counters, welcome screen/video, billing/RevenueCat, `desktopApp`, `site/`, `bench/`.
