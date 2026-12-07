#version 120
varying vec2 localPos;
void main() {
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
    localPos = gl_MultiTexCoord0.xy;
}
