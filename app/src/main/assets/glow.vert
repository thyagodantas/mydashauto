#version 300 es
layout(location=0) in vec2 aPos;
uniform mat4 uVP;
uniform vec3 uCenter;
uniform vec2 uSize; // half size in clip units at w = 1
out vec2 vQ;
void main() { vQ = aPos; vec4 c = uVP * vec4(uCenter, 1.0); gl_Position = c + vec4(aPos * uSize, 0.0, 0.0); }
