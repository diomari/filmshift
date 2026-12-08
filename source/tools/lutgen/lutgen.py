#!/usr/bin/env python3
"""
Filmshift LUT generator.

Turns the look definitions in looks.py into .cube files Filmshift can import,
and renders before/after comparisons so you can iterate on the maths in seconds
instead of building, installing and exporting.

    scripts/lutgen.sh                    # all looks
    scripts/lutgen.sh halide-warm        # one look
    scripts/lutgen.sh --size 65          # finer grid
    scripts/lutgen.sh --selftest         # verify the writer/sampler

The previews are rendered by SAMPLING THE WRITTEN .cube FILE, not by running
the look maths over the image. That is deliberate: it means the contact sheet
shows the 33-grid quantisation and trilinear interpolation the shader will
actually do, so a look that falls apart at grid resolution falls apart here too.

See looks.py for the parameters. This file is the engine; you rarely need it.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

# looks.py is edited constantly, and CPython invalidates its bytecode cache on
# (mtime, size). Tweaking 0.72 to 0.85 changes neither if the edit lands in the
# same second as the last run — so the stale .pyc is reused and the change
# silently does not apply. That cost real time here: the same look measured two
# different values on consecutive runs.
sys.dont_write_bytecode = True

ROOT = Path(__file__).resolve().parents[2]
LUT_DIR = ROOT / "assets" / "luts"
PREVIEW_DIR = ROOT / "assets" / "lut-previews"
REFERENCE = ROOT / "assets" / "preview.jpg"

# Bundled into the APK and graded on-device to draw the LUT shelf thumbnails.
# 192x128 is 2x the 96x64dp chip, which is enough on a 3x screen once it is
# scaled down, and small enough that grading nine of them at launch is cheap.
THUMB_SOURCE = ROOT / "assets" / "lut-thumb-source.jpg"
THUMB_SIZE = (192, 128)

# Rec.709 luma. The shader uses the same coefficients; keep them in step.
LUMA = np.array([0.2126, 0.7152, 0.0722], dtype=np.float32)

# The log encoding the tone curve works in. 16 stops from 2^-10 to 2^6, which
# comfortably brackets anything an 8-bit Rec.709 source can hold. Mid-grey
# (0.18 linear) lands at 0.470 — the default pivot in looks.py.
LOG_MIN_EV, LOG_MAX_EV = -10.0, 6.0

# Where linear 1.0 — diffuse white — sits in that encoding. The tone curve
# normalises against this, not against the top of the range.
LOG_WHITE = (0.0 - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV)

# Scene 18% grey. toe/shoulder split here, which is what a colourist means by
# "shadows" and "highlights" — not wherever the curve's inflection happens to sit.
LOG_GREY = (np.log2(0.18) - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV)

PIPELINE = (
    "exposure -> white balance -> tone curve -> channel gamma -> levels "
    "-> split tone -> hue bands -> saturation -> monochrome"
)


# --------------------------------------------------------------------------
# transfer functions
# --------------------------------------------------------------------------

def srgb_to_linear(x: np.ndarray) -> np.ndarray:
    x = np.clip(x, 0.0, 1.0)
    return np.where(x <= 0.04045, x / 12.92, ((x + 0.055) / 1.055) ** 2.4)


def linear_to_srgb(x: np.ndarray) -> np.ndarray:
    x = np.clip(x, 0.0, None)
    return np.where(x <= 0.0031308, x * 12.92, 1.055 * (x ** (1 / 2.4)) - 0.055)


def generic_log_to_linear(code: np.ndarray) -> np.ndarray:
    """Approximate decode for an unspecified 'flat'/log profile: treats the
    incoming code value as sitting in the same 16-stop log2 encoding the tone
    curve already works in (LOG_MIN_EV..LOG_MAX_EV) and inverts it back to
    scene-linear. Not curve-accurate to any specific camera (S-Log3, V-Log,
    etc. each differ) — a shape-reasonable approximation for footage tagged
    simply "log" with no known curve. See docs/superpowers/specs/
    2026-08-07-log-input-luts-design.md §3 for why this tradeoff was chosen."""
    return 2.0 ** (LOG_MIN_EV + np.clip(code, 0.0, 1.0) * (LOG_MAX_EV - LOG_MIN_EV))


def generic_linear_to_log(linear: np.ndarray) -> np.ndarray:
    """Inverse of generic_log_to_linear. Used to simulate a log-encoded frame
    from a normal (already display-referred) reference photo, for preview
    purposes only — see the preview loop in main()."""
    ev = np.log2(np.maximum(linear, 2.0 ** LOG_MIN_EV))
    return np.clip((ev - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV), 0.0, 1.0)


# --------------------------------------------------------------------------
# hue helpers (vectorised HSV, since neither numpy nor PIL does it on arrays)
# --------------------------------------------------------------------------

def rgb_to_hsv(rgb: np.ndarray) -> np.ndarray:
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    mx = rgb.max(-1)
    mn = rgb.min(-1)
    d = mx - mn
    safe = np.where(d == 0, 1.0, d)

    h = np.select(
        [d == 0, mx == r, mx == g],
        [0.0, ((g - b) / safe) % 6.0, ((b - r) / safe) + 2.0],
        default=((r - g) / safe) + 4.0,
    ) * 60.0
    s = np.where(mx == 0, 0.0, d / np.where(mx == 0, 1.0, mx))
    return np.stack([h, s, mx], -1)


def hsv_to_rgb(hsv: np.ndarray) -> np.ndarray:
    h, s, v = hsv[..., 0] % 360.0, hsv[..., 1], hsv[..., 2]
    c = v * s
    x = c * (1 - np.abs((h / 60.0) % 2 - 1))
    m = v - c
    z = np.zeros_like(h)
    seg = (h / 60.0).astype(np.int32) % 6
    r = np.select([seg == 0, seg == 1, seg == 2, seg == 3, seg == 4], [c, x, z, z, x], default=c)
    g = np.select([seg == 0, seg == 1, seg == 2, seg == 3, seg == 4], [x, c, c, x, z], default=z)
    b = np.select([seg == 0, seg == 1, seg == 2, seg == 3, seg == 4], [z, z, x, c, c], default=x)
    return np.stack([r + m, g + m, b + m], -1)


def hue_weight(hue: np.ndarray, center: float, width: float) -> np.ndarray:
    """Smooth 0..1 falloff around a hue, correct across the 0/360 wrap."""
    d = np.abs((hue - center + 180.0) % 360.0 - 180.0)
    t = np.clip(1.0 - d / max(width, 1e-6), 0.0, 1.0)
    return t * t * (3 - 2 * t)          # smoothstep


def hex_to_rgb(s: str) -> np.ndarray:
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) / 255.0 for i in (0, 2, 4)], dtype=np.float32)


# --------------------------------------------------------------------------
# the look
# --------------------------------------------------------------------------

def s_curve(L: np.ndarray, contrast: float, pivot: float,
            toe: float, shoulder: float) -> np.ndarray:
    """
    Filmic S in log space: a logistic with independent steepness either side of
    the pivot, renormalised so diffuse white lands on 1.0.

    A logistic is used rather than a piecewise power curve because it has no
    corner at the pivot and its shoulder is asymptotic — highlights compress
    forever instead of clipping to a hard edge, which is the single most
    film-like property of the whole transform.

    The normalisation anchor is LOG_WHITE (linear 1.0), NOT the top of the log
    range. Anchoring at the top spends six stops of specular headroom that
    8-bit Rec.709 input cannot contain, and the visible result is that peak
    white renders as a dull 0.84 grey and the whole image looks hazy.

    toe/shoulder split at LOG_GREY rather than at `pivot`. The pivot that best
    matches a neutral rendering sits at ~0.615, well above mid-grey, so
    splitting there would have given `shoulder` almost nothing to act on while
    `toe` silently controlled the entire image. Steepness is interpolated
    across grey rather than switched, so the curve stays smooth — a hard switch
    puts a visible contour through every gradient near mid-tone.
    """
    k_lo, k_hi = contrast * toe, contrast * shoulder
    t = np.clip((L - (LOG_GREY - 0.10)) / 0.20, 0.0, 1.0)
    w = t * t * (3 - 2 * t)
    k = k_lo + (k_hi - k_lo) * w

    y = 1.0 / (1.0 + np.exp(-k * (L - pivot)))
    lo = 1.0 / (1.0 + np.exp(-k_lo * (0.0 - pivot)))
    hi = 1.0 / (1.0 + np.exp(-k_hi * (LOG_WHITE - pivot)))
    return (y - lo) / max(hi - lo, 1e-6)


def apply_look(rgb: np.ndarray, look: dict) -> np.ndarray:
    """
    rgb in, rgb out, both display-referred Rec.709 in 0..1 — the same domain the
    shader samples the LUT in, so no encode/decode mismatch can creep in between
    this and the device.
    """
    out = rgb.astype(np.float32)

    # -- scene-linear stages ------------------------------------------------
    # log_input looks receive log-encoded code values, not gamma-encoded ones
    # — see generic_log_to_linear's docstring for the accepted approximation.
    if look.get("log_input"):
        lin = generic_log_to_linear(out)
    else:
        lin = srgb_to_linear(out)

    ev = float(look.get("exposure", 0.0))
    if ev:
        lin = lin * (2.0 ** ev)

    temp = float(look.get("temp", 0.0))
    tint = float(look.get("tint", 0.0))
    if temp or tint:
        gains = np.array([
            1.0 + 0.22 * temp,
            1.0 + 0.10 * tint * -1.0 + 0.02 * temp,
            1.0 - 0.22 * temp + 0.10 * tint,
        ], dtype=np.float32)
        lin = lin * gains

    # -- tone curve, in log ------------------------------------------------
    tone = look.get("tone")
    if tone:
        ev_img = np.log2(np.maximum(lin, 2.0 ** LOG_MIN_EV))
        L = np.clip((ev_img - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV), 0.0, 1.0)
        out = s_curve(
            L,
            float(tone.get("contrast", 6.0)),
            float(tone.get("pivot", 0.47)),
            float(tone.get("toe", 1.0)),
            float(tone.get("shoulder", 1.0)),
        )
    else:
        out = linear_to_srgb(lin)

    # -- display-referred stages -------------------------------------------
    cg = look.get("channel_gamma")
    if cg:
        g = np.array([cg.get("r", 1.0), cg.get("g", 1.0), cg.get("b", 1.0)], dtype=np.float32)
        out = np.clip(out, 0.0, 1.0) ** g

    black = float(look.get("black_lift", 0.0))
    white = float(look.get("white_point", 1.0))
    if black or white != 1.0:
        out = black + out * (white - black)

    st = look.get("split_tone")
    mono = look.get("monochrome")

    def split_tone(x):
        strength = float(st["strength"])
        balance = float(st.get("balance", 0.5))
        luma = (x * LUMA).sum(-1, keepdims=True)
        # Only the hue of each colour is used; its brightness is normalised
        # away so picking a darker shadow swatch tints rather than darkens.
        def hue_only(h):
            c = hex_to_rgb(h)
            return c / max(c.mean(), 1e-6) * 0.5
        t = np.clip((luma - balance) * 2.0 + 0.5, 0.0, 1.0)
        w_hi = t * t * (3 - 2 * t)
        w_sh = 1.0 - w_hi
        return x + strength * (
            w_sh * (hue_only(st.get("shadows", "#808080")) - 0.5) * 2.0
            + w_hi * (hue_only(st.get("highlights", "#808080")) - 0.5) * 2.0
        )

    toning = bool(st) and bool(float(st.get("strength", 0.0)) if st else 0.0)
    # On a monochrome look, split toning runs AFTER the conversion — otherwise
    # the mono mix erases it and the shadows/highlights keys do nothing at all.
    # This is also what toning means for a black-and-white print: you tone the
    # print, you don't tone the negative.
    if toning and not mono:
        out = split_tone(out)

    bands = look.get("hue_bands") or []
    skin = float(look.get("skin_protect", 0.0))
    sat = float(look.get("saturation", 1.0))

    if bands or sat != 1.0:
        clamped = np.clip(out, 0.0, 1.0)
        hsv = rgb_to_hsv(clamped)
        h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]

        # Hue is unstable near the neutral axis — at r == g == b it is undefined,
        # and a pixel crossing that axis flips hue by 180 degrees in one step. An
        # ungated band therefore switches on discontinuously, putting a hard edge
        # through every near-grey gradient: the mono look stepped 25 code values
        # at the crossing before this gate existed.
        #
        # Gating on the ORIGINAL saturation, not the running one, so a band that
        # desaturates cannot shrink the gate for the bands after it.
        #
        # The 0.30 width is set by the LUT grid, not by taste. One grid step on a
        # 33-cube moves saturation by roughly 0.06 near the neutral axis, so a
        # gate narrower than that goes from off to on between two adjacent
        # samples and the grid simply cannot represent the ramp — it stores the
        # step instead. At 0.30 the transition spans about five cells. This is
        # why the previews sample the written .cube rather than the maths: a
        # continuous check called this smooth while the actual file had a
        # 21-code cliff in it.
        s0 = s.copy()
        gate = np.clip(s0 / 0.30, 0.0, 1.0)
        gate = gate * gate * (3 - 2 * gate)

        for band in bands:
            w = hue_weight(h, float(band.get("center", 0.0)), float(band.get("width", 40.0))) * gate
            s = s * (1.0 + w * (float(band.get("sat", 1.0)) - 1.0))
            v = v * (1.0 + w * (float(band.get("lum", 1.0)) - 1.0))
            h = h + w * float(band.get("shift", 0.0))

        if sat != 1.0:
            # Skin sits around 25 deg. Scaling the global saturation move down
            # there — rather than saturating and then pulling skin back — keeps
            # faces off the boundary where a global grade starts to look plastic.
            #
            # Gated by the same saturation ramp as the bands, and for the same
            # reason: this is a hue-dependent modulation, so near the neutral
            # axis it switches on and off across a hue flip. A near-grey pixel
            # is not skin, so fading it out costs nothing. The effect is small
            # — a few hundredths of a code — but the asymmetry of gating one
            # hue-dependent stage and not the other is not worth keeping.
            protect = hue_weight(h, 25.0, 40.0) * np.clip(skin, 0.0, 1.0) * gate
            s = s * (1.0 + (sat - 1.0) * (1.0 - protect))

        out = hsv_to_rgb(np.stack([h, np.clip(s, 0.0, 1.0), v], -1))

    if mono:
        # A weighted channel mix, not saturation: 0. Zeroing saturation in HSV
        # leaves max(r,g,b), which renders a red shirt and a blue sky as the
        # same grey. Weights are what a colour filter over the lens did — heavy
        # red darkens skies, heavy green favours skin.
        w = np.array([mono.get("r", 0.299), mono.get("g", 0.587), mono.get("b", 0.114)],
                     dtype=np.float32)
        w = w / max(w.sum(), 1e-6)
        grey = (np.clip(out, 0.0, 1.0) * w).sum(-1, keepdims=True)
        out = np.repeat(grey, 3, axis=-1)
        if toning:
            out = split_tone(out)

    return np.clip(out, 0.0, 1.0)


# --------------------------------------------------------------------------
# .cube I/O
# --------------------------------------------------------------------------

def identity_grid(size: int) -> np.ndarray:
    """(size**3, 3) with RED VARYING FASTEST — the .cube spec order, and what
    CubeParser/the shader assume. Getting this backwards swaps R and B and is
    the single easiest way to produce a plausible-looking wrong LUT."""
    axis = np.linspace(0.0, 1.0, size, dtype=np.float32)
    b, g, r = np.meshgrid(axis, axis, axis, indexing="ij")
    return np.stack([r, g, b], -1).reshape(-1, 3)


def write_cube(path: Path, name: str, look: dict, size: int) -> np.ndarray:
    grid = apply_look(identity_grid(size), look)
    lines = [
        f'TITLE "{look.get("title", name)}"',
        f'# {look.get("description", "")}',
        "# Generated by tools/lutgen — edit tools/lutgen/looks.py, not this file.",
        "# Original work. Not derived from, or a copy of, any licensed film stock.",
        f"# pipeline: {PIPELINE}",
        # Read by LutClassifier, which otherwise has to guess from the mid-grey
        # shift — and a contrasty creative look shifts mid-grey as much as a log
        # conversion does. Two of these looks were misread as log conversions
        # before this line existed. Parsers ignore comments, so it is inert
        # anywhere else.
        f"# FILMSHIFT_LOG_CONVERSION {str(bool(look.get('is_log_conversion', False))).lower()}",
        f"# FILMSHIFT_CATEGORY {look.get('category', 'standard')}",
        f"LUT_3D_SIZE {size}",
        "DOMAIN_MIN 0.0 0.0 0.0",
        "DOMAIN_MAX 1.0 1.0 1.0",
    ]
    # 4 decimals, not 6. The engine uploads LUTs as GL_RGB16F, and half-float
    # carries about 3 decimal digits — so the last two digits of a %.6f file are
    # discarded before the shader ever samples them. They are not free: six
    # 33-cube LUTs cost 2.12 MB in the APK at %.6f against 5.9 MB for the whole
    # release build. Quantisation here is 0.0001, still 39x finer than the
    # 1/255 the output format can express.
    lines += [f"{r:.4f} {g:.4f} {b:.4f}" for r, g, b in grid]
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n")
    return grid


def read_cube(path: Path) -> tuple[int, np.ndarray]:
    """Deliberately re-reads from disk rather than reusing the in-memory grid,
    so the previews exercise the file that will actually be imported."""
    size, values = -1, []
    for raw in path.read_text().splitlines():
        line = raw.lstrip("﻿").strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("LUT_1D_SIZE"):
            raise SystemExit(f"{path}: 1D LUT — Filmshift only accepts 3D .cube")
        if line.startswith("LUT_3D_SIZE"):
            size = int(line.split()[1])
        elif line.startswith(("TITLE", "DOMAIN_MIN", "DOMAIN_MAX")):
            continue
        else:
            values.append([float(v) for v in line.split()])
    if not 2 <= size <= 129:
        raise SystemExit(f"{path}: unsupported LUT_3D_SIZE {size}")
    arr = np.asarray(values, dtype=np.float32)
    if arr.shape != (size ** 3, 3):
        raise SystemExit(f"{path}: expected {size ** 3} rows, found {arr.shape[0]}")
    return size, arr


def sample_cube(img: np.ndarray, size: int, table: np.ndarray) -> np.ndarray:
    """Trilinear interpolation, matching the sampler3D lookup in the shader."""
    lut = table.reshape(size, size, size, 3)      # [b][g][r] — red fastest
    x = np.clip(img, 0.0, 1.0) * (size - 1)
    i0 = np.floor(x).astype(np.int32).clip(0, size - 2)
    f = x - i0
    r0, g0, b0 = i0[..., 0], i0[..., 1], i0[..., 2]
    fr, fg, fb = f[..., 0:1], f[..., 1:2], f[..., 2:3]

    def at(dr, dg, db):
        return lut[b0 + db, g0 + dg, r0 + dr]

    c00 = at(0, 0, 0) * (1 - fr) + at(1, 0, 0) * fr
    c10 = at(0, 1, 0) * (1 - fr) + at(1, 1, 0) * fr
    c01 = at(0, 0, 1) * (1 - fr) + at(1, 0, 1) * fr
    c11 = at(0, 1, 1) * (1 - fr) + at(1, 1, 1) * fr
    c0 = c00 * (1 - fg) + c10 * fg
    c1 = c01 * (1 - fg) + c11 * fg
    return c0 * (1 - fb) + c1 * fb


# --------------------------------------------------------------------------
# previews
# --------------------------------------------------------------------------

def load_reference(max_width: int) -> np.ndarray:
    if not REFERENCE.exists():
        raise SystemExit(f"reference image not found: {REFERENCE}")
    im = Image.open(REFERENCE).convert("RGB")
    if im.width > max_width:
        im = im.resize((max_width, round(im.height * max_width / im.width)), Image.LANCZOS)
    return np.asarray(im, dtype=np.float32) / 255.0


def to_image(arr: np.ndarray) -> Image.Image:
    return Image.fromarray((np.clip(arr, 0, 1) * 255.0 + 0.5).astype(np.uint8))


def font(size: int) -> ImageFont.FreeTypeFont:
    for p in ("/System/Library/Fonts/SFNS.ttf",
              "/System/Library/Fonts/Helvetica.ttc",
              "/Library/Fonts/Arial.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except OSError:
            continue
    return ImageFont.load_default()


def label(im: Image.Image, text: str, sub: str = "") -> Image.Image:
    bar = max(28, im.width // 22)
    out = Image.new("RGB", (im.width, im.height + bar), (17, 17, 19))
    out.paste(im, (0, 0))
    d = ImageDraw.Draw(out)
    pad = bar // 5
    d.text((pad, im.height + pad // 2), text, font=font(int(bar * 0.52)), fill=(240, 240, 240))
    if sub:
        w = d.textlength(text, font=font(int(bar * 0.52)))
        d.text((pad + w + bar // 2, im.height + pad // 2 + 2), sub,
               font=font(int(bar * 0.40)), fill=(140, 140, 145))
    return out


def split_compare(before: np.ndarray, after: np.ndarray, name: str, title: str,
                   before_label: str = "ORIGINAL") -> Image.Image:
    """Single frame, wiped down the middle — the only honest way to judge a
    grade, because two images side by side let the eye adapt between them."""
    h, w = before.shape[:2]
    joined = np.concatenate([before[:, : w // 2], after[:, w // 2:]], axis=1)
    im = to_image(joined)
    d = ImageDraw.Draw(im)
    d.line([(w // 2, 0), (w // 2, h)], fill=(255, 255, 255), width=2)
    f = font(max(14, w // 45))
    d.text((w // 2 - 10 - d.textlength(before_label, font=f), 12), before_label, font=f, fill=(255, 255, 255))
    d.text((w // 2 + 12, 12), title.upper(), font=f, fill=(255, 255, 255))
    return label(im, title, f"{name}.cube")


def contact_sheet(original: np.ndarray, graded: list[tuple[str, dict, np.ndarray]]) -> Image.Image:
    tiles = [label(to_image(original), "Original", "no LUT")]
    tiles += [label(to_image(img), look.get("title", name), name) for name, look, img in graded]

    cols = 2 if len(tiles) > 2 else len(tiles)
    rows = (len(tiles) + cols - 1) // cols
    tw, th = tiles[0].width, tiles[0].height
    gap = 12
    sheet = Image.new("RGB",
                      (cols * tw + gap * (cols + 1), rows * th + gap * (rows + 1)),
                      (17, 17, 19))
    for i, t in enumerate(tiles):
        x = gap + (i % cols) * (tw + gap)
        y = gap + (i // cols) * (th + gap)
        sheet.paste(t, (x, y))
    return sheet


# --------------------------------------------------------------------------
# selftest
# --------------------------------------------------------------------------

def selftest(size: int) -> int:
    """
    Guards the two things that fail silently: grid ordering and interpolation.

    An identity LUT must return the image unchanged. If red and blue were
    swapped in either the writer or the sampler the round trip would still
    *look* like a plausible LUT, so only a numeric check catches it.
    """
    tmp = PREVIEW_DIR / ".selftest-identity.cube"
    write_cube(tmp, "identity", {"title": "Identity"}, size)
    n, table = read_cube(tmp)
    tmp.unlink()

    img = load_reference(320)
    err = np.abs(sample_cube(img, n, table) - img).max()
    print(f"identity round trip, size {n}: max error {err:.6f}")

    # A deliberately asymmetric probe: if the axes were transposed anywhere,
    # this lands on the wrong corner of the cube.
    probe = np.array([[[0.9, 0.2, 0.1]]], dtype=np.float32)
    got = sample_cube(probe, n, table)[0, 0]
    print(f"asymmetric probe: {probe[0, 0]} -> {got}")

    ok = err < 1e-3 and np.abs(got - probe[0, 0]).max() < 1e-3

    # New: the generic log decode/encode must be inverses of each other across
    # the working range, or every log_input look built on them is silently
    # wrong. Swept, not a single point, since a curve can be exact at one code
    # and drift elsewhere.
    log_sweep = np.linspace(0.0, 1.0, 2048, dtype=np.float32)
    round_trip = generic_linear_to_log(generic_log_to_linear(log_sweep))
    log_err = np.abs(round_trip - log_sweep).max()
    print(f"generic log round trip: max error {log_err:.6f}")
    ok = ok and log_err < 1e-4

    # A log_input look with every other stage neutral must reproduce the
    # ordinary linear_to_srgb(0.18) mid-grey exactly (to float precision),
    # since LOG_GREY is defined as log2(0.18) normalised into this same
    # encoding — this is a deterministic, self-validating check, not a
    # recorded golden value.
    grey_code = np.array([[LOG_GREY, LOG_GREY, LOG_GREY]], dtype=np.float32)
    decoded = apply_look(grey_code, {"log_input": True})[0]
    expected = linear_to_srgb(np.array([0.18, 0.18, 0.18], dtype=np.float32))
    grey_err = float(np.abs(decoded - expected).max())
    print(f"log_input mid-grey sanity: {decoded.tolist()} vs {expected.tolist()} (err {grey_err:.6f})")
    ok = ok and grey_err < 1e-3

    # The tone curve interpolates its steepness across mid-grey, and hue_bands
    # run after split_tone — so they act on a hue split_tone just introduced.
    # Either can fold the response back on itself. A non-monotonic LUT inverts
    # detail in a narrow band, which is subtle enough to ship by accident.
    #
    # The threshold is one 8-bit code value, not zero. Sub-code reversals are
    # smaller than the quantisation of both the output format and the LUT grid
    # itself, so failing on them would only train someone to lower the bar.
    # Swept per channel as well as neutral. A neutral ramp alone holds hue
    # constant, so it cannot see hue-band artefacts at all — the mono look had
    # a 25-code step on its blue axis while its grey ramp was perfectly smooth.
    #
    # Measured on the swept channel's OWN output, not on luma. Luma looked like
    # the obvious choice and is wrong: saturating a blue pulls red and green
    # down, and luma is 92% red and green, so every saturated look showed a
    # large "reversal" that was simply saturation working correctly. Chrome
    # Sunset read 11 codes that way with nothing wrong with it. Sweeping an
    # input channel must raise that channel's output monotonically whatever the
    # saturation does, so a dip there is a real fold. On the current set this
    # separates cleanly: every healthy look scores 0.00 and the mono look's
    # known banding bug scores 7.95.
    tolerance = 1.0 / 255.0
    from looks import LOOKS
    t = np.linspace(0, 1, 1024, dtype=np.float32)
    half = np.full(1024, 0.5, dtype=np.float32)
    ramps = {
        "neutral": (np.stack([t, t, t], -1), None),
        "red": (np.stack([t, half, half], -1), 0),
        "green": (np.stack([half, t, half], -1), 1),
        "blue": (np.stack([half, half, t], -1), 2),
    }

    def dip(sweep, channel):
        """Worst downward step, in 0..1. `channel` None means all three."""
        cols = range(3) if channel is None else [channel]
        return max(-min(np.diff(sweep[..., c]).min(), 0.0) for c in cols)
    # And measured on the GRID as well as continuously, because the grid is what
    # ships. A ramp sampled at 1024 points calls a steep transition smooth; the
    # 33-cube stores the same transition as a cliff between two cells. That gap
    # hid a 21-code step that a continuous check reported as 0.9 codes.
    #
    # Grid dips get a looser bound: trilinear interpolation between cells is
    # exactly what smooths them on device, so a few codes between adjacent
    # samples is normal. 4/255 is where banding starts to be visible in a
    # gradient.
    grid_tolerance = 4.0 / 255.0
    grid = identity_grid(size).reshape(size, size, size, 3)
    mid = size // 2

    for name, look in LOOKS.items():
        worst, where = 0.0, ""
        for axis, (ramp, channel) in ramps.items():
            d = dip(apply_look(ramp, look), channel)
            if d > worst:
                worst, where = d, axis

        g = apply_look(grid, look)
        sweeps = {
            "red": (g[mid, mid, :], 0),
            "green": (g[mid, :, mid], 1),
            "blue": (g[:, mid, mid], 2),
        }
        g_worst, g_where = 0.0, ""
        for axis, (sweep, channel) in sweeps.items():
            d = dip(sweep, channel)
            if d > g_worst:
                g_worst, g_where = d, axis

        bad = worst > tolerance or g_worst > grid_tolerance
        print(f"{name}: {'REVERSES' if bad else 'ok'} — "
              f"smooth {worst * 255:.2f}/255 on {where or 'none'}, "
              f"grid {g_worst * 255:.2f}/255 on {g_where or 'none'}")
        ok = ok and not bad

    print("PASS" if ok else "FAIL")
    return 0 if ok else 1


# --------------------------------------------------------------------------

def main() -> int:
    ap = argparse.ArgumentParser(description="Generate Filmshift .cube LUTs and previews.")
    ap.add_argument("names", nargs="*", help="look names from looks.py (default: all)")
    ap.add_argument("--size", type=int, default=33,
                    help="LUT grid size, 2..129. 33 is standard; 65 is finer but 8x the file")
    ap.add_argument("--width", type=int, default=760, help="preview width in px")
    ap.add_argument("--no-preview", action="store_true", help="write .cube files only")
    ap.add_argument("--selftest", action="store_true", help="verify writer + sampler, then exit")
    args = ap.parse_args()

    sys.path.insert(0, str(Path(__file__).parent))
    from looks import LOOKS

    if args.selftest:
        return selftest(args.size)

    if not 2 <= args.size <= 129:
        raise SystemExit("--size must be between 2 and 129 (CubeParser's limit)")

    names = args.names or list(LOOKS)
    unknown = [n for n in names if n not in LOOKS]
    if unknown:
        raise SystemExit(f"unknown look(s): {', '.join(unknown)}\nknown: {', '.join(LOOKS)}")

    # Written every run, so the shelf thumbnails can never disagree with the
    # reference frame the contact sheet was judged on.
    if REFERENCE.exists():
        src = Image.open(REFERENCE).convert("RGB")
        src.resize(THUMB_SIZE, Image.LANCZOS).save(THUMB_SOURCE, quality=88)
        print(f"  {THUMB_SOURCE.relative_to(ROOT)}  ({THUMB_SIZE[0]}x{THUMB_SIZE[1]}, app shelf)")

    original = None if args.no_preview else load_reference(args.width)
    graded: list[tuple[str, dict, np.ndarray]] = []

    for name in names:
        look = LOOKS[name]
        path = LUT_DIR / f"{name}.cube"
        write_cube(path, name, look, args.size)
        print(f"  {path.relative_to(ROOT)}  ({args.size}^3)")

        if original is None:
            continue
        n, table = read_cube(path)
        # log_input looks expect log-encoded input, so the ordinary Rec.709
        # reference photo has to be converted into a simulated log-encoded
        # frame first — otherwise the preview samples the .cube with code
        # values it was never designed for and the result is meaningless.
        # This is a simulation, not a real log-camera frame.
        source = (
            generic_linear_to_log(srgb_to_linear(original))
            if look.get("log_input") else original
        )
        img = sample_cube(source, n, table)
        graded.append((name, look, img))

        PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
        out = PREVIEW_DIR / f"{name}.jpg"
        before_label = "SIMULATED LOG" if look.get("log_input") else "ORIGINAL"
        split_compare(source, img, name, look.get("title", name), before_label=before_label).save(out, quality=92)
        print(f"  {out.relative_to(ROOT)}")

    if graded:
        sheet = PREVIEW_DIR / "_contact-sheet.jpg"
        contact_sheet(original, graded).save(sheet, quality=92)
        print(f"\n  {sheet.relative_to(ROOT)}   <- open this one")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
