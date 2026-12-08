#version 300 es
// Bound by name via FilmshiftGlProgram.setBufferAttribute.
in vec4 aFramePosition;
out vec2 vTexSamplingCoord;

void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
