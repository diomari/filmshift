"""
Look definitions — THIS IS THE FILE YOU EDIT.

Every key is optional. Leave one out and that stage is a no-op, so a look can be
as simple as three lines. Run `scripts/lutgen.sh` after any change and compare
the contact sheet in assets/lut-previews/.

The stages run in this order, and the order matters — see PIPELINE in lutgen.py:

    exposure -> white balance -> tone curve -> channel gamma -> levels
    -> split tone -> hue bands -> saturation -> monochrome

Two exceptions to that order, both deliberate:
  - on a monochrome look, split_tone runs AFTER the mix, because you tone a
    black-and-white print, not the negative. Placed before, the mix would
    erase it and the shadows/highlights keys would do nothing.
  - hue_bands are gated by saturation, so they fade out on near-grey pixels.
    Hue is undefined at r == g == b and flips 180 degrees across it, so an
    ungated band puts a hard edge through every near-neutral gradient.

Ranges are guidance, not limits. Nothing clamps until the very end, so you can
push a value past its range and see what happens.

  exposure        stops, +/-. 0 = unchanged. Useful range -0.5 .. 0.5
  temp            -1 cool .. +1 warm. Physical-ish: warms R, cools B
  tint            -1 green .. +1 magenta
  tone            the filmic S-curve, applied in log space:
                    contrast   overall steepness. 6.65 reproduces a neutral
                               Rec.709 rendering almost exactly (mean error
                               0.014), so treat it as "unchanged". 5 = gentle,
                               8 = punchy, 9+ = harsh
                    pivot      the curve's centre in log space. 0.695 pairs
                               with contrast 6.65 for neutral. LOWER = BRIGHTER
                    toe        multiplies contrast in the SHADOWS (below 18%
                               grey). <1 softens, >1 crushes
                    shoulder   multiplies contrast in the HIGHLIGHTS.
                               <1 rolls off gently, >1 hardens
  channel_gamma   per-channel gamma. >1 darkens that channel in the mids,
                  <1 lifts it. This is where most film character lives —
                  e.g. b: 0.96 puts a cool cast in the midtones only
  black_lift      raises the floor. 0.02-0.06 gives the matte/faded print look
  white_point     pulls the ceiling down. 0.97 takes the edge off specular
  split_tone      shadows/highlights are hex colours; only their HUE is used,
                  brightness is normalised away. strength 0.05-0.25
                  balance 0.5 = neutral, lower pushes the split into shadows
  saturation      1.0 = unchanged
  skin_protect    0..1. Holds saturation near orange (~25 deg hue) steady while
                  the rest of the frame moves. Set 0 to disable
  hue_bands       list of targeted tweaks:
                    center  hue in degrees (0 red, 60 yellow, 120 green,
                            180 cyan, 240 blue, 300 magenta)
                    width   degrees of falloff either side
                    sat     multiplier inside the band
                    shift   hue rotation in degrees inside the band
                    lum     lightness multiplier inside the band. The one to be
                            careful with: strong values near the neutral axis
                            are steeper than a 33-grid can store, and land as
                            visible banding. --selftest measures exactly this
  monochrome      channel mix weights {r, g, b}, normalised — only the ratio
                  matters. Heavy red darkens skies, heavy green favours skin.
                  Present at all = the look is black and white. This is a
                  weighted mix, not saturation 0, which would render a red
                  shirt and a blue sky as the same grey

is_log_conversion marks a LUT that expects log footage. Filmshift writes it into
the sidecar so TransferAdvice can warn about mismatches. These three all expect
Rec.709, so all three are False.
"""

LOOKS = {
    # ------------------------------------------------------------------
    # Warm, gentle, skin-first. Soft toe, creamy highlight rolloff, a hint
    # of yellow in the mids. The one to reach for with faces in frame.
    # ------------------------------------------------------------------
    "halide-warm": {
        "title": "Halide Warm",
        "description": "Warm portrait look. Soft toe, creamy highlights, protected skin.",
        "is_log_conversion": False,

        "exposure": 0.0,
        "temp": 0.16,
        "tint": -0.03,

        "tone": {"contrast": 6.5, "pivot": 0.712, "toe": 0.92, "shoulder": 0.78},

        "channel_gamma": {"r": 0.99, "g": 1.00, "b": 1.05},
        "black_lift": 0.010,
        "white_point": 0.99,

        "split_tone": {
            "shadows": "#3d4a5c",     # a little blue in the low end
            "highlights": "#ffe6c2",  # warm cream up top
            "balance": 0.52,
            "strength": 0.10,
        },

        "saturation": 1.06,
        "skin_protect": 0.55,

        "hue_bands": [
            # Greens go yellow-ish and drop back, the way warm print stock
            # renders foliage. Keeps backgrounds from competing with skin.
            {"center": 110, "width": 55, "sat": 0.88, "shift": -8, "lum": 1.0},
        ],
    },

    # ------------------------------------------------------------------
    # The modern thriller: cool, dense shadows against warm skin, with the
    # contrast carried by the toe rather than overall gamma.
    # ------------------------------------------------------------------
    "nightfall-teal": {
        "title": "Nightfall Teal",
        "description": "Teal shadows, warm skin, dense blacks. Night exteriors and interiors.",
        "is_log_conversion": False,

        "exposure": -0.10,
        "temp": -0.10,
        "tint": 0.02,

        "tone": {"contrast": 7.6, "pivot": 0.700, "toe": 1.28, "shoulder": 0.90},

        "channel_gamma": {"r": 1.02, "g": 1.00, "b": 0.95},
        "black_lift": 0.0,
        "white_point": 1.0,

        "split_tone": {
            "shadows": "#1d5f6b",     # the teal
            "highlights": "#ffcf9e",  # the orange
            "balance": 0.46,
            "strength": 0.20,
        },

        "saturation": 0.98,
        "skin_protect": 0.70,

        "hue_bands": [
            # Pull blues toward cyan and open them up, which is what actually
            # separates this look from "just add teal to everything".
            {"center": 225, "width": 60, "sat": 1.18, "shift": -14, "lum": 1.0},
            # Greens are the giveaway in a teal grade — desaturate hard.
            {"center": 120, "width": 45, "sat": 0.62, "shift": 10, "lum": 0.98},
        ],
    },

    # ------------------------------------------------------------------
    # Faded print: lifted matte blacks, low contrast, sun-bleached colour.
    # Deliberately does NOT reach black — that is the whole look.
    # ------------------------------------------------------------------
    "sunbleach-matte": {
        "title": "Sunbleach Matte",
        "description": "Faded print. Lifted matte blacks, low contrast, bleached colour.",
        "is_log_conversion": False,

        "exposure": 0.12,
        "temp": 0.10,
        "tint": 0.04,

        "tone": {"contrast": 6.0, "pivot": 0.685, "toe": 0.88, "shoulder": 0.76},

        "channel_gamma": {"r": 0.97, "g": 1.00, "b": 1.03},
        "black_lift": 0.055,
        "white_point": 0.940,

        "split_tone": {
            "shadows": "#6b5a4a",     # muddy warm shadows, not blue
            "highlights": "#fff2d8",
            "balance": 0.55,
            "strength": 0.14,
        },

        "saturation": 0.80,
        "skin_protect": 0.35,

        "hue_bands": [
            # Cyans/blues are the first thing to go in a faded print.
            {"center": 200, "width": 70, "sat": 0.70, "shift": 0, "lum": 1.02},
        ],
    },

    # ------------------------------------------------------------------
    # Warm night interiors: tungsten, candle, sodium street light. Distinct
    # from halide-warm, which is a daylight look — this one leans amber in
    # the highlights and lets the shadows go green-brown rather than blue.
    # ------------------------------------------------------------------
    "ember-tungsten": {
        "title": "Ember Tungsten",
        "description": "Warm night interiors. Amber highlights, green-brown shadows, deep blacks.",
        "is_log_conversion": False,

        "exposure": -0.05,
        "temp": 0.30,
        "tint": -0.08,

        "tone": {"contrast": 7.2, "pivot": 0.705, "toe": 1.15, "shoulder": 0.70},

        "channel_gamma": {"r": 0.96, "g": 1.00, "b": 1.10},
        "black_lift": 0.008,
        "white_point": 0.985,

        "split_tone": {
            "shadows": "#4a4b38",     # green-brown, NOT blue — that is the
            "highlights": "#ffbe6e",  # difference between tungsten and night
            "balance": 0.50,
            "strength": 0.16,
        },

        "saturation": 1.10,
        "skin_protect": 0.45,

        "hue_bands": [
            # Sodium/LED practicals blow out to a flat yellow disc. Pulling
            # their saturation down keeps them reading as light, not as paint.
            {"center": 45, "width": 30, "sat": 0.85, "shift": 4, "lum": 1.0},
            # Any daylight leaking through a window goes deep, not pale.
            {"center": 220, "width": 55, "sat": 1.15, "shift": 0, "lum": 0.92},
        ],
    },

    # ------------------------------------------------------------------
    # Bleach bypass: silver retained in the print. Hard contrast, colour
    # almost gone but not quite, everything steel. Wants a well-exposed
    # source — it has no shadow latitude left to give.
    # ------------------------------------------------------------------
    "bleach-steel": {
        "title": "Bleach Steel",
        "description": "Bleach-bypass. Hard contrast, near-monochrome steel, retained highlights.",
        "is_log_conversion": False,

        "exposure": 0.0,
        "temp": -0.06,
        "tint": -0.02,

        "tone": {"contrast": 9.4, "pivot": 0.700, "toe": 1.35, "shoulder": 1.10},

        "channel_gamma": {"r": 1.00, "g": 0.99, "b": 0.97},
        "black_lift": 0.0,
        "white_point": 1.0,

        "split_tone": {
            "shadows": "#3f4650",
            "highlights": "#eef2f6",
            "balance": 0.48,
            "strength": 0.10,
        },

        # Not zero. The whole point of bleach bypass is that colour survives in
        # traces — skin stays faintly ruddy, a red sign stays red-ish. Zero
        # saturation would just be a bad black-and-white.
        "saturation": 0.32,
        "skin_protect": 0.60,

        "hue_bands": [],
    },

    # ------------------------------------------------------------------
    # Black and white, mixed the way a panchromatic stock behind a light
    # yellow filter renders: skies drop, skin stays bright, foliage separates.
    # Toned very slightly cool in the shadows so it reads as a print rather
    # than a desaturated digital frame.
    # ------------------------------------------------------------------
    "silver-mono": {
        "title": "Silver Mono",
        "description": "Black and white. Panchromatic mix, dropped skies, cool-toned print.",
        "is_log_conversion": False,

        "exposure": 0.02,
        "temp": 0.0,
        "tint": 0.0,

        "tone": {"contrast": 7.8, "pivot": 0.700, "toe": 1.10, "shoulder": 0.88},

        "channel_gamma": {"r": 1.00, "g": 1.00, "b": 1.00},
        "black_lift": 0.012,
        "white_point": 0.995,

        # Runs AFTER the mono conversion — see lutgen.py. Toning a print, not
        # a negative. Barely there on purpose; more than this reads as sepia.
        "split_tone": {
            "shadows": "#4d5866",
            "highlights": "#fbf7ee",
            "balance": 0.50,
            "strength": 0.07,
        },

        # hue_bands run BEFORE the mono mix, so this is where you choose what
        # each colour becomes. Darkening blue is the classic sky filter.
        #
        # 0.90 rather than the 0.72 this started at: a strong `lum` near the
        # neutral axis is what the 33-grid cannot resolve, and 0.72 stored an
        # 8-code cliff on the blue axis. The mono weights already drop skies
        # (blue is only 0.11 of the mix), so this band is a nudge on top.
        "hue_bands": [
            {"center": 220, "width": 70, "sat": 1.0, "shift": 0, "lum": 0.90},
            {"center": 120, "width": 50, "sat": 1.0, "shift": 0, "lum": 1.08},
        ],

        "saturation": 1.0,

        # Weighted toward green/red, low blue — a light yellow filter. These
        # are normalised, so only their ratio matters.
        "monochrome": {"r": 0.34, "g": 0.55, "b": 0.11},
    },

    # ==================================================================
    # The 35mm family. All three sit in Ember Tungsten's warm territory
    # but push colour hard, the way a saturated 35mm stock does.
    #
    # What makes these read as film rather than as a saturation slider:
    #   - saturation is raised GLOBALLY but pulled back on skin, so faces
    #     stay where they were while everything around them lifts
    #   - a soft shoulder, so highlights roll instead of clipping — the
    #     single most film-like property available here
    #   - a trace of black_lift for base fog: film never reaches zero
    #   - hue bands doing the work per-colour instead of one flat boost,
    #     which is what stops it looking digital
    # ==================================================================

    # ------------------------------------------------------------------
    # Ember Tungsten with the colour turned up. Same warm night bias,
    # much more life in the reds and ambers. The general-purpose one.
    # ------------------------------------------------------------------
    "amber-kinetic": {
        "title": "Amber Kinetic",
        "description": "Vivid warm 35mm. Punchy ambers and reds, rolled highlights, deep shadows.",
        "is_log_conversion": False,

        "exposure": -0.02,
        "temp": 0.26,
        "tint": -0.05,

        "tone": {"contrast": 7.6, "pivot": 0.702, "toe": 1.18, "shoulder": 0.72},

        "channel_gamma": {"r": 0.95, "g": 1.00, "b": 1.08},
        "black_lift": 0.010,
        "white_point": 0.985,

        "split_tone": {
            "shadows": "#3c4638",
            "highlights": "#ffc47e",
            "balance": 0.50,
            "strength": 0.15,
        },

        "saturation": 1.30,
        # High, and it has to be: at saturation 1.30 unprotected skin goes
        # orange and plastic long before the rest of the frame looks rich.
        "skin_protect": 0.65,

        "hue_bands": [
            # Reds and ambers are the point of the look.
            {"center": 20, "width": 42, "sat": 1.22, "shift": 2, "lum": 1.0},
            # Give the warmth something to sit against, or it reads as a
            # colour cast rather than a grade.
            {"center": 195, "width": 50, "sat": 1.15, "shift": -4, "lum": 1.0},
            # Foliage would otherwise go acid at this saturation.
            {"center": 120, "width": 42, "sat": 0.86, "shift": 6, "lum": 1.0},
        ],
    },

    # ------------------------------------------------------------------
    # Slide film: the most saturated and least forgiving of the three.
    # Hard contrast, dense blacks, no lift at all. Wants a well-exposed
    # source — like real chrome stock, it has almost no latitude.
    # ------------------------------------------------------------------
    "chrome-sunset": {
        "title": "Chrome Sunset",
        "description": "Slide-film punch. Very saturated, hard contrast, dense blacks, warm highlights.",
        "is_log_conversion": False,

        "exposure": -0.06,
        "temp": 0.20,
        "tint": -0.03,

        "tone": {"contrast": 8.6, "pivot": 0.700, "toe": 1.32, "shoulder": 0.82},

        "channel_gamma": {"r": 0.96, "g": 1.00, "b": 1.06},
        # No base fog here on purpose: chrome blacks are the look.
        "black_lift": 0.0,
        "white_point": 1.0,

        "split_tone": {
            "shadows": "#2c3a44",
            "highlights": "#ffd08a",
            "balance": 0.48,
            "strength": 0.13,
        },

        "saturation": 1.42,
        "skin_protect": 0.70,

        "hue_bands": [
            {"center": 25, "width": 40, "sat": 1.20, "shift": 0, "lum": 1.0},
            # Deep saturated blues against the warm highlights — the
            # sunset-on-slide-film signature.
            {"center": 225, "width": 55, "sat": 1.30, "shift": -6, "lum": 1.0},
            {"center": 120, "width": 40, "sat": 0.90, "shift": 4, "lum": 1.0},
        ],
    },

    # ------------------------------------------------------------------
    # Night exteriors with practicals: tungsten warmth on the walls,
    # saturated neon in the signs. The strongest highlight rolloff of the
    # three, because blown practicals are what ruin this kind of frame.
    # ------------------------------------------------------------------
    "neon-tungsten": {
        "title": "Neon Tungsten",
        "description": "Night neon on 35mm. Tungsten warmth, saturated magenta and cyan, soft practicals.",
        "is_log_conversion": False,

        "exposure": -0.08,
        "temp": 0.22,
        "tint": 0.02,

        "tone": {"contrast": 8.0, "pivot": 0.700, "toe": 1.30, "shoulder": 0.66},

        "channel_gamma": {"r": 0.97, "g": 1.00, "b": 1.04},
        "black_lift": 0.012,
        "white_point": 0.99,

        "split_tone": {
            "shadows": "#38404e",
            "highlights": "#ffc088",
            "balance": 0.46,
            "strength": 0.17,
        },

        "saturation": 1.34,
        "skin_protect": 0.60,

        "hue_bands": [
            # The two neon colours that actually read on camera at night.
            {"center": 320, "width": 46, "sat": 1.34, "shift": 0, "lum": 1.0},
            {"center": 186, "width": 46, "sat": 1.28, "shift": 0, "lum": 1.0},
            # Sodium and warm LED practicals: lifted, not saturated further,
            # so they stay light sources rather than turning into paint.
            {"center": 42, "width": 34, "sat": 1.05, "shift": 3, "lum": 1.0},
            {"center": 120, "width": 40, "sat": 0.82, "shift": 8, "lum": 1.0},
        ],
    },

    # ------------------------------------------------------------------
    # Log-input verification set. Unlike every look above, these expect
    # log-encoded (flat) footage as input, not Rec.709 — see
    # docs/superpowers/specs/2026-08-07-log-input-luts-design.md.
    # is_log_conversion + log_input are both required; the first drives the
    # app's mismatch warning and "LOG" badge, the second switches this
    # generator's decode stage.
    # ------------------------------------------------------------------
    "golden-hour": {
        "title": "Golden Hour",
        "description": "Warm daylight film look for log footage. Gentle, forgiving contrast.",
        "is_log_conversion": True,
        "log_input": True,

        "exposure": 0.0,
        "temp": 0.18,
        "tint": -0.02,

        "tone": {"contrast": 6.2, "pivot": 0.70, "toe": 0.95, "shoulder": 0.75},

        "channel_gamma": {"r": 1.00, "g": 1.00, "b": 1.03},
        "black_lift": 0.015,
        "white_point": 0.99,

        "split_tone": {
            "shadows": "#48505c",
            "highlights": "#ffdca0",
            "balance": 0.55,
            "strength": 0.10,
        },

        "saturation": 1.08,
        "skin_protect": 0.55,

        "hue_bands": [
            # Warm foliage rather than acid green, matching halide-warm's
            # treatment of the same problem.
            {"center": 100, "width": 55, "sat": 0.90, "shift": -6, "lum": 1.0},
            # Keep sky blue from washing to grey under the warm cast.
            {"center": 205, "width": 50, "sat": 1.08, "shift": 0, "lum": 1.0},
        ],
    },

    "blue-hour": {
        "title": "Blue Hour",
        "description": "Cool dusk film look for log footage. Deep blue base, warm accent highlights.",
        "is_log_conversion": True,
        "log_input": True,

        "exposure": -0.03,
        "temp": -0.15,
        "tint": 0.03,

        "tone": {"contrast": 7.0, "pivot": 0.70, "toe": 1.05, "shoulder": 0.85},

        "channel_gamma": {"r": 0.97, "g": 1.00, "b": 1.05},
        "black_lift": 0.006,
        "white_point": 0.985,

        "split_tone": {
            "shadows": "#2d3c52",
            "highlights": "#ffce9c",
            "balance": 0.50,
            "strength": 0.14,
        },

        "saturation": 1.12,
        "skin_protect": 0.50,

        "hue_bands": [
            # The dusk sky/shadow blue, richer and slightly toward violet.
            {"center": 215, "width": 55, "sat": 1.20, "shift": -4, "lum": 0.95},
            # Sodium/warm practicals: lifted, not saturated further, so they
            # stay light sources against the cool base rather than blowing out.
            {"center": 45, "width": 30, "sat": 1.00, "shift": 4, "lum": 1.0},
        ],
    },

    # ------------------------------------------------------------------
    # Portrait collection. These expect display-referred Rec.709 input and
    # protect warm skin hues while shaping the surrounding scene.
    # ------------------------------------------------------------------
    "skin-neutral": {
        "title": "Skin Neutral",
        "description": "Balanced portrait finish with natural skin and gentle highlight rolloff.",
        "category": "portrait",
        "is_log_conversion": False,
        "temp": 0.02,
        "tint": 0.02,
        "tone": {"contrast": 6.45, "pivot": 0.700, "toe": 0.96, "shoulder": 0.82},
        "channel_gamma": {"r": 0.995, "g": 1.00, "b": 1.01},
        "black_lift": 0.008,
        "white_point": 0.985,
        "saturation": 1.01,
        "skin_protect": 0.85,
        "hue_bands": [
            {"center": 25, "width": 35, "sat": 0.98, "shift": 0, "lum": 1.01},
            {"center": 115, "width": 50, "sat": 0.94, "shift": -2, "lum": 1.00},
        ],
    },

    "warm-window": {
        "title": "Warm Window",
        "description": "Soft daylight portrait with warm mids, creamy highlights, and quiet shadows.",
        "category": "portrait",
        "is_log_conversion": False,
        "temp": 0.11,
        "tint": 0.03,
        "tone": {"contrast": 6.25, "pivot": 0.708, "toe": 0.90, "shoulder": 0.74},
        "channel_gamma": {"r": 0.985, "g": 1.00, "b": 1.035},
        "black_lift": 0.012,
        "white_point": 0.975,
        "split_tone": {
            "shadows": "#465568",
            "highlights": "#ffe7c7",
            "balance": 0.54,
            "strength": 0.075,
        },
        "saturation": 1.03,
        "skin_protect": 0.82,
        "hue_bands": [
            {"center": 25, "width": 38, "sat": 0.98, "shift": -1, "lum": 1.015},
            {"center": 112, "width": 55, "sat": 0.86, "shift": -6, "lum": 0.99},
        ],
    },

    "rose-editorial": {
        "title": "Rosé Editorial",
        "description": "Polished editorial portrait with restrained rose warmth and controlled reds.",
        "category": "portrait",
        "is_log_conversion": False,
        "temp": 0.03,
        "tint": 0.085,
        "tone": {"contrast": 6.85, "pivot": 0.702, "toe": 1.00, "shoulder": 0.80},
        "channel_gamma": {"r": 0.985, "g": 1.01, "b": 1.015},
        "black_lift": 0.006,
        "white_point": 0.985,
        "split_tone": {
            "shadows": "#4b5060",
            "highlights": "#f3c5c0",
            "balance": 0.58,
            "strength": 0.065,
        },
        "saturation": 1.035,
        "skin_protect": 0.88,
        "hue_bands": [
            {"center": 5, "width": 30, "sat": 0.90, "shift": 2, "lum": 0.995},
            {"center": 27, "width": 36, "sat": 0.98, "shift": -2, "lum": 1.01},
            {"center": 115, "width": 48, "sat": 0.82, "shift": 0, "lum": 0.99},
        ],
    },

    "afterlight-portrait": {
        "title": "Afterlight Portrait",
        "description": "Low-light portrait finish with open skin, controlled practicals, and readable shadows.",
        "category": "portrait",
        "is_log_conversion": False,
        "exposure": 0.10,
        "temp": 0.055,
        "tint": 0.025,
        "tone": {"contrast": 6.55, "pivot": 0.690, "toe": 0.86, "shoulder": 0.70},
        "channel_gamma": {"r": 0.99, "g": 1.00, "b": 1.025},
        "black_lift": 0.010,
        "white_point": 0.965,
        "split_tone": {
            "shadows": "#344858",
            "highlights": "#ffd1a6",
            "balance": 0.48,
            "strength": 0.06,
        },
        "saturation": 0.96,
        "skin_protect": 0.84,
        "hue_bands": [
            {"center": 12, "width": 34, "sat": 0.87, "shift": 1, "lum": 1.00},
            {"center": 28, "width": 35, "sat": 0.96, "shift": -1, "lum": 1.025},
            {"center": 235, "width": 70, "sat": 0.88, "shift": -3, "lum": 0.98},
            {"center": 305, "width": 45, "sat": 0.90, "shift": 0, "lum": 0.99},
        ],
    },

    "kinetic-flare": {
        "title": "Kinetic Flare",
        "description": "Vivid warm 35mm film look for log footage. Log-input sibling of Amber Kinetic.",
        "is_log_conversion": True,
        "log_input": True,

        "exposure": -0.04,
        "temp": 0.24,
        "tint": -0.05,

        "tone": {"contrast": 7.6, "pivot": 0.702, "toe": 1.15, "shoulder": 0.72},

        "channel_gamma": {"r": 0.95, "g": 1.00, "b": 1.08},
        "black_lift": 0.010,
        "white_point": 0.985,

        "split_tone": {
            "shadows": "#3c4638",
            "highlights": "#ffc47e",
            "balance": 0.50,
            "strength": 0.15,
        },

        "saturation": 1.28,
        "skin_protect": 0.65,

        "hue_bands": [
            {"center": 20, "width": 42, "sat": 1.20, "shift": 2, "lum": 1.0},
            {"center": 195, "width": 50, "sat": 1.12, "shift": -4, "lum": 1.0},
            {"center": 120, "width": 42, "sat": 0.86, "shift": 6, "lum": 1.0},
        ],
    },
}
