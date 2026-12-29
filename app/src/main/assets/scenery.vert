#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNormal;
layout(location=2) in vec4 aData; // u, v, kind, seed
uniform mat4 uVP;
uniform float uOffset;
out vec3 vPos, vNormal;
out vec2 vUV;
flat out float vKind, vSeed;
void main() {
  vPos = aPos + vec3(uOffset, 0.0, 0.0); vNormal = aNormal; vUV = aData.xy; vKind = aData.z; vSeed = aData.w;
  gl_Position = uVP * vec4(vPos, 1.0);
}
