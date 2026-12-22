#version 150

in vec3 Position;

uniform mat4 InvViewProj;
uniform float FarPlane;

out vec2 texCoord;
out vec3 ray;

void main() {
    vec2 ndc = Position.xy * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);
    texCoord = Position.xy;
    vec4 corner = InvViewProj * vec4(ndc, 1.0, 1.0);
    ray = corner.xyz / (corner.w * FarPlane);
}
