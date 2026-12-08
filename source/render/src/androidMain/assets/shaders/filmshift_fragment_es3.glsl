#version 300 es
precision highp float;
// ES 3.0 gives sampler3D no default precision — omitting this is a compile
// error on real drivers (S0032), even though desktop GL accepts it.
precision highp sampler3D;

uniform sampler2D uTexSampler;
uniform sampler3D uLut;

// --- bypass (tap-and-hold before/after) ---
uniform float uBypass;          // 1.0 = pass the source through untouched

// --- split-screen before/after compare ---
uniform int uSplitMode;         // 0 = none, 1 = vertical (left/right), 2 = horizontal (top/bottom)
uniform int uQuarterTurns;      // clip's own rotation downstream (CanvasShaderProgram) will apply, 0..3

// --- adjustments (applied BEFORE the LUT) ---
uniform float uExposure;        // stops
uniform float uContrast;        // -1..1, legacy flat contrast
uniform float uSaturation;      // -1..1, legacy flat saturation

// --- grade: the live port of tools/lutgen/looks.py (pre-LUT except split tone) ---
uniform float uGradeEnabled;    // 0 or 1 — skips the whole block when neutral
uniform float uToneEnabled;     // 0 or 1
uniform vec4  uTone;            // contrast, pivot, toe, shoulder
uniform vec2  uWhiteBalance;    // temp (-1 cool .. +1 warm), tint (-1 green .. +1 magenta)
uniform vec3  uChannelGamma;    // per-channel midtone gamma
uniform float uGradeSaturation; // -1..1, global saturation inside the live grade
uniform float uVibrance;        // -1..1, 0 = unchanged
uniform float uSkinProtect;     // 0..1, holds saturation near 25 degrees steady

// Hue bands, packed: xyzw = center (deg), width (deg), sat, hue shift (deg).
// Luminance rides in a second array rather than in a vec5 that does not exist.
const int MAX_HUE_BANDS = 4;
uniform int   uHueBandCount;
uniform vec4  uHueBands[MAX_HUE_BANDS];
uniform float uHueBandLum[MAX_HUE_BANDS];

// --- split tone (POST-LUT: you tone the print, not the negative) ---
uniform vec3  uSplitShadows;    // rgb 0..1; only the hue is used
uniform vec3  uSplitHighlights;
uniform float uSplitBalance;    // 0.5 neutral, lower pushes into shadows
uniform float uSplitStrength;   // 0 = off

// --- LUT ---
uniform float uLutEnabled;      // 0 or 1
uniform float uLutIntensity;    // 0..1
uniform float uLutSize;         // edge length in texels
uniform vec3  uLutDomainMin;
uniform vec3  uLutDomainMax;

// --- grain ---
uniform float uGrainIntensity;  // 0..1, 0 = off
uniform float uGrainSize;       // 1.0 fine 35mm .. 3.0 coarse 16mm
uniform float uRoughness;       // 0..1
uniform float uShadowWeight;
uniform float uHighlightWeight;
uniform vec2  uOutputSize;      // PIXELS. Grain must be resolution-independent.
uniform float uFrameSeed;       // derived from presentation timestamp, not a counter

// --- mist/diffusion black lift (cheap: no new GL pass, always-present shader) ---
uniform float uBlackLift;       // 0..1, raises the shadow floor

in vec2 vTexSamplingCoord;
out vec4 outColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

// The log encoding the tone curve works in — 16 stops, bracketing anything an
// 8-bit Rec.709 source can hold. Keep in step with the constants of the same
// name in lutgen.py; the two implementations are compared frame by frame.
const float LOG_MIN_EV = -10.0;
const float LOG_MAX_EV = 6.0;
// Where linear 1.0 (diffuse white) lands. The curve normalises against this,
// NOT the top of the range: anchoring at the top spends six stops of specular
// headroom the input cannot contain, and peak white renders as a dull grey.
const float LOG_WHITE = (0.0 - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV);
// Scene 18% grey (log2(0.18) = -2.4739312). toe/shoulder split here — what a
// colourist means by shadows and highlights — rather than wherever the curve's
// inflection happens to sit.
const float LOG_GREY = (-2.4739312 - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV);

float hash13(vec3 p) {
  p = fract(p * 0.1031);
  p += dot(p, p.zyx + 31.32);
  return fract((p.x + p.y) * p.z);
}

// Value noise with smooth interpolation — grain clumps, it is not per-pixel static.
float valueNoise(vec2 uv, float seed) {
  vec2 i = floor(uv);
  vec2 f = fract(uv);
  f = f * f * (3.0 - 2.0 * f);
  float a = hash13(vec3(i, seed));
  float b = hash13(vec3(i + vec2(1.0, 0.0), seed));
  float c = hash13(vec3(i + vec2(0.0, 1.0), seed));
  float d = hash13(vec3(i + vec2(1.0, 1.0), seed));
  return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// ---- transfer functions (lutgen.py: srgb_to_linear / linear_to_srgb) ----

vec3 srgbToLinear(vec3 x) {
  x = clamp(x, 0.0, 1.0);
  return mix(pow((x + 0.055) / 1.055, vec3(2.4)), x / 12.92, step(x, vec3(0.04045)));
}

vec3 linearToSrgb(vec3 x) {
  x = max(x, vec3(0.0));
  return mix(1.055 * pow(x, vec3(1.0 / 2.4)) - 0.055, x * 12.92, step(x, vec3(0.0031308)));
}

// ---- hue helpers (lutgen.py: rgb_to_hsv / hsv_to_rgb / hue_weight) ----

vec3 rgbToHsv(vec3 c) {
  float mx = max(c.r, max(c.g, c.b));
  float mn = min(c.r, min(c.g, c.b));
  float d = mx - mn;
  float safe = d == 0.0 ? 1.0 : d;
  float h;
  if (d == 0.0)       h = 0.0;
  else if (mx == c.r) h = mod((c.g - c.b) / safe, 6.0);
  else if (mx == c.g) h = (c.b - c.r) / safe + 2.0;
  else                h = (c.r - c.g) / safe + 4.0;
  return vec3(h * 60.0, mx == 0.0 ? 0.0 : d / mx, mx);
}

vec3 hsvToRgb(vec3 hsv) {
  float h = mod(hsv.x, 360.0);
  float c = hsv.z * hsv.y;
  float x = c * (1.0 - abs(mod(h / 60.0, 2.0) - 1.0));
  float m = hsv.z - c;
  vec3 rgb;
  if      (h <  60.0) rgb = vec3(c, x, 0.0);
  else if (h < 120.0) rgb = vec3(x, c, 0.0);
  else if (h < 180.0) rgb = vec3(0.0, c, x);
  else if (h < 240.0) rgb = vec3(0.0, x, c);
  else if (h < 300.0) rgb = vec3(x, 0.0, c);
  else                rgb = vec3(c, 0.0, x);
  return rgb + m;
}

/** Smooth 0..1 falloff around a hue, correct across the 0/360 wrap. */
float hueWeight(float hue, float center, float width) {
  float d = abs(mod(hue - center + 180.0, 360.0) - 180.0);
  float t = clamp(1.0 - d / max(width, 1e-6), 0.0, 1.0);
  return t * t * (3.0 - 2.0 * t);
}

/**
 * Filmic S in log space: a logistic with independent steepness either side of
 * the pivot, renormalised so diffuse white lands on 1.0. Straight port of
 * s_curve() in lutgen.py — see that docstring for why it is a logistic, and why
 * the toe/shoulder steepness is interpolated across grey rather than switched.
 */
vec3 sCurve(vec3 L, float contrast, float pivot, float toe, float shoulder) {
  float kLo = contrast * toe;
  float kHi = contrast * shoulder;
  vec3 t = clamp((L - (LOG_GREY - 0.10)) / 0.20, 0.0, 1.0);
  vec3 w = t * t * (3.0 - 2.0 * t);
  vec3 k = kLo + (kHi - kLo) * w;

  vec3 y = 1.0 / (1.0 + exp(-k * (L - pivot)));
  float lo = 1.0 / (1.0 + exp(-kLo * (0.0 - pivot)));
  float hi = 1.0 / (1.0 + exp(-kHi * (LOG_WHITE - pivot)));
  return (y - lo) / max(hi - lo, 1e-6);
}

/**
 * Only the hue of a split-tone colour is used; its brightness is normalised
 * away, so picking a darker shadow swatch tints rather than darkens.
 */
vec3 hueOnly(vec3 c) {
  return c / max((c.r + c.g + c.b) / 3.0, 1e-6) * 0.5;
}

// A 3D texture samples at texel centres; without this inset the outermost
// LUT entries are half a texel off and blacks/whites shift measurably.
vec3 lutLookup(vec3 c) {
  vec3 n = (c - uLutDomainMin) / max(uLutDomainMax - uLutDomainMin, vec3(1e-5));
  n = clamp(n, 0.0, 1.0);
  float scale = (uLutSize - 1.0) / uLutSize;
  float offset = 1.0 / (2.0 * uLutSize);
  return texture(uLut, n * scale + offset).rgb;
}

void main() {
  vec3 src = texture(uTexSampler, vTexSamplingCoord).rgb;
  vec3 col = src;

  // ---- 1. Adjustments (before the LUT: exposure-match log before grading) ----
  col *= exp2(uExposure);
  col = clamp((col - 0.5) * (1.0 + uContrast) + 0.5, 0.0, 1.0);
  float sy = dot(col, LUMA);
  col = clamp(mix(vec3(sy), col, 1.0 + uSaturation), 0.0, 1.0);

  // ---- 2. Grade, pre-LUT stages, in lutgen's order:
  //         white balance -> tone curve -> channel gamma -> saturation -> hue bands -> vibrance.
  //         Exposure is deliberately not repeated here: it stays the flat
  //         display-space slider above, so old projects keep their look. ----
  if (uGradeEnabled > 0.5) {
    vec3 lin = srgbToLinear(col);

    if (uWhiteBalance.x != 0.0 || uWhiteBalance.y != 0.0) {
      float temp = uWhiteBalance.x;
      float tint = uWhiteBalance.y;
      lin *= vec3(
        1.0 + 0.22 * temp,
        1.0 - 0.10 * tint + 0.02 * temp,
        1.0 - 0.22 * temp + 0.10 * tint
      );
    }

    if (uToneEnabled > 0.5) {
      vec3 ev = log2(max(lin, vec3(exp2(LOG_MIN_EV))));
      vec3 L = clamp((ev - LOG_MIN_EV) / (LOG_MAX_EV - LOG_MIN_EV), 0.0, 1.0);
      col = sCurve(L, uTone.x, uTone.y, uTone.z, uTone.w);
    } else {
      col = linearToSrgb(lin);
    }

    col = pow(clamp(col, 0.0, 1.0), uChannelGamma);

    // Hue-dependent stages share one gate on the ORIGINAL saturation. Hue is
    // undefined at r == g == b and flips 180 degrees across it, so an ungated
    // band puts a hard edge through every near-neutral gradient. The 0.30 width
    // is lutgen's, set by what a 33-grid can store — kept identical here so a
    // live grade and the same look baked to a .cube agree.
    if (uGradeSaturation != 0.0 || uHueBandCount > 0 || uVibrance != 0.0) {
      vec3 hsv = rgbToHsv(clamp(col, 0.0, 1.0));
      float h = hsv.x;
      float s = hsv.y;
      float v = hsv.z;

      float gate = clamp(hsv.y / 0.30, 0.0, 1.0);
      gate = gate * gate * (3.0 - 2.0 * gate);

      // Global saturation is deliberately part of GradeSettings rather than
      // the legacy flat adjustment, so new edits use the current grade path.
      s *= 1.0 + uGradeSaturation;

      for (int i = 0; i < MAX_HUE_BANDS; i++) {
        if (i >= uHueBandCount) break;
        vec4 band = uHueBands[i];
        float w = hueWeight(h, band.x, band.y) * gate;
        s *= 1.0 + w * (band.z - 1.0);
        v *= 1.0 + w * (uHueBandLum[i] - 1.0);
        h += w * band.w;
      }

      if (uVibrance != 0.0) {
        // Skin sits around 25 degrees. Scaling the global move down there,
        // rather than saturating and pulling skin back afterwards, keeps faces
        // off the boundary where a grade starts to look plastic.
        float protect = hueWeight(h, 25.0, 40.0) * clamp(uSkinProtect, 0.0, 1.0) * gate;
        s *= 1.0 + uVibrance * (1.0 - protect);
      }

      col = hsvToRgb(vec3(h, clamp(s, 0.0, 1.0), v));
    }

    col = clamp(col, 0.0, 1.0);
  }

  // ---- 3. LUT ----
  if (uLutEnabled > 0.5) {
    vec3 graded = lutLookup(clamp(col, 0.0, 1.0));
    col = mix(col, graded, uLutIntensity);
  }

  // ---- 4. Split tone (after the LUT: it tones the print, not the negative.
  //         Before it, the LUT mix washes it out and the keys do nothing) ----
  if (uSplitStrength > 0.0) {
    float luma = dot(col, LUMA);
    float t = clamp((luma - uSplitBalance) * 2.0 + 0.5, 0.0, 1.0);
    float wHi = t * t * (3.0 - 2.0 * t);
    float wSh = 1.0 - wHi;
    col += uSplitStrength * (
        wSh * (hueOnly(uSplitShadows) - 0.5) * 2.0
      + wHi * (hueOnly(uSplitHighlights) - 0.5) * 2.0
    );
    col = clamp(col, 0.0, 1.0);
  }

  // ---- 5. Grain (last: grain before a colour transform gets tinted by it,
  //         which inverts how real film behaves) ----
  if (uGrainIntensity > 0.0) {
    // Anchor grain to OUTPUT PIXELS so a 540p preview and a 4K export agree.
    vec2 gUv = vTexSamplingCoord * uOutputSize / max(uGrainSize, 0.5);

    float n = valueNoise(gUv, uFrameSeed);
    float n2 = valueNoise(gUv * 2.31, uFrameSeed + 17.0);
    n = mix(n, n * 0.6 + n2 * 0.4, uRoughness);
    n -= 0.5;

    // Strongest in mids, reduced in shadows, largely absent in clipped highlights.
    float y = dot(col, LUMA);
    float w = mix(uShadowWeight, 1.0, smoothstep(0.0, 0.35, y))
            * mix(1.0, uHighlightWeight, smoothstep(0.7, 1.0, y));

    col += n * uGrainIntensity * w * 0.25;   // 0.25 caps peak deviation sanely
  }

  // ---- 6. Black lift (mist/diffusion): raises the floor, keeps white at 1.0 ----
  if (uBlackLift > 0.0) {
    col = col * (1.0 - uBlackLift) + uBlackLift;
  }

  float compareT = uBypass;
  if (uSplitMode != 0) {
    // This texture's V axis runs bottom-to-top (measured on device), so the
    // on-screen top/bottom split needs (1 - v) at zero rotation. A downstream
    // quarter-turn (CanvasShaderProgram, applied after this shader) then
    // remaps which source axis lands on screen X vs Y, and in which
    // direction — derived from the standard CW rotation edge-cycle
    // (left->top->right->bottom) composed with the V-axis flip above.
    float u = vTexSamplingCoord.x;
    float v = vTexSamplingCoord.y;
    float screenX;
    float screenY;
    if (uQuarterTurns == 1) {
      screenX = v;
      screenY = u;
    } else if (uQuarterTurns == 3) {
      screenX = 1.0 - v;
      screenY = 1.0 - u;
    } else if (uQuarterTurns == 2) {
      screenX = 1.0 - u;
      screenY = v;
    } else {
      screenX = u;
      screenY = 1.0 - v;
    }
    float coord = (uSplitMode == 1) ? screenX : screenY;
    // coord < 0.5 (left/top) shows the original; coord >= 0.5 (right/bottom)
    // shows the graded result — mix(col, src, t) returns col at t=0.
    compareT = 1.0 - step(0.5, coord);
  }

  outColor = vec4(clamp(mix(col, src, compareT), 0.0, 1.0), 1.0);
}
