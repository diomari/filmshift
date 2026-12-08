#version 300 es
precision mediump float;

uniform sampler2D uTexSampler;

in vec2 vUv;
out vec4 outColor;

void main() {
  outColor = texture(uTexSampler, vUv);
}
