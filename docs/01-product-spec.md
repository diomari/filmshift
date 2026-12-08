# 01 — Product spec

## One sentence

**Filmshift is a private, on-device finishing tool that gives a finished phone
video a film look — color, grain, bloom and halation — and exports it at a
quality that keeps the grain intact.**

## Why the rewrite

The legacy app grew into a full mobile editor: multi-clip timeline, trim, split,
reorder, waveforms, thumbnails, proxies, canvas/aspect, projects, saved looks,
live grading panels, four optical effects, subscriptions and a desktop spike.
It became unstable and crashes. Almost all of that complexity surrounds a small,
good core: a single-pass LUT + grain shader with a trustworthy export.

The lean app keeps the core and removes the editor.

## Workflow

```
Another editor (CapCut, LumaFusion, Resolve, VN…)   →   Filmshift
  trim · splice · arrange · audio                       look · grain · glow · export
```

1. Open Filmshift, tap **Choose video**, pick one finished video from the system photo picker.
2. Pick a **Film** look from the shelf (or import a `.cube`). Adjust intensity.
3. Adjust **Grain**.
4. Optionally add **Glow**: bloom and/or halation.
5. Hold the preview to see the original.
6. **Export** → saved to the gallery under `Movies/Filmshift`.

## In scope (v1)

| Area | Feature |
|---|---|
| Import | One video via system photo picker. Probe resolution, fps, rotation, HDR, transfer, audio. |
| Film | 16 bundled LUTs on a thumbnail shelf; LUT intensity 0–100%; **Exposure** trim (±2 stops, applied before the LUT — needed for log footage). |
| Custom LUTs | Import `.cube` (3D, size 2–65) via file picker; copied into app storage; delete. Log-conversion detection. |
| Input transfer | Auto-detected tag (Rec.709 / log / HLG) with manual override; warning (never a block) on LUT/footage mismatch. |
| Grain | Amount, Size, Roughness. Shadow/highlight weighting kept at fixed defaults (advanced toggle optional). |
| Glow | **Bloom**: amount, threshold, spread. **Halation**: amount, threshold, spread (fixed warm red-orange tint). |
| Preview | Play/pause, seek bar, time readout, hold-to-compare (bypass). Loop playback. |
| Export | Resolution (Source / 1080p / 4K when source allows), codec (H.265 default, H.264), enforced bitrate floor, honest size estimate, progress, cancel, result summary, open/share. Runs in a foreground service. |
| Memory | Remember the last-used look as the default for the next video. Restore the current session after process death. |

## Out of scope (v1)

Timeline, multiple clips, trim, split, reorder, audio editing, canvas/aspect/rotation
changes, speed changes, projects list, saved looks/presets, tone curve, white
balance, hue bands, split tone, vibrance, de-sharpen, mist/diffusion, auto base,
proxies, thumbnails filmstrip, waveform, split-screen compare, subscriptions,
paywall, desktop, iOS, cloud anything.

## Later (not committed)

- Batch: apply one look to several videos and export them in a queue.
- Save/name looks (presets) and share them.
- Split-screen compare.
- Mist/diffusion (the glow primitive already supports it).
- iOS.

## Principles (carried from the legacy source of truth, still valid)

1. **Finish, do not distract.** Every control must change the final image.
2. **Show the real result.** Preview uses the same shader and chain as export.
3. **Preserve intent.** Bypass never discards values. Nothing is destructive; the source file is never modified.
4. **Respect serious shooters.** Accurate terminology; warn about log/LUT mismatches; never block an informed choice.
5. **Protect image judgment.** Dark, desaturated UI so interface color doesn't bias grading.
6. **Be honest about hardware.** Disclose codec, HDR, resolution and bitrate limits and when the device fell short.
7. **Keep media private.** All processing on device. No network use in v1 at all.
8. **Stability over features.** A feature that can't be made crash-free is cut, not shipped.

## Audience

Mobile filmmakers who shoot intentionally (MotionCam Pro, device log modes, DJI,
Fujifilm, Apple Log via import, or standard Rec.709) and finish on the phone. They
know what LUTs, log and grain are.

## Success criteria for v1

- Zero known crash paths in import → adjust → export on the device matrix (`06-testing.md`).
- Slider → preview latency under ~100 ms on a mid-range device; no pipeline rebuild on any slider.
- Export of a 1-minute 1080p30 clip completes reliably in the background with the screen off.
- Preview and export match: same shader, same chain; measured ΔE within the tolerance in `06-testing.md`.
- App code (excluding tests, shaders, LUTs) around 3–4k lines.
