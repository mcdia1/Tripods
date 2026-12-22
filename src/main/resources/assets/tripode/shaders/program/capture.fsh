#version 150

// The screen while on a crawler's spike (from the Rodeur's harpoon strike). Scream: rings of distortion running out from the centre,
// a blur pulling everything toward it, colours coming apart, the picture draining of colour.
// Bleed: a dark red closing in from the edges. Dizzy: hallucinating, the picture swimming and
// doubled, colours drifting, the view going dim and coming back.

uniform sampler2D DiffuseSampler;
uniform float Scream;
uniform float Bleed;
uniform float Dizzy;
uniform float Clock;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c);
    vec2 dir = r > 0.0001 ? c / r : vec2(0.0);

    vec2 uv = texCoord + dir * sin(r * 38.0 - Clock * 55.0) * 0.012 * Scream;
    uv += vec2(sin(texCoord.y * 9.0 + Clock * 2.1), cos(texCoord.x * 7.0 + Clock * 1.7)) * 0.009 * Dizzy;

    vec3 col = vec3(0.0);
    for (int i = 0; i < 10; i++) {
        float zoom = 1.0 - float(i) / 9.0 * 0.1 * Scream * (0.4 + r * 1.6);
        col += texture(DiffuseSampler, 0.5 + (uv - 0.5) * zoom).rgb;
    }
    col /= 10.0;

    vec2 split = c * (0.03 * Scream + 0.006 * Bleed + 0.012 * Dizzy);
    col.r = mix(col.r, texture(DiffuseSampler, uv + split).r, 0.8);
    col.b = mix(col.b, texture(DiffuseSampler, uv - split).b, 0.8);

    vec2 ghost = vec2(sin(Clock * 1.3), cos(Clock * 0.9)) * 0.025 * Dizzy;
    col = mix(col, texture(DiffuseSampler, uv + ghost).rgb, 0.5 * Dizzy);
    col = mix(col, col.gbr, (0.5 + 0.5 * sin(Clock * 0.8)) * 0.35 * Dizzy);

    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(col, vec3(luma), 0.55 * Scream);
    col *= 1.0 - 0.5 * Scream * smoothstep(0.3, 0.8, r);
    col *= 1.0 - Dizzy * (0.4 * smoothstep(0.2, 0.7, r) + 0.25 * (0.5 + 0.5 * sin(Clock * 2.3)));

    float edge = smoothstep(0.22, 0.75, r) * clamp(Bleed, 0.0, 1.0);
    col = mix(col, col * vec3(0.35, 0.02, 0.02) + vec3(0.22, 0.0, 0.0), edge);

    fragColor = vec4(col, 1.0);
}
