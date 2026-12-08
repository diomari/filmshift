# 04 — UI spec

Two screens and one sheet. Dark, desaturated, restrained: interface color must not
bias grading judgment. The brand gradient (`source/docs/brainding-guide.md`) is for
the icon, store and splash only — never near the preview.

## Theme

Reuse the legacy Material 3 dark scheme (`source/composeApp/.../ui/theme/`):
background `#0D0D0F`, surface `#16161A`, surfaceVariant `#232329`, primary
(warm off-white) `#E8E4DC`, onSurface `#E4E4E6`. Accent for the active state is the
warm off-white, not a hue. Icons: Phosphor (legacy used `phosphor-icon` 1.0.0) or
Material Symbols — pick one, don't mix.

## 1. Home

```
┌──────────────────────────────┐
│ filmshift              (i)   │   wordmark; (i) → About / licenses / privacy
│                              │
│                              │
│   [ ▶  Choose video ]        │   primary button, center
│   Finish a video you've      │
│   already edited.            │
│                              │
│   Recent exports             │   optional: up to 6 MediaStore entries in
│   ▢ ▢ ▢                      │   Movies/Filmshift (tap = open in player)
└──────────────────────────────┘
```

- **Choose video** → `PickVisualMedia(VideoOnly)` (single). Take persistable read permission.
- While probing: a progress indicator on the button (probe is < 300 ms normally).
- Probe failure → inline message: "Couldn't open that video. It may be in a format this device can't decode."
- The first launch has no onboarding carousel. One line of helper text is enough.

## 2. Finish screen

```
┌──────────────────────────────┐
│ ←   clip_name.mp4    Export  │   top bar; Export is the primary action
│ ┌──────────────────────────┐ │
│ │                          │ │   preview, aspect-fit, black letterbox
│ │        PREVIEW           │ │   press-and-hold anywhere = original
│ │                          │ │   "ORIGINAL" chip while held
│ └──────────────────────────┘ │
│  ▶  0:12 ━━━━●──────── 1:04  │   play/pause, seek bar, times
│ ⚠ Log footage, creative LUT  │   transfer advice banner (dismissible)
│ ┌──────────────────────────┐ │
│ │ Film │ Grain │ Glow      │ │   tabs
│ │  … tab content …         │ │
│ └──────────────────────────┘ │
└──────────────────────────────┘
```

Portrait video: the preview gets more height and the panel shrinks to fit (legacy
had a pure function for this, `PreviewOrientationTest`; reimplement simply).
Landscape device orientation: preview left, panel right.

Playback loops. Seeking while dragging uses closest-sync seek; on release, exact seek.

### Film tab

```
 Exposure          −2 ━━━━━●━━━━━ +2   0.0
 ┌────┐┌────┐┌────┐┌────┐┌────┐→       LUT shelf (horizontal), "None" first,
 │None││Hal.││Amb.││Emb.││ +  │        "+ Import" last
 └────┘└────┘└────┘└────┘└────┘
 Intensity          0 ━━━━━━━━━● 100%
 Footage   [ Auto: Rec.709 ▾ ]           input transfer override
```

- Chips: 64×44 thumbnail (CPU-rendered from `lut-thumb-source.jpg` through the LUT,
  log-conversion LUTs fed a simulated log frame — `LutThumbnailer.kt`), name below,
  "LOG→709" badge for log-conversion LUTs. Selected chip has an off-white outline.
- Long-press an imported LUT → "Delete LUT". Built-ins can't be deleted.
- Shelf order: `LutLibrary.SHELF_ORDER` (legacy), then imported LUTs newest first.
- Intensity hidden when "None" is selected.
- Footage dropdown: Auto (detected value shown), Rec.709, S-Log3, C-Log3, V-Log, HLG.
  Only drives the warning text; it does not change pixels.
- Import `.cube`: `OpenDocument("*/*")`, filter by extension after picking. Errors
  as snackbar text from the parser.

### Grain tab

```
 Grain     [on]
 Amount     0 ━━━━●━━━━━━ 100    35
 Size      fine ━━━━●━━━━━ coarse
 Rough.    smooth ━━━●━━━ rough
 ▸ Advanced: Shadows / Highlights (collapsed)
```

The on/off toggle keeps the values (bypass without losing tuning). Amount 0 = off.

### Glow tab

```
 Bloom     [off]
   Amount / Threshold / Spread
 Halation  [off]
   Amount / Threshold / Spread
```

Each section collapses when off. Turning on sets the default amount (see
`03-render-pipeline.md`). Every slider is live; none rebuilds the pipeline.

### Slider behavior (all tabs)

- Double-tap a slider to reset it to default.
- Value label to the right; drag updates the preview live.
- Haptic tick at the default value.

### Hold-to-compare

Press and hold on the preview → `LookState.bypass = true` (all passes pass through);
release → false. Works while playing or paused. Ignore holds shorter than 120 ms
so taps don't flash.

### Back

Back from Finish → Home. The look is already saved as "last used" so nothing is lost;
no confirmation dialog.

## 3. Export sheet

```
 Export
 Resolution   ( Source 1920×1080 ) ( 4K ) ( 1080p ) ( 720p )
 Codec        ( H.265 ) ( H.264 )
 ~ 340 MB · 45 Mbps
 Grain is on, so export is locked to at least 45 Mbps.
 Lower bitrates smear grain into blocks.
 [        Export        ]
```

- Options above source resolution are hidden. 4K only if the encoder supports it (`EncoderSupport`).
- H.265 hidden if no HEVC encoder.
- Size estimate = bitrate × duration / 8 + audio; shown as "~".
- Note line from `BitratePolicy.floorLabel`.
- HDR source on a device that will tone-map: show `HdrPolicy` warning here.

**Running**: sheet shows progress %, elapsed, Cancel. A foreground notification mirrors
it. The user can leave the app.

**Done**: "Saved to Movies/Filmshift" · resolution · actual Mbps · size. If actual
bitrate < requested: "This device's encoder delivered X Mbps instead of Y." Buttons:
**Open**, **Share**, **Done**.

**Failed**: the human message from the error mapping + **Try again**; for HDR
frame-processing failure also **Export as SDR**.

## Copy rules

- Sentence case. No exclamation marks. No "Oops".
- Say what happened and what to do next.
- Never claim certified color accuracy. "Film look", "film-inspired", not brand film stock names
  (no Kodak/Fuji trademarks in look names or copy).
