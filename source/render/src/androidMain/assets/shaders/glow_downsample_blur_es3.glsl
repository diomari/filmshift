#version 300 es
precision mediump float;

uniform sampler2D uTexSampler;
uniform vec2 uInputSize;
uniform float uThreshold;   // <= 0 blurs the whole frame; > 0 bright-passes first

in vec2 vUv;
out vec4 outColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

vec3 extract(vec3 c) {
  if (uThreshold <= 0.0) return c;
  float lum = dot(c, LUMA);
  float w = smoothstep(uThreshold, uThreshold + 0.1, lum);
  return c * w;
}

void main() {
  vec2 texel = 1.0 / uInputSize;
  vec3 sum = vec3(0.0);
  // A 3x3 box sample around the corresponding source position, sampled two
  // input texels apart: downsamples and softens in the same pass, since this
  // fragment shader runs at the effect's smaller OUTPUT resolution while
  // sampling the larger INPUT texture.
  for (int y = -1; y <= 1; y++) {
    for (int x = -1; x <= 1; x++) {
      vec2 offset = vec2(float(x), float(y)) * texel * 2.0;
      sum += extract(texture(uTexSampler, vUv + offset).rgb);
    }
  }
  outColor = vec4(sum / 9.0, 1.0);
}
