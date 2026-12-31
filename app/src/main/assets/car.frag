#version 300 es
precision highp float;
in vec3 vP, vN, vL, vD;
flat in int vM;
uniform vec3 uEye;
uniform float uFade;   // 1 = car, below 1 = floor reflection
uniform float uLights; // 0 = day (DRL only), 1 = headlights on
uniform float uDay;    // 0 = night studio, 1 = daylight studio
uniform vec3 uBg;
const vec3 LED = vec3(0.42, 0.66, 1.0); // 8000K, pushed slightly bluer to read well on a small screen
uniform float uBrake;
uniform float uBlur;   // how solid the disc over the spinning spokes is
out vec4 o;
float box(vec2 p, vec2 c, vec2 h, float s) { vec2 d = abs(p - c) - h; return 1.0 - smoothstep(-s, s, max(d.x, d.y)); }
// Analytic studio: overhead softbox, side strips and a cool rim, blurred by roughness.
vec3 env(vec3 d, float r) {
  float s = 0.05 + r;
  vec3 c = mix(vec3(0.012, 0.014, 0.018), vec3(0.05, 0.06, 0.08), smoothstep(-0.2, 0.9, d.z));
  if (d.z > 0.02) {
    vec2 q = d.xy / d.z;
    c += vec3(1.5, 1.55, 1.65) * box(q, vec2(0.0, 0.0), vec2(2.2, 0.42), s * 1.5);
    c += vec3(0.5, 0.55, 0.65) * box(q, vec2(0.0, 1.9), vec2(3.0, 0.16), s * 2.0);
    c += vec3(0.5, 0.55, 0.65) * box(q, vec2(0.0, -1.9), vec2(3.0, 0.16), s * 2.0);
  }
  c += vec3(0.42, 0.5, 0.62) * exp(-pow((d.z - 0.2) / (0.07 + r), 2.0));
  c *= mix(0.12, 1.0, smoothstep(-0.06, 0.06 + r, d.z));
  vec3 day = mix(vec3(0.20, 0.22, 0.25), vec3(0.62, 0.72, 0.88), smoothstep(-0.05 - r, 0.12 + r, d.z));
  day += vec3(0.5) * smoothstep(0.55, 0.95, d.z);
  return mix(c, day + c * 0.5, uDay);
}
void main() {
  if (uFade < 1.0 && vP.z > 0.0) discard;
  vec3 V = normalize(uEye - vP), N = normalize(vN);
  if (dot(N, V) < 0.0) N = -N;
  float ao = vD.z;
  vec3 base = vec3(0.006, 0.007, 0.009), emit = vec3(0.0);
  float rough = 0.02, f0 = 0.045, metal = 0.0;
  if (vM == 0) { f0 = 0.06; }
  else if (vM == 1) { base = vec3(0.018); rough = 0.5; f0 = 0.03; }
  else if (vM == 2) { base = vec3(0.75, 0.77, 0.8); rough = 0.08; metal = 1.0; }
  else if (vM == 3) { base = vec3(0.55, 0.57, 0.6); rough = 0.2; metal = 0.8; emit = vL.x > 0.0 ? LED * (0.18 + 1.7 * uLights) : vec3(1.0, 0.10, 0.08) * 0.25 * uLights; }
  else if (vM == 4) { base = vec3(0.22, 0.004, 0.006); f0 = 0.06; emit = vec3(1.0, 0.03, 0.03) * (0.03 + 0.22 * uLights + 0.7 * uBrake); }
  else if (vM == 10) { base = vec3(0.003, 0.004, 0.006); f0 = 0.05; }
  else if (vM == 6) { base = vec3(0.001); rough = 0.8; f0 = 0.0; }
  else if (vM == 7) { base = vec3(0.012); rough = 0.65; f0 = 0.025; }
  else if (vM == 8) { base = vec3(0.34, 0.35, 0.37); rough = 0.16; metal = 1.0; }
  else if (vM == 9) { base = vec3(0.95, 0.62, 0.16); rough = 0.25; metal = 1.0; emit = base * 0.12; }
  else if (vM == 11) { base = vec3(0.55); rough = 0.5; }
  else if (vM == 12) { base = vec3(0.12); f0 = 0.1; emit = vec3(0.9, 0.95, 1.0) * 0.8 * uLights; }
  else if (vM == 13) { base = vec3(0.42, 0.43, 0.45); rough = 0.3; metal = 1.0; }
  else if (vM == 14) { // spokes in motion: the light stays put, as on turned metal
    base = vec3(0.34, 0.35, 0.37); rough = 0.4; metal = 1.0;
    float r = length(vL.xz);
    float fan = pow(abs(vL.z) / max(r, 0.001), 5.0);
    ao = pow(ao, 1.6) * mix(1.0, 0.7 + 0.9 * fan, smoothstep(0.02, 0.08, r)) * (0.94 + 0.06 * sin(r * 420.0));
    emit = base * ao * mix(0.24, 0.3, uDay);
  }
  float nv = max(dot(N, V), 0.0);
  vec3 F0 = mix(vec3(f0), base, metal);
  vec3 F = F0 + (1.0 - F0) * pow(1.0 - nv, 5.0) * (1.0 - rough) * step(0.001, f0);
  vec3 diff = base * (1.0 - metal) * (env(N, 0.9) * mix(0.9, 0.6, uDay) + 0.12);
  vec3 col = (diff + F * env(reflect(-V, N), rough) * (vM == 10 ? 0.7 : 2.0) * (metal > 0.5 ? mix(1.0, 0.6, uDay) : mix(1.0, 0.22, uDay))) * ao + emit;
  col = col * (2.51 * col + 0.03) / (col * (2.43 * col + 0.59) + 0.14);
  col = pow(clamp(col, 0.0, 1.0), vec3(1.0 / 2.2));
  float fade = uFade < 1.0 ? uFade * exp(vP.z * 2.6) : 1.0;
  o = vec4(mix(uBg, col, fade), vM == 14 ? uBlur : 1.0);
}
