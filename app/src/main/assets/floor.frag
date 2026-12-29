#version 300 es
precision highp float;
in vec2 vP;
uniform vec3 uAccent, uBg;
uniform float uScroll, uLights, uDay;
uniform float uRoad; // 0 = parked turntable, 1 = moving road
out vec4 o; // premultiplied over the reflection
void main() {
  float r = length(vP);
  vec2 q = abs(vP) - vec2(1.75, 0.55);
  float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.3;
  float shadow = 1.0 - smoothstep(-0.35, 0.30, d);
  float a = mix(0.45, 0.85, shadow) * smoothstep(7.0, 4.0, r);
  vec3 c = uBg * a * (1.0 - 0.8 * shadow);
  float w = fwidth(r);
  float ring = (1.0 - smoothstep(w, w * 2.0 + 0.008, abs(r - 2.75))) * 0.7;
  ring = max(ring, 0.45 * step(0.86, fract(atan(vP.y, vP.x) * 72.0 / 6.2831853)) * (1.0 - smoothstep(0.05, 0.05 + w, abs(r - 2.92))));
  ring *= 1.0 - uRoad;
  c = mix(c, uAccent, ring); a = mix(a, 1.0, ring);
  // The little road: a soft strip that fades into the background, dashed lanes and solid edges.
  float wy = fwidth(vP.y), reach = smoothstep(44.0, 14.0, abs(vP.x)) * uRoad;
  float strip = (1.0 - smoothstep(4.7, 4.7 + wy + 0.03, abs(vP.y))) * reach * 0.8;
  vec3 tar = mix(uBg * 1.55 + 0.012, uBg * 0.80, uDay) * (1.0 - 0.75 * shadow);
  c = mix(c, tar, strip); a = mix(a, 1.0, strip);
  float dashes = (1.0 - smoothstep(0.05, 0.05 + wy, abs(abs(vP.y) - 1.55))) * step(0.5, fract((vP.x + uScroll) * 0.25));
  float edges = 1.0 - smoothstep(0.05, 0.05 + wy, abs(abs(vP.y) - 4.4));
  float lane = max(dashes, edges * 0.7) * reach * 0.9;
  c = mix(c, mix(vec3(0.62, 0.68, 0.76), vec3(0.97), uDay), lane); a = mix(a, 1.0, lane);
  vec2 h = vec2(vP.x - 2.05, abs(vP.y) - 0.62);
  float beam = uLights * smoothstep(0.0, 0.4, h.x) * exp(-max(h.x, 0.0) * mix(0.6, 0.16, uRoad)) * exp(-pow(abs(h.y) / (0.24 + max(h.x, 0.0) * mix(0.32, 0.16, uRoad)), 2.0));
  float tail = uLights * smoothstep(0.0, 0.5, -vP.x - 2.0) * exp(min(vP.x + 2.0, 0.0) * 1.8) * exp(-vP.y * vP.y);
  c += vec3(0.30, 0.50, 0.85) * beam * mix(1.0, 0.6, uRoad) + vec3(0.30, 0.02, 0.02) * tail;
  o = vec4(c, a);
}
