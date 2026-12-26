#version 150
uniform sampler2D Sampler0;
uniform float Heat;
in vec2 uv;
in vec4 tint;
out vec4 fragColor;
void main() {
    if (uv.x >= 0.0 && texture(Sampler0, uv).a * tint.a < 0.1) discard;
    float h = Heat < 0.0 ? tint.r : Heat;
    fragColor = vec4(max(h, 1.0/255.0), 0.0, 0.0, 1.0);
}
