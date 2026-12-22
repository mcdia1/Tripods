#version 150


uniform sampler3D NoiseSampler;

uniform vec3 NearOriginA;
uniform vec3 NearOriginB;
uniform vec3 FarOriginA;
uniform vec3 FarOriginB;
uniform float NearScale;
uniform float FarScale;
uniform float CamHeight;
uniform float Density;
uniform float Falloff;
uniform float Haze;
uniform float Patches;

in vec3 ray;

out vec4 fragColor;

const vec4 SHELL = vec4(8.0, 24.0, 72.0, 320.0);
const vec4 MIDDLE = vec4(4.0, 16.0, 48.0, 160.0);
const vec3 FLATTEN = vec3(1.0, 2.2, 1.0);
const float LAYER_SCALE = 1.37;
const float LAYER_A = 0.6;
const float LAYER_B = 0.4;
const float FLOOR = -16.0;
const float HAZE_FALLOFF = 0.012;
const float EDGE_LOW = 0.34;
const float EDGE_HIGH = 0.68;
const float THIN = 0.12;
const float THICK = 2.1;
const vec4 PATCH_WEIGHT = vec4(0.7, 0.9, 0.85, 0.7);
const vec4 CLEARING = vec4(0.55, 0.9, 1.0, 1.0);
const float VOID_LOW = -0.05;
const float VOID_HIGH = 0.015;

vec4 column(float falloff, float dy, float start) {
    float k = falloff * dy;
    k = abs(k) < 1.0e-4 ? 1.0e-4 : k;
    float floorAt = dy < 0.0 ? (FLOOR - start) / dy : 1.0e9;
    vec4 from = vec4(0.0, SHELL.xyz);
    vec4 slope = (exp(-k * min(from, floorAt)) - exp(-k * min(SHELL, floorAt))) / k;
    vec4 level = max(SHELL - max(from, floorAt), 0.0) * exp(-falloff * (FLOOR - start));
    return slope + level;
}

vec4 sampleLayer(vec3 nearOrigin, vec3 farOrigin, vec3 span) {
    return vec4(
            texture(NoiseSampler, nearOrigin + span * (MIDDLE.x * NearScale)).r,
            texture(NoiseSampler, nearOrigin + span * (MIDDLE.y * NearScale)).r,
            texture(NoiseSampler, farOrigin + span * (MIDDLE.z * FarScale)).r,
            texture(NoiseSampler, farOrigin + span * (MIDDLE.w * FarScale)).r);
}

void main() {
    vec3 dir = normalize(ray);
    vec3 span = dir * FLATTEN;

    vec4 noise = sampleLayer(NearOriginA, FarOriginA, span) * LAYER_A
            + sampleLayer(NearOriginB, FarOriginB, span * LAYER_SCALE) * LAYER_B;
    vec4 shape = smoothstep(vec4(EDGE_LOW), vec4(EDGE_HIGH), noise);
    vec4 patches = mix(vec4(1.0), THIN + (THICK - THIN) * shape, Patches * PATCH_WEIGHT);

    float start = max(CamHeight, FLOOR);
    vec4 mist = column(Falloff, dir.y, start) * Density * exp(-Falloff * start);
    vec4 haze = column(HAZE_FALLOFF, dir.y, start) * Haze * exp(-HAZE_FALLOFF * start);
    vec4 part = (max(mist, vec4(0.0)) * patches + max(haze, vec4(0.0))) * CLEARING;

    float a = part.x;
    float b = a + part.y;
    float c = b + part.z;
    fragColor = exp(-vec4(a, b, c, c + part.w));
    fragColor.a *= smoothstep(VOID_LOW, VOID_HIGH, dir.y);
}
