#version 150

// The shadows' ash and smoke (Ash): as the game's own, but keeping even the faintest of it, so that it thins out to
// nothing instead of being there one moment and gone the next.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a < 0.004) {
        discard;
    }
    fragColor = color * ColorModulator;
}
