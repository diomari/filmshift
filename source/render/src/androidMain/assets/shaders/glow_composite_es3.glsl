#version 300 es
precision mediump float;

uniform sampler2D uTexSampler;   // the small blurred/thresholded layer (chain input)
uniform sampler2D uOriginal;     // the tapped pre-blur frame (extra sampler, like uLut)
uniform vec3 uTint;              // multiplies the blurred layer before blending
uniform float uOpacity;          // 0..1 overall strength
uniform int uBlendMode;          // 0 = additive (glow), 1 = normal mix (soften)

in vec2 vUv;
out vec4 outColor;

void main() {
  vec3 original = texture(uOriginal, vUv).rgb;
  vec3 blurred = texture(uTexSampler, vUv).rgb * uTint;
  vec3 result;
  if (uBlendMode == 1) {
    result = mix(original, blurred, uOpacity);
  } else {
    result = original + blurred * uOpacity;
  }
  outColor = vec4(clamp(result, 0.0, 1.0), 1.0);
}
