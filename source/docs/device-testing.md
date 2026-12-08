# Device testing notes

## ⚠️ The emulator is not a valid test bed for preview playback

Found 2026-08-04 on `JigSpot_API35`, verifying Task 12.

The emulator's GL is a software rasteriser. Running the Filmshift shader over a
1080p preview, `EGL_emulation` reported **`app_time_stats: avg=1725.77ms`** per
frame, with `Choreographer: Skipped 61 frames` and repeated `HWUI Davey!
duration≈1050ms` on the main thread.

Consequences, all of which look like app bugs and are not:

- Playback of a ~16 s multi-clip timeline appears to **not start at all**: the
  transport stays on "Play" and the position does not move for many seconds.
  The same build plays correctly on a Pixel 8, and the short (4 s) fixture
  project plays on the emulator too.
- The position readout can run **ahead of wall clock and past the timeline end**
  once the main thread is starved. (`ExoPreviewController.projectPositionUs` now
  clamps to the timeline duration, so the *symptom* is gone — but the underlying
  starvation is still the emulator's.)

**What the emulator is still good for**, and what Tasks 4–12 used it for:
correctness of the GL output (the golden-frame and grain suites render offscreen
and do not care about throughput), UI layout, gesture handling, persistence, and
export correctness. Only *realtime playback smoothness* is invalid there.

**Judge anything frame-rate-related on hardware.** `§11` performance targets
(30 fps preview, <150 ms scrub, ≥2× realtime export) are meaningless on an
emulator and must be measured on the mid-range reference device.

## System gestures eat drags near the screen edge

Also found in Task 12: an `adb shell input swipe` starting within ~50 px of the
left or right edge triggers the system back gesture and closes the app, which
looks exactly like a crash (it is not — `logcat` shows a clean
`numActivities=0`, no `FATAL`). This bites when driving a `RangeSlider` whose
handles sit at the extremes.

```bash
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton
```

switches the emulator to three-button navigation for the duration of a test run.
