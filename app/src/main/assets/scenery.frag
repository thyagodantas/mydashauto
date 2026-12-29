#version 300 es
precision highp float;
in vec3 vPos, vNormal;
in vec2 vUV;
flat in float vKind, vSeed;
uniform vec3 uEye, uBg;
uniform float uDay, uLights, uRoad;
out vec4 o;
float h2(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float box(float x, float a, float b, float w) { return smoothstep(a - w, a + w, x) - smoothstep(b - w, b + w, x); }
void main() {
  // Whatever would stand between the camera and the car steps aside when the view is turned.
  vec2 toEye = normalize(uEye.xy); float along = dot(vPos.xy, toEye), off = abs(dot(vPos.xy, vec2(-toEye.y, toEye.x)));
  if (along > 1.5 && off < 6.0) discard;
  int k = int(vKind + 0.5);
  float s = fract(vSeed * 7.0);
  vec3 wall = s < 0.25 ? vec3(0.90, 0.86, 0.78) : s < 0.5 ? vec3(0.72, 0.77, 0.83) : s < 0.75 ? vec3(0.88, 0.74, 0.62) : vec3(0.93);
  vec3 c = wall, glow = vec3(0.0);
  if (k == 0) {
    vec2 g = vec2(vUV.x / 0.70, vUV.y / 0.80), f = fract(g), w = fwidth(g) * 0.7;
    float far = clamp(max(w.x, w.y) * 1.6, 0.0, 1.0);
    float win = mix(box(f.x, 0.26, 0.74, w.x) * box(f.y, 0.34, 0.78, w.y), 0.21, far);
    c = mix(c, vec3(0.28, 0.36, 0.46), win);
    glow = vec3(1.0, 0.74, 0.40) * win * mix(step(0.45, h2(floor(g) + vSeed * 57.0)), 0.55, far) * (1.0 - uDay) * 0.85;
  } else if (k == 1) c = vec3(0.70, 0.71, 0.73);
  else if (k == 2) c = mix(vec3(0.74, 0.40, 0.28), vec3(0.62, 0.35, 0.27), s);
  else if (k == 4) c = mix(vec3(0.36, 0.55, 0.34), vec3(0.48, 0.62, 0.36), s);
  else if (k == 5) c = vec3(0.46, 0.39, 0.33);
  vec3 n = normalize(vNormal);
  float ndl = max(dot(n, normalize(vec3(-0.45, 0.35, 0.8))), 0.0), sky = 0.5 + 0.5 * n.z;
  c *= mix(vec3(0.15, 0.18, 0.25) * (0.5 + 0.7 * sky), vec3(0.56, 0.60, 0.66) * sky + vec3(0.42, 0.40, 0.36) * ndl + 0.30, uDay);
  float ahead = max(vPos.x - 2.0, 0.0), across = vPos.y / (1.2 + ahead * 0.22);
  c += vec3(0.16, 0.24, 0.38) * uLights * smoothstep(0.0, 3.0, ahead) * exp(-ahead * 0.07 - across * across - vPos.z * 0.6) * (1.0 - 0.75 * uDay);
  // Rises out of the background ahead and melts away once level with the car.
  float a = uRoad * (1.0 - smoothstep(18.0, 46.0, vPos.x)) * smoothstep(-5.0, 1.5, vPos.x);
  o = vec4(mix(uBg, c + glow, a * 0.92), 1.0);
  if (a < 0.02) discard;
}
