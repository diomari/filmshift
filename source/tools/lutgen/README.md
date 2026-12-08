# lutgen — Filmshift's LUT generator

Turns look definitions into `.cube` files Filmshift can import, and renders
before/after comparisons so a look can be iterated on in seconds rather than
build → install → shoot → export.

```bash
scripts/lutgen.sh                  # every look, then opens the contact sheet
scripts/lutgen.sh nightfall-teal   # just one
scripts/lutgen.sh --size 65        # finer grid (8x the file size)
scripts/lutgen.sh --selftest       # verify the writer and sampler
```

First run creates `build/lutgen-venv` and installs pillow + numpy. Nothing else
in the project depends on Python; delete the venv and it rebuilds.

## The loop

1. Edit `looks.py` — it is entirely data, and every key is optional.
2. `scripts/lutgen.sh`
3. Look at `assets/lut-previews/_contact-sheet.jpg`.

Per-look files are a **split comparison**, original on the left and graded on
the right of the same frame. That is deliberate: two images side by side let
your eye adapt between them, which hides exactly the shifts you are trying to
judge.

## Outputs

| Path | What |
|---|---|
| `assets/luts/<name>.cube` | 33³ LUT, import into Filmshift |
| `assets/lut-previews/<name>.jpg` | split before/after |
| `assets/lut-previews/_contact-sheet.jpg` | original + all looks |
| `assets/lut-thumb-source.jpg` | 192x128 frame bundled in the APK, graded on-device for the LUT shelf chips |

Reference frame is `assets/preview.jpg`. Swap it for a still that matters to
you — a grade that works on a bright street scene may not hold on a night
interior, and this tool cannot tell you that.

## The previews sample the written file

The contact sheet is rendered by reading each `.cube` back off disk and doing
trilinear interpolation, **not** by running the look maths over the image. So
what you see includes the 33-grid quantisation and interpolation the shader will
actually do. A look that only survives at full float precision falls apart here
too, which is the point.

## The sixteen shipped looks

These are **bundled into the app** as the default LUT shelf — `composeApp`
syncs `assets/luts/*.cube` into the APK, so regenerating here changes what
ships. Shelf order is set in `LutLibrary.SHELF_ORDER`, not by file name.

| Name | Character |
|---|---|
| `halide-warm` | Warm portrait. Soft toe, creamy highlights, protected skin |
| `nightfall-teal` | Teal shadows, warm skin, dense blacks |
| `ember-tungsten` | Warm night interiors. Amber highlights, green-brown shadows |
| `sunbleach-matte` | Faded print. Lifted matte blacks, bleached colour |
| `bleach-steel` | Bleach-bypass. Hard contrast, near-monochrome steel |
| `silver-mono` | Black and white. Panchromatic mix, dropped skies, cool-toned |
| `amber-kinetic` | Vivid warm 35mm. Punchy ambers and reds, rolled highlights |
| `chrome-sunset` | Slide film. Very saturated, hard contrast, dense blacks |
| `neon-tungsten` | Night neon on 35mm. Tungsten warmth, saturated magenta/cyan |
| `golden-hour` | Warm daylight conversion and film look for generic log input |
| `blue-hour` | Cool dusk conversion and film look for generic log input |
| `kinetic-flare` | Vivid warm conversion and film look for generic log input |
| `skin-neutral` | Balanced portrait finish with natural skin and gentle rolloff |
| `warm-window` | Soft daylight portrait with warm mids and creamy highlights |
| `rose-editorial` | Restrained rose editorial portrait with controlled reds |
| `afterlight-portrait` | Low-light portrait with open skin and controlled practicals |

The four portrait looks carry `FILMSHIFT_CATEGORY portrait` metadata and appear in
the dedicated Portrait shelf. They expect standard display-referred/Rec.709 input,
not log footage.

The last three members of the original creative set are the 35mm family — Ember Tungsten's warmth with the colour
pushed hard. What makes them read as film rather than a saturation slider is
raising saturation globally while pulling it back on skin, a soft shoulder so
highlights roll instead of clipping, and per-colour hue bands rather than one
flat boost. On a bright daylight frame Chrome Sunset and Neon Tungsten sit
close; they separate on night footage with practicals, which is what Neon
Tungsten targets.

These are original transforms, not measured film stock. They are *named*
descriptively for that reason: reproducing a licensed stock needs spectral
density data nobody here has, and shipping a look called after one would be
both inaccurate and a trademark problem. If a look ever is derived from
measured data, say so in its `description`.

## Pipeline

```
exposure → white balance → tone curve → channel gamma → levels
         → split tone → hue bands → saturation → monochrome
```

Ordering facts worth knowing, because they surprise people:

- **`hue_bands` runs after `split_tone`**, so it acts on hue that split toning
  just introduced. That is what lets a band clean up a tint, but it also means
  a band can act on pixels that were neutral in the source.
- **`hue_bands` are gated by saturation.** Hue is undefined at r == g == b and
  flips 180° across it, so an ungated band switches on discontinuously and puts
  a hard edge through near-neutral gradients. The gate is 0.30 wide because a
  narrower one is steeper than a 33-cube can store — it would save the step
  rather than the ramp.
- **On a monochrome look, `split_tone` runs after the mix.** You tone a print,
  not a negative; placed before, the mix would erase it entirely.
- **The tone curve works in log**, everything after it in display space.

The curve is a logistic in a 16-stop log encoding, normalised so diffuse white
lands exactly on 1.0. `contrast: 6.65, pivot: 0.695` reproduces a neutral
Rec.709 rendering to a mean error of 0.014 — treat that pair as "unchanged" and
move away from it deliberately. `toe` and `shoulder` split at 18% grey, not at
the pivot, so they mean what a colourist means by shadows and highlights.

### Log-conversion marker

Each file carries `# FILMSHIFT_LOG_CONVERSION true|false`, which `LutClassifier`
prefers over its heuristic. The heuristic reads a mid-grey shift, and a
high-contrast creative look shifts mid-grey as much as a log conversion does —
`bleach-steel` (0.248) and `nightfall-teal` (0.149) both tripped the 0.12
threshold and would have shipped with a "log →709" badge and a false mismatch
warning on ordinary Rec.709 footage.

## What the checks cover

`--selftest` verifies an identity LUT round-trips to within 1e-6, that an
asymmetric probe lands on the right corner (catching a transposed axis), and
that no look folds its response back on itself — measured both on a continuous
ramp (1 code tolerance) and **on the 33-grid itself** (4 codes). Both are
needed: a continuous check called a transition smooth while the grid stored it
as a 21-code cliff. Ramps are swept per channel, not just neutral, because a
neutral ramp holds hue constant and cannot see hue-band artefacts at all.

The fold is measured on the **swept channel's own output**, not on luma. Luma is
the obvious choice and is wrong: saturating a blue pulls red and green down, and
luma is 92% red and green, so every saturated look reads as a large reversal
that is simply saturation working. Chrome Sunset scored 11 codes that way with
nothing wrong with it. Sweeping an input channel must raise that channel's
output whatever the saturation does, so a dip there is a real fold — on the
current set every healthy look scores 0.00 while the mono look's known banding
bug scores 7.95.

`GeneratedLutsTest` in `core-lut` is the one that matters: it parses every
committed `.cube` with the **real** `CubeParser` and checks the axis order. The
Python writer reimplements CubeParser's rules, and that duplicated contract
would otherwise drift silently. It runs as part of `scripts/verify.sh`.

Neither checks that a look is *good*. That is what the contact sheet is for.
