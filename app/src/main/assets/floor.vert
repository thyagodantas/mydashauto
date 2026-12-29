#version 300 es
layout(location=0) in vec2 aPos;
uniform mat4 uVP;
out vec2 vP;
void main() { vP = aPos * 46.0; gl_Position = uVP * vec4(vP, 0.0, 1.0); }
