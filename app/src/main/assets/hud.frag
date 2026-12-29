#version 300 es
precision mediump float;
in vec2 vT;
uniform sampler2D uTex;
out vec4 o;
void main() { o = texture(uTex, vT); }
