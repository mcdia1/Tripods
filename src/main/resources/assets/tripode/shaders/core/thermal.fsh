#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
in vec2 uv;
out vec4 fragColor;

vec3 palette(float h) {
    vec3 c = mix(vec3(0.003,0.002,0.016), vec3(0.045,0.026,0.18), smoothstep(0.0,0.11,h));
    c = mix(c, vec3(0.18,0.14,0.48), smoothstep(0.10,0.28,h));
    c = mix(c, vec3(0.53,0.10,0.54), smoothstep(0.28,0.49,h));
    c = mix(c, vec3(1.0,0.38,0.06), smoothstep(0.48,0.72,h));
    c = mix(c, vec3(1.0,0.80,0.20), smoothstep(0.71,0.85,h));
    c = mix(c, vec3(1.0,0.98,0.71), smoothstep(0.84,0.94,h));
    return mix(c, vec3(1.0), smoothstep(0.94,1.0,h));
}

void main() {
    vec3 rgb = texture(Sampler0, uv).rgb;
    float mask = texture(Sampler1, uv).r;
    float depth = texture(Sampler2, uv).r;
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    float cold = 0.10 + 0.145 * sqrt(clamp(luma,0.0,1.0));
    float distanceFade = 0.034 * smoothstep(0.994, 1.0, depth);
    float heat = mask == 0.0 ? cold : mask * (1.0 - distanceFade);
    fragColor = vec4(palette(heat), 1.0);
}
