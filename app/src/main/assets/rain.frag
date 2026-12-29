#version 300 es
precision highp float;
in vec2 vP;
uniform float uRain, uTime, uAspect;
out vec4 o;
float h(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
  float a = 0.0;
  for (int i = 0; i < 2; i++) {
    float s = 34.0 + 22.0 * float(i);
    vec2 p = vec2((vP.x * uAspect + vP.y * 0.10) * s, vP.y * 2.4 + uTime * (3.4 + float(i)));
    float r = h(vec2(floor(p.x), float(i)));
    a += step(0.72, r) * smoothstep(0.12, 0.0, abs(fract(p.x) - 0.5)) * smoothstep(0.80, 1.0, fract(p.y * 0.5 + r * 9.0)) * 0.30;
  }
  o = vec4(vec3(0.72, 0.80, 0.90) * a, a) * uRain;
}
