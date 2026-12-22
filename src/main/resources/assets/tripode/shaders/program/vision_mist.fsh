#version 150

// The vision's fog laid over what was drawn (Dread Fog's final pass, in red, one colour): how much of the veil lies
// between the eye and what is drawn at each pixel, from its depth; drawn with the ordinary blending (out = fog colour
// at that much).

uniform sampler2D DepthSampler;
uniform sampler2D VeilSampler;

uniform vec3 DepthPlanes;
uniform vec3 FogLow;
uniform vec3 FogHigh;
uniform float Strength;
uniform vec3 FogNear;
uniform vec3 LanternColor;

in vec2 texCoord;
in vec3 ray;

out vec4 fragColor;

const vec4 SHELL = vec4(8.0, 24.0, 72.0, 320.0);
const vec4 BEFORE = vec4(0.0, 8.0, 24.0, 72.0);
const vec4 SPAN = SHELL - BEFORE;
const float LANTERN_REACH = 2.5;

void main() {
    vec4 veil = texture(VeilSampler, texCoord);
    float size = length(ray);
    vec3 dir = ray / size;
    float dist = DepthPlanes.x / (DepthPlanes.y - (texture(DepthSampler, texCoord).r * 2.0 - 1.0) * DepthPlanes.z) * size;

    vec4 reach = clamp((dist - BEFORE) / SPAN, 0.0, 1.0);
    float through = mix(mix(mix(mix(1.0, veil.r, reach.x), veil.g, reach.y), veil.b, reach.z), veil.a, reach.w);
    float fog = clamp((1.0 - through) * Strength, 0.0, 1.0);

    // near by, its banks dark and smoky (its night); far off, the colour of its sky, so the land goes into it
    vec3 far = mix(FogLow, FogHigh, clamp(dir.y * 2.0 + 0.5, 0.0, 1.0));
    vec3 color = mix(FogNear, far, smoothstep(10.0, 70.0, dist));
    // and the mist right round you lit faintly by your being there (Dread Fog's lantern)
    vec3 lantern = LanternColor * ((1.0 - veil.r) * dist / (dist + LANTERN_REACH)) * Strength;
    float dither = (fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
    // (premultiplied: the fog over what was drawn, the lantern's light added)
    fragColor = vec4(color * fog + lantern + dither, fog);
}
