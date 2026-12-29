#version 300 es
precision highp float;
in vec2 vQ;
uniform vec3 uColor;
out vec4 o;
void main() {
  float r = length(vQ);
  float streak = exp(-abs(vQ.y) * 26.0) * exp(-abs(vQ.x) * 3.2) * 0.5;
  o = vec4(uColor * (exp(-r * r * 9.0) * 0.55 + streak) * smoothstep(1.0, 0.7, r), 0.0);
}
