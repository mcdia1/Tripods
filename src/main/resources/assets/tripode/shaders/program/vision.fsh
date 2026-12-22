#version 150

// A vision (paranoia: VisionClient). Shift: the moment it comes or goes, the picture tearing, splitting, pulled in, a
// flash. Mood: the world in it, its colour faintly drained and warmed, its edges a little darker.

uniform sampler2D DiffuseSampler;
uniform float Mood;
uniform float Shift;
uniform float Clock;

in vec2 texCoord;

out vec4 fragColor;

float hash(float n) {
    return fract(sin(n * 12.9898) * 43758.5453);
}

void main() {
    vec2 c = texCoord - 0.5;
    float r = length(c);
    vec3 col;
    if (Shift <= 0.0) {
        // (the vision itself, between its tears: the picture as it is)
        col = texture(DiffuseSampler, texCoord).rgb;
    } else {
        vec2 uv = texCoord;
        // the tear: bands of rows slid sideways, a few at a time, jumping about
        float band = floor(uv.y * 36.0 + floor(Clock * 24.0) * 7.0);
        float slide = (hash(band) - 0.5) * step(0.55, hash(band + 3.1)) * 0.12 * Shift;
        uv.x += slide;
        // pulled in toward the middle, and swimming a little while it lasts
        uv = 0.5 + (uv - 0.5) * (1.0 - 0.07 * Shift);
    
        col = texture(DiffuseSampler, uv).rgb;
        // colours coming apart
        vec2 split = c * 0.045 * Shift + vec2(slide * 0.5, 0.0);
        col.r = texture(DiffuseSampler, uv + split).r;
        col.b = texture(DiffuseSampler, uv - split).b;
    }

    // the world in the vision: its colour a little drained, warmed toward red, its edges darker (its red is in its
    // sky and its fog: VisionClient)
    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    vec3 drained = mix(col, vec3(luma), 0.15) * vec3(1.03, 0.95, 0.94);
    // and a little dim, all of it alike (the dark round about is its night's: VisionClient)
    drained *= 0.88;
    drained *= 1.0 - 0.32 * smoothstep(0.35, 0.9, r);
    col = mix(col, drained, Mood);

    // the flash as it turns over, and a grain of noise through it
    if (Shift > 0.0) {
        float grain = hash(dot(floor(texCoord * vec2(320.0, 180.0)), vec2(1.0, 57.0)) + floor(Clock * 30.0));
        col += Shift * Shift * vec3(0.55, 0.18, 0.18);
        col += (grain - 0.5) * 0.12 * Shift;
    }

    fragColor = vec4(col, 1.0);
}
