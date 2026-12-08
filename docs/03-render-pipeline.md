# 03 — Render pipeline

Reference sources: `source/render/src/androidMain/assets/shaders/*.glsl`,
`FilmshiftShaderProgram.kt`, `GlowStages.kt`, `TransformerExportJob.kt`.

## Pipeline order

```
decoded frame (Rec.709 display-referred, WORKING_COLOR_SPACE_ORIGINAL)
 │
 ├─ FilmPass ────────── 1. exposure      col *= exp2(uExposure)
 │                       2. LUT           mix(col, lut(col), uLutIntensity)
 │                       bypass → src
 ├─ Bloom ───────────── tap → bright-pass + downsample + blur → additive composite
 ├─ Halation ────────── tap → bright-pass + downsample + blur → tint red-orange → additive composite
 ├─ GrainPass ───────── 3. grain         luminance-weighted value noise
 │                       bypass → src (no grain)
 ▼
encoder / display
```

Why this order:

- **Exposure before the LUT**: LUTs expect a specific input level; exposure-matching
  log footage before conversion is what a colorist does.
- **Glow after the LUT**: bloom/halation are judged on the finished image (legacy
  behavior, proven on device).
- **Grain last** (changed from legacy, where grain was inside the first pass and glow
  blurred it afterwards): grain before a blur gets smeared, and grain before a color
  transform gets tinted — both invert how real film looks.

## FilmPass shader (trimmed from the legacy fragment shader)

Keep from `filmshift_fragment_es3.glsl`: header + `precision highp sampler3D`,
`lutLookup()` with the texel-center inset, steps 1 and 3, bypass.
Delete: legacy contrast/saturation, the whole grade block (tone curve, white
balance, channel gamma, hue bands, vibrance), split tone, black lift, split-screen
compare, `uQuarterTurns`.

```glsl
#version 300 es
precision highp float;
precision highp sampler3D;   // REQUIRED on real ES drivers

uniform sampler2D uTexSampler;
uniform sampler3D uLut;
uniform float uBypass;
uniform float uExposure;
uniform float uLutEnabled;
uniform float uLutIntensity;
uniform float uLutSize;
uniform vec3  uLutDomainMin;
uniform vec3  uLutDomainMax;

in vec2 vTexSamplingCoord;
out vec4 outColor;

vec3 lutLookup(vec3 c) {
  vec3 n = clamp((c - uLutDomainMin) / max(uLutDomainMax - uLutDomainMin, vec3(1e-5)), 0.0, 1.0);
  float scale = (uLutSize - 1.0) / uLutSize;
  float offset = 1.0 / (2.0 * uLutSize);
  return texture(uLut, n * scale + offset).rgb;
}

void main() {
  vec3 src = texture(uTexSampler, vTexSamplingCoord).rgb;
  vec3 col = clamp(src * exp2(uExposure), 0.0, 1.0);
  if (uLutEnabled > 0.5) col = mix(col, lutLookup(col), uLutIntensity);
  outColor = vec4(mix(col, src, uBypass), 1.0);
}
```

The legacy exposure was followed by a `clamp`; keep it so golden values stay comparable.

## GrainPass shader

Port `hash13`, `valueNoise` and step 5 of the legacy shader verbatim. Uniforms:
`uGrainIntensity, uGrainSize, uRoughness, uShadowWeight, uHighlightWeight,
uOutputSize, uFrameSeed, uGrainRefScale, uBypass`.

```glsl
if (uBypass < 0.5 && uGrainIntensity > 0.0) {
  vec2 gUv = vTexSamplingCoord * uOutputSize * uGrainRefScale / max(uGrainSize, 0.5);
  float n  = valueNoise(gUv, uFrameSeed);
  float n2 = valueNoise(gUv * 2.31, uFrameSeed + 17.0);
  n = mix(n, n * 0.6 + n2 * 0.4, uRoughness) - 0.5;
  float y = dot(col, LUMA);
  float w = mix(uShadowWeight, 1.0, smoothstep(0.0, 0.35, y))
          * mix(1.0, uHighlightWeight, smoothstep(0.7, 1.0, y));
  col += n * uGrainIntensity * w * 0.25;
}
outColor = vec4(clamp(col, 0.0, 1.0), 1.0);
```

### Grain seed

`uFrameSeed = presentationTimeUs / frameDurationUs` — **never a frame counter**.
Same timestamp → same grain, so preview and export are comparable and an export is
deterministic.

### ⚠️ Grain scale decision (must decide in M2)

Legacy anchors grain to **output pixels**: a grain cell is `size` pixels wide at any
resolution. Consequence: the preview (downscaled to 1080 short side) shows grain
**2× coarser relative to the frame** than a 4K export. The legacy app compensated
with a 1:1 magnifier inset.

Recommended: **frame-relative grain** with a 1080-line reference:

```
uGrainRefScale = 1080.0 / min(outputWidth, outputHeight)
```

Then grain occupies the same fraction of the frame in preview, 1080p export and 4K
export; 4K simply renders each grain with more pixels (smoother clumps, like a finer
scan of the same negative). The grain-statistics tests remain valid at 1080.
Setting `uGrainRefScale = 1.0` reproduces legacy behavior exactly.

## LUT handling

- `.cube` parsed by `CubeParser` (handles BOM, `TITLE`, `DOMAIN_MIN/MAX`; rejects 1D).
- Lean app limit: **size 2..65** (legacy allowed up to 129; a 129³ float LUT is
  ~26 MB and a slow GL upload). Reject larger with a clear message.
- Uploaded as `GL_RGB16F` 3D texture, linear filtering, clamp-to-edge
  (`LutTexture.kt`, copy as is). Never 8-bit: it bands skies.
- Upload on the GL thread only when the `CubeLut` instance changes.
- The sampler must be bound even when no LUT is selected (bind texture 0) — sampling an
  unbound `sampler3D` is undefined on some drivers.
- Memory: keep parsed `CubeLut`s in a small LRU (4 entries). A 33³ LUT is ~430 KB as floats.
  The legacy app held every LUT parsed for the whole session.

### Log-conversion detection

`LutClassifier.classify(text, lut, fileName)`:
1. `# FILMSHIFT_LOG_CONVERSION true|false` header wins (written by `tools/lutgen`).
2. Otherwise filename/title tokens (`slog`, `vlog`, `to709`, `motioncam`, …).
3. Otherwise mid-grey shift heuristic.

`TransferAdvice.check(transfer, isLogConversion)` returns a warning string or null.
Warn, never block. Unknown transfer → no warning.

## Glow (bloom, halation)

Port `GlowStages.kt` and the `tap_*`, `glow_downsample_blur_es3.glsl`,
`glow_composite_es3.glsl` shaders, with these changes:

1. **Fixed downsample factor = 4** for both effects. Output sizes never change, so the
   chain never needs rebuilding.
2. **Live spread**: add `uniform float uSpread;` to the downsample-blur shader and
   replace `texel * 2.0` with `texel * mix(1.0, 6.0, uSpread)`. If one 3×3 pass looks
   too boxy at high spread, add a second blur pass at the small size (cheap) rather than
   varying the factor.
3. **Read params per frame** from `LookState` (amount, threshold, spread, tint) instead of
   `GlowParamsHandle`s — the same snapshot that FilmPass and GrainPass read. One source of truth.
4. **Bypass**: composite outputs the tapped original when `uBypass` is set or amount is 0.
5. Keep: each glow instance gets **its own tap**; the composite stage's `configure()`
   returns the **tapped** size, not its (small) input size.
6. Drop: de-sharpen, mist/diffusion, the `GlowChain.applyLiveParams` / rebuild routing.

Defaults:

| | amount | threshold | spread | tint |
|---|---|---|---|---|
| Bloom | 0 (off) — 0.25 when first enabled | 0.80 | 0.30 | `0xFFFFFF` |
| Halation | 0 (off) — 0.30 when first enabled | 0.75 | 0.25 | `0xE8623C` |

## Color space

`FrameProcessorFactory.create()` sets `WORKING_COLOR_SPACE_ORIGINAL` so the shader
receives display-referred Rec.709 values (what `.cube` LUTs are authored for).
Linearizing first makes every LUT lookup wrong in a plausible-looking way.

- **Export**: `Transformer.Builder.setVideoFrameProcessorFactory(FrameProcessorFactory.create())`.
- **Preview**: legacy used a plain `ExoPlayer` (DEFAULT working space) because the
  hand-wired `previewRenderersFactory` hung in `STATE_BUFFERING` on Media3 1.8.0.
  **The gap is real**: `PreviewExportParityTest` measured on a Pixel 8 (2026-08-08)
  ORIGINAL=[144,127,106] vs DEFAULT=[146,132,119] on one patch — a 13-code-value blue
  divergence, past the 6-value tolerance. The legacy test is `@Ignore`d with that note.
  In the new repo: (1) try the latest Media3's supported way to set the playback
  frame processor factory (check release notes for `ExoPlayer.Builder` /
  `setVideoFrameProcessorFactory` or a `PlaybackVideoGraphWrapper` builder that
  accepts one); (2) if still impossible, try the inverse — make export use DEFAULT
  and compensate inside FilmPass (decode → encode around the LUT lookup) so both
  paths match; (3) re-enable the parity test with the 6-value tolerance and never
  loosen it. This is the top technical risk of the rewrite; do it in M2, not later.

## HDR

- Probe: `KEY_COLOR_TRANSFER` HLG or ST2084 → HDR.
- `HdrPolicy.decide(info, caps)`: if HDR and the device lacks 10-bit GL/encode,
  tone-map to SDR (`HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL`) and show the warning.
- Preview and export **must** ask the same function. One clip now, so this is one call.
- Known failure: some EGLs reject BT.2020 → `ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED`.
  Map to the human message and offer "Export as SDR" retry.

## Rotation

No canvas pass in the lean app. Container rotation (phone portrait video carries
90°/270° metadata) must be handled by Media3 in both preview and export.
**Verify on device in M2** with portrait and landscape files from at least two OEMs.
If Transformer outputs a sideways or letterboxed file, add a single
`ScaleAndRotateTransformation` at the end of the export chain driven by
`VideoInfo.rotationDegrees` — and nothing more. Keep `setPortraitEncodingEnabled(false)`
(Media3 encodes portrait through a landscape encoder and writes rotation metadata).

## Export

Single `EditedMediaItem`, no clipping, no audio processors → Transformer transmuxes
audio when possible.

```kotlin
val effects = EffectChain.build(state, info, forPreview = false)
val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
    .setEffects(Effects(/* audio */ emptyList(), effects))
    .setRemoveAudio(!info.hasAudio)
    .build()
val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
    .setHdrMode(if (toneMap) HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL else HDR_MODE_KEEP_HDR)
    .build()
```

- Resolution other than source → a `Presentation.createForWidthAndHeight(w, h, LAYOUT_SCALE_TO_FIT)`
  **before** FilmPass (so grain is generated at output resolution).
- Frame rate: keep source. (No `FrameDropEffect` in v1.)
- Bitrate: `BitratePolicy.bitrateFor(w, h, fps, grainOn, codec, override = null)`. Floors:
  1080p24 grain-off 20 Mbps, grain-on 45 Mbps, 4K grain-on 100 Mbps; ×fps/24; ×1.35 for H.264.
- `DefaultEncoderFactory` with fallback enabled; **report the actual** `averageVideoBitrate`
  and dimensions after export; tell the user if the device came in below the floor.
- Write to `cacheDir`, then `MediaStorePublisher.publish()` (IS_PENDING, `Movies/Filmshift`),
  delete temp file in `finally`.
- Use the legacy `flow { }` + `CompletableDeferred` pattern, not `callbackFlow`
  (see lessons learned). Poll progress every 200 ms on Main. Cancel in `finally` under
  `NonCancellable`.
- File name: `Filmshift_<yyyyMMdd_HHmmss>.mp4`.
