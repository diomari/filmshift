# Golden-frame colour regression

`:shared-test` renders the §7.5 test chart through the real shader and compares
each patch against a recorded reference with a ΔE (CIE76) tolerance of 1.5.

```bash
scripts/golden.sh            # assert against committed references
scripts/golden.sh --record   # re-record, then copy into assets/golden/
```

## ⚠️ What these tests do and do not prove

**They prove regression, not correctness.**

The references in `src/androidInstrumentedTest/assets/golden/reference_look.txt`
were recorded from *this* pipeline. If the pipeline is wrong today, the
references bless the wrong values, and the suite will happily stay green
forever. That is the trap `project.md` Task 9 Step 7 warns about, and it is
still open.

Two things are outstanding, both needing a human:

1. **`assets/luts/reference_look.cube` is synthetic.** It is a generated
   S-curve-plus-split-tone, not a colourist-authored grade. It exercises the
   machinery but says nothing about whether a real creative LUT lands correctly.
   Replace it with a real `.cube` and re-record.
2. **No patch has been verified against a desktop tool.** Open the LUT in
   Resolve (or any ICC-aware viewer), apply it to the chart values in
   `TestChart.kt`, and confirm a handful of patches — mid grey, a skin tone, a
   saturated primary — match the recorded references within a couple of code
   values. Until that is done, a colour-space misconfiguration in
   `FrameProcessorFactory` would be invisible to this suite.

What the suite *does* catch today, which is still worth having:

- `neutralLook_isBitAccuratePassthrough` — no LUT, no grain, no adjustments must
  be an identity transform. This one is self-validating: the expected values are
  the input values, not a recording.
- `lutIntensityZero_equalsNoLut` — likewise self-validating.
- `referenceLut_matchesRecordedGolden` — pure regression detection.
- `GrainStatisticsTest` — self-validating statistical properties (grain must not
  shift exposure, intensity must be monotonic, size must change spatial
  frequency, off must be flat).

## ⚠️ Preview vs export parity is currently BROKEN, not just unasserted

As of Task 10 the preview player is a plain `ExoPlayer.Builder(context)`. It
therefore runs at Media3's **default** SDR working colour space, while export
runs `WORKING_COLOR_SPACE_ORIGINAL`. That is risk R1 — the thing this project's
architecture was shaped to prevent — and it is live.

Why: `FrameProcessorFactory.previewRenderersFactory` closes the gap and every API
it uses is verified present, but a player built on it hangs in `STATE_BUFFERING`
and shows nothing. Details and suspects in `media3-api-notes.md`. Shipping a
blank preview was the worse option.

**What this means in practice:** the LUT and grain are applied in preview and in
export by the same shader (`EffectsBuilder` guarantees that), so the *look* is
shared. What may differ is the colour space the shader receives its input in. If
preview and export colours disagree, this is the first place to look.

Two things close it:

1. Root-cause the buffering stall, or find another way to set the playback
   working colour space.
2. Write the parity test: render one frame through the preview path and the same
   frame through the export path, compare with ΔE. Until that exists, nothing
   detects a regression here automatically.
