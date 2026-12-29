#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNor;
layout(location=2) in vec4 aMat;
uniform mat4 uVP, uModel;
out vec3 vP, vN, vL;
out vec3 vD;
flat out int vM;
void main() {
  vec4 w = uModel * vec4(aPos, 1.0);
  vP = w.xyz; vL = aPos; vN = mat3(uModel) * aNor;
  vD = aMat.yzw; vM = int(aMat.x + 0.5);
  gl_Position = uVP * w;
}
