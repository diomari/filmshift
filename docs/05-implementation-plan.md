# 05 — Implementation plan

Each milestone ends with a working, installable app and green tests. Don't start a
milestone until the previous one's acceptance checks pass on a real device.

## M0 — Repo skeleton (½ day)

- [ ] New repo, Gradle version catalog based on `source/gradle/libs.versions.toml`.
      Drop: compose-multiplatform, revenuecat, phosphor (unless chosen), iOS targets.
      Bump Media3, AGP, Kotlin to current stable.
- [ ] Modules `:core` (Kotlin JVM library), `:render` (Android library), `:app`.
- [ ] `bundleLuts` Gradle task copied from `source/composeApp/build.gradle.kts`
      (syncs `assets/luts/*.cube` + `lut-thumb-source.jpg` into app assets via
      `addGeneratedSourceDirectory` — **not** `assets.srcDir(taskProvider)`).
- [ ] Copy `assets/luts`, `assets/lut-thumb-source.jpg`, `assets/preview.jpg`,
      `tools/lutgen`, `scripts/lutgen.sh`, `scripts/lib.sh`.
- [ ] CI: `./gradlew :core:test :render:testDebugUnitTest :app:assembleDebug lint`.
- [ ] `CLAUDE.md` from the kit at the repo root.

**Accept:** empty app launches; CI green.

## M1 — Core (½–1 day)

- [ ] Copy `CubeParser`, `CubeLut`, `LutClassifier` + their tests; change LUT size cap to 65.
- [ ] Copy `BitratePolicy` + test; `VideoCodec` enum moves into `:core`.
- [ ] Copy `TransferAdvice`, `InputTransfer` + test.
- [ ] Write `Look`, `Grain`, `Glow`, `ExportSettings`, `VideoInfo` per `02-architecture.md`.
- [ ] Serialization round-trip test for `Look` (with unknown keys ignored, defaults encoded).

**Accept:** `:core:test` green; no Android imports in `:core`.

## M2 — Render: film pass + grain, preview (2–3 days)

- [ ] Copy `FilmshiftGlProgram`, `UniformCache`, `LutTexture`.
- [ ] `LookState` (AtomicReference of `LookFrame(look, lut, bypass)`), one `set(look, lut)` method.
- [ ] `FilmPass` (shader in `03`), `GrainPass` (shader in `03`), both `BaseGlShaderProgram`.
- [ ] `FrameProcessorFactory` copied.
- [ ] `EffectChain.build(state, info, forPreview)` — initially FilmPass + GrainPass.
- [ ] `VideoProbe` copied (drop retriever width/height, keep extractor dims).
- [ ] `PreviewController`: one ExoPlayer, `setMediaItem`, `setVideoEffects(chain)` **once**,
      repeat mode ONE, `setDetachSurfaceTimeoutMs(200)`, `clearVideoSurface()` before release.
- [ ] Resolve: preview working color space (see `03` §Color space) — write findings to `docs/`.
- [ ] Decide grain scale (`03` §Grain scale) — record the decision.
- [ ] Verify rotation on portrait + landscape files, 2 OEMs.
- [ ] Port `ShaderTestHarness` / `OffscreenGlContext` / `GrainStatisticsTest` / golden tests
      into `:render` androidTest; re-record goldens for the new shader split.

**Accept:** on device, a hard-coded LUT + grain shows live; dragging a debug slider changes it
with no visible hitch; no `setVideoEffects` after first frame (assert via log counter);
golden + grain stats green.

## M3 — App shell: Home + Finish + Film/Grain tabs (2–3 days)

- [ ] Theme, `MainActivity`, simple two-destination navigation (no nav library needed).
- [ ] Home with photo picker (single, persistable permission) + probe + error state.
- [ ] `LutLibrary` trimmed: built-ins from assets, user import/delete, index.json,
      lazy parse + LRU(4), thumbnails rendered once and cached as PNG in `cacheDir`.
- [ ] `FinishViewModel`: `Session`, `SavedStateHandle` restore, `LookState` writes,
      transfer advice, debounced "last used look" to DataStore.
- [ ] Preview surface (`PlayerView` with `useController=false`, or `SurfaceView` via `AndroidView`),
      play/pause, seek bar, hold-to-compare.
- [ ] Film tab, Grain tab.
- [ ] Lifecycle: player created on START, released on STOP, position restored.

**Accept:** pick video → choose LUT → tweak grain → background app → return → state intact.
"Don't keep activities" developer option on: still intact. Rotate device 10× during playback:
no crash, no leak (LeakCanary in debug).

## M4 — Export (2–3 days)

- [ ] `ExportJob` (single-item Transformer) using `flow{}` + `CompletableDeferred`.
- [ ] `MediaStorePublisher`, `EncoderSupport`, `HdrPolicy` copied/trimmed.
- [ ] `ExportService`: foreground, type `mediaProcessing`, notification progress + cancel,
      exposes `StateFlow<ExportState>`. Releases preview player before starting.
      Manifest: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROCESSING`, `POST_NOTIFICATIONS`
      (request at first export on API 33+; export still works if denied).
- [ ] Export sheet per `04`. Error mapping from legacy `friendlyMessage()`.
- [ ] Resolution downscale via `Presentation` before FilmPass.
- [ ] Port `ExportSmokeTest` and `PreviewExportParityTest` (single clip).

**Accept:** 1-min 1080p30 and 30-s 4K30 exports succeed with screen off; cancel mid-way
leaves no temp file and no MediaStore entry; actual bitrate reported; output plays in
Google Photos with correct orientation and audio in sync.

## M5 — Glow: bloom + halation (2 days)

- [ ] Port `GlowStages` with fixed factor 4, `uSpread` uniform, params from `LookState`,
      bypass-aware composite.
- [ ] Add both glow groups to `EffectChain` between FilmPass and GrainPass, always present.
- [ ] Glow tab.
- [ ] Port `GlowStagesTest`; add test: amount 0 is bit-exact passthrough.
- [ ] Measure preview fps with all effects on at 1080 on the low-end device. If < 24 fps,
      apply the paused-only rebuild escape hatch from `02` §Effect chain.

**Accept:** all sliders live; preview/export parity test green with glow on.

## M6 — Hardening + release (3–5 days)

- [ ] Device matrix run (`06-testing.md`).
- [ ] StrictMode in debug; LeakCanary; fix all findings.
- [ ] Baseline profile for startup and the Finish screen.
- [ ] R8 rules for kotlinx.serialization and Media3 (copy from legacy `proguard-rules.pro` if present).
- [ ] About screen: version, open-source licenses, privacy statement ("No data leaves your device").
- [ ] Release per `09-release-and-pricing.md`.

**Accept:** zero crashes and zero ANRs in a 2-hour exploratory session per matrix device;
Play pre-launch report clean.

## Deferred backlog

Batch export queue · named presets · split-screen compare · mist/diffusion ·
1:1 grain magnifier · iOS.

## Size budget

| Module | Target lines (main, excluding tests) |
|---|---|
| `:core` | ~600 |
| `:render` | ~1,500 + shaders |
| `:app` | ~1,800 |

If a module blows past its budget by more than 30%, stop and simplify before continuing.
