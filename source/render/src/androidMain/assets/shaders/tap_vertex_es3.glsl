#version 300 es
in vec4 aFramePosition;
out vec2 vUv;

void main() {
  gl_Position = aFramePosition;
  vUv = aFramePosition.xy * 0.5 + 0.5;
}
