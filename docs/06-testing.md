# 06 — Testing

## Layers

| Layer | Where | Runs | What |
|---|---|---|---|
| Unit (JVM) | `:core` | every commit, CI | LUT parse/classify, bitrate policy, transfer advice, `Look` serialization |
| Unit (Android JVM) | `:render`, `:app` `test/` | every commit, CI | ViewModel logic with fakes, LUT library index, export state machine |
| GL instrumented | `:render` `androidTest/` | per PR on a device/emulator | shader correctness: goldens, grain statistics, glow passthrough |
| Media instrumented | `:render` `androidTest/` | per milestone, real device | export smoke, preview/export parity, probe corpus |
| Manual matrix | real devices | per release | the checklist below |

## Tests to port from legacy (`source/`)

| Legacy test | Port as | Notes |
|---|---|---|
| `core-lut/.../CubeParserTest`, `CubeLutSamplingTest`, `LutClassifierTest` | as is | add: size 129 rejected (cap 65) |
| `core-lut/androidUnitTest/.../GeneratedLutsTest` | as is | asserts bundled LUTs parse and classify as declared |
| `core-model/.../TransferAdviceTest` | as is | |
| `render/commonTest/.../BitratePolicyTest` | as is | |
| `render/androidUnitTest/.../ShaderLutgenParityTest` | trim | keep LUT-path parity with `tools/lutgen`; drop grade cases |
| `shared-test/.../GoldenFrameTest` | port | re-record references for FilmPass+GrainPass; keep the two self-validating cases (neutral = identity, intensity 0 = no LUT) |
| `shared-test/.../GrainStatisticsTest` | port | exposure-neutral, monotonic, size changes frequency, off is flat |
| `shared-test/.../ShaderOutputTest`, `LutTextureTest` | port | |
| `shared-test/.../ShaderTestHarness`, `OffscreenGlContext`, `TestChart`, `DeltaE` | port into `:render` androidTest | harness for all GL tests |
| `render/androidInstrumentedTest/.../GlowStagesTest` | port | add: amount 0 bit-exact passthrough; spread is live (no rebuild) |
| `render/androidInstrumentedTest/.../ExportSmokeTest` | trim to single clip | audio survives; output plays; temp file removed |
| `render/androidInstrumentedTest/.../PreviewExportParityTest` | port, **un-ignore** once fixed | tolerance 6 code values per channel, never loosen |
| `render/androidInstrumentedTest/.../VideoProbeTest`, `HdrImportTest` | port | |

Drop all timeline, canvas, trim, playlist, proxy, thumbnail, waveform, project-store,
saved-look, auto-base and perf-counter tests.

## New tests worth writing

- `LookState`: concurrent `set` from one thread and `snapshot` from another never yields
  a frame with look from N and LUT from N−1.
- `EffectChain`: build is called exactly once per opened video (count `setVideoEffects`
  calls in `PreviewController` behind a debug counter, assert 1 after a scripted
  session of 200 slider changes).
- `ExportJob`: cancel mid-export → no temp file, no MediaStore row, service stops.
- `FinishViewModel`: `SavedStateHandle` round-trip restores look and URI.
- `LutLibrary`: import → kill → relaunch → LUT still listed and applies; deleting a LUT
  that is currently selected falls back to "None".

## Fixture corpus

Keep small files in `render/src/androidTest/assets/` (≤ 3 s each):

| Fixture | Why |
|---|---|
| Rec.709 8-bit H.264 1080p30 | baseline (legacy `rec709_1080p.mp4`) |
| Rec.709 8-bit HEVC | transfer tag present |
| Rotated 90° / 180° / 270° | orientation in preview and export (legacy had only 90°) |
| No audio track | `setRemoveAudio` path |
| VFR | phone footage is often variable frame rate |
| HLG 10-bit | HDR policy + tone-map |
| 4K60 | performance + bitrate floor |
| Log (S-Log3 or MotionCam) | transfer advice + log LUT |

## Device matrix (minimum before release)

| Slot | Example | Why |
|---|---|---|
| Current Pixel | Pixel 8/9 | reference; legacy measurements exist |
| Snapdragon flagship | Galaxy S2x | Adreno GL driver; Samsung encoder quirks |
| Mid-range, 3 yrs old | Galaxy A5x / Redmi Note | performance floor (24 fps preview target) |
| Older OS | any API 29–31 device | minSdk behavior, scoped storage, no POST_NOTIFICATIONS |

Per device: import the whole corpus, apply LUT + grain + bloom + halation, hold-compare,
background/foreground 5×, rotate 5×, export at each offered resolution, cancel one
export, export with screen off, check output in Google Photos.

Measure preview fps via ExoPlayer `DecoderCounters` (legacy `PreviewPerformanceTest`
method — `dumpsys gfxinfo` does not measure the video surface). Emulator fps is not a
valid basis for any claim.

## Release gate

- All JVM and GL tests green.
- Parity test green (not ignored).
- Matrix checklist complete on 4 devices, 2 GPU vendors.
- Zero crashes/ANRs in Play pre-launch report.
