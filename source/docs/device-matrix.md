# Device matrix — Filmshift Android v1

**Status: INCOMPLETE — 2 of the 4 devices `project.md` §13 requires.**

§13 asks for at least four devices, two chipset vendors and three OS versions.
Two were available, one of which is an emulator. The rows below are real
measurements; the missing rows are listed as missing rather than estimated.

| Device | Chipset | Android | `verify.sh` | `:render` connected | `:shared-test` connected (golden) | Export smoke | Preview fps, 1080p30 + LUT + grain |
|---|---|---|---|---|---|---|---|
| Pixel 8 | Google Tensor G3 | 16 (API 36) | ✅ | ✅ 30/30 | ✅ 18/18 | ✅ canvas + rotate (in `:render`) | **26.0 fps, 0 dropped** — 9:16 canvas + 90° |
| Emulator `JigSpot_API35` | host/software GL | 15 (API 35) | ✅ | ✅ 22/22¹ | ✅ 18/18 | ✅ (in `:render`) | 22.1 fps, 0 dropped — **not valid**² |
| _(Snapdragon, API 30–31)_ | — | — | ❌ not run | ❌ | ❌ | ❌ | — |
| _(3-year-old midrange, the §11 reference device)_ | — | — | ❌ not run | ❌ | ❌ | ❌ | — |

¹ 22 rather than 21: `PreviewPerformanceTest` reports as skipped on an emulator.
² See `device-testing.md`. The emulator's software rasteriser is not a valid
basis for any frame-rate claim; the number is recorded only for contrast.

## What these runs establish

- **The golden-frame colour suite passes on real hardware.** The ΔE references
  were recorded on the emulator and hold on a Tensor G3 within the 1.5
  tolerance. That is the first evidence the shader is not accidentally tuned to
  one GL implementation.
- **§11's preview target is met on a current flagship**: 26.0 fps against a
  30 fps source with **zero dropped frames**, including the canvas pass at
  1080x1920 with a 90° user rotation, i.e. the pipeline keeps up and the
  gap to 30 is sampling granularity, not stutter. It has *not* been measured on
  the mid-range reference device §11 actually specifies.

## Measuring preview fps

Neither method the plan suggested works:

- `dumpsys gfxinfo` measures the HWUI/Compose thread, not the video surface.
- `dumpsys SurfaceFlinger --latency` returns no frame rows for the BLAST layers
  on Android 16.

`PreviewPerformanceTest` reads ExoPlayer's own `DecoderCounters` instead, which
is ground truth and works on any device:

```bash
adb logcat -c
ANDROID_SERIAL=<serial> ./gradlew :render:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=tech.filmshift.filmshift.render.PreviewPerformanceTest
adb logcat -d | grep FILMSHIFT_PERF
```

It enforces the 24 fps floor on hardware and skips that assertion on emulators.

## Import corpus (project.md §13)

Run every file through import + 5 s export on every device.

| Case | Status |
|---|---|
| Rec.709 8-bit H.264 | ✅ fixture `rec709_1080p.mp4`, plus real Pixel footage |
| Rec.709 8-bit HEVC | ✅ covered by `VideoProbe` tests (HEVC tags `color-transfer=7`) |
| HLG 10-bit | ⚠️ imports and probes; **export fails on both devices** — see below |
| A file with no audio track | ✅ `audioTrackSurvivesExport` covers the inverse; no-audio path untested |
| Variable frame rate | ❌ no fixture |
| Rotated metadata (90/180/270) | ⚠️ 90° fixture `rec709_1080p_rotate90.mp4` passes import, upright preview/export and display dimensions; 180°/270° fixtures still missing |
| 4K60 | ❌ no fixture |

### Known failure: HLG export

On both available devices the HDR path cannot start — the emulator's EGL rejects
the BT.2020 colour space outright (`EGL_BAD_ATTRIBUTE`), the frame processor
releases its surface, and the decoder then fails to configure. `HdrPolicy`
chooses tone-mapping correctly and the failure is reported to the user as an
actionable message rather than "Video frame processing error (5001)", which is
what `HdrImportTest` now asserts.

**This is not resolved, only contained.** A device with genuine 10-bit GL
support is needed to know whether the HDR path works at all.

## Outstanding before ship

1. Two more devices, including a Snapdragon and the §11 mid-range reference.
2. Fixtures for VFR, rotated metadata at 180°/270°, 4K60 and no-audio.
3. HLG export on hardware that supports 10-bit editing.
4. The preview-vs-export colour parity assertion (R1) — still unwritten.
