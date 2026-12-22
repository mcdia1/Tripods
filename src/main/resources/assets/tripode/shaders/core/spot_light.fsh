#version 150

// A lamp's light on whatever is drawn: for each pixel, where it is in the world (from the depth drawn there), how
// much the lamp's cone lights it there (a hot middle, a soft edge, weaker far off and on what is turned aside), and
// the colour already drawn there made that much brighter (the blend: drawn x (1 + this)). A zone of light, not
// blocks; nothing put over anything, so water, ice, red root's stain all stay as they are, only lit.

uniform sampler2D DepthSampler;
uniform mat4 InvViewProj;     // screen -> world, relative to the camera
uniform mat4 ViewProj;        // and back
uniform vec2 ScreenSize;
uniform vec3 LampPos;         // the lamp's glass, relative to the camera
uniform vec3 LampAim;
uniform vec4 LampShape;       // cone (tan of the half-angle), mouth (radius at the glass), scale, reach
uniform vec3 LampColor;       // its colour x how much brighter at its heart
uniform vec4 LightParams;     // strength, passes (the brightening shared out over them), how far the fog ends, how long its shadows

// Where on the screen a point (relative to the camera) is, and how far off the camera what is drawn there is.
vec3 onScreen(vec3 q) {
    vec4 c = ViewProj * vec4(q, 1.0);
    return vec3(c.xy / c.w * 0.5 + 0.5, c.w);
}

float drawnAt(vec2 uv) {
    float d = texture(DepthSampler, uv).r;
    vec4 w = InvViewProj * vec4(uv * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
    return length(w.xyz / w.w);
}

// Small shadows: from the point toward the lamp, a short way, is anything drawn in front of the way there? (Only what
// is on the screen casts one, and only so far: the shade of a root, a block, a wall's foot; not a hill's.)
float shade(vec3 p, vec3 n, vec3 toLamp, float dist) {
    float reach = LightParams.w;
    // (a little off the surface, more far off where depth is coarse)
    vec3 from = p + n * (0.03 + dist * 0.002);
    float dark = 0.0;
    const int STEPS = 16;
    for (int i = 0; i < STEPS; i++) {
        float f = (float(i) + 0.5) / float(STEPS);
        vec3 q = from + toLamp * (reach * f * f + 0.05);
        vec3 s = onScreen(q);
        if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z <= 0.05) break;
        float lq = length(q);
        float behind = lq - drawnAt(s.xy);
        // (something drawn in front of the way, and not too far in front: thick enough to be what stands there;
        // eased in and out, so the shade's edges are soft, and fainter the farther off what casts it)
        float bias = 0.02 + lq * 0.001, thick = 1.2 + lq * 0.02;
        float hit = smoothstep(bias, bias * 4.0, behind) * (1.0 - smoothstep(thick * 0.6, thick, behind));
        dark = max(dark, hit * (1.0 - f * 0.6));
    }
    return 1.0 - 0.85 * dark;
}

out vec4 fragColor;

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float depth = texture(DepthSampler, uv).r;
    vec4 w = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 p = w.xyz / w.w;
    // (the surface's turn, from how the point moves from one pixel to the next: worked out before anything is left out)
    vec3 n = cross(dFdx(p), dFdy(p));
    if (depth >= 1.0) discard;   // the sky
    float nl = length(n);
    n = nl > 1e-8 ? n / nl : vec3(0.0, 1.0, 0.0);
    if (dot(n, p) > 0.0) n = -n;   // (turned toward the eye)

    vec3 t = p - LampPos;
    float along = dot(t, LampAim);
    if (along <= 0.05 || along > LampShape.w) discard;
    float off = length(t - LampAim * along) / (along * LampShape.x + LampShape.y);
    if (off >= 1.12) discard;
    float edge = clamp(1.0 - off / 1.12, 0.0, 1.0);
    edge = edge * edge * (3.0 - 2.0 * edge);
    float hot = exp(-off * off * 5.0);
    float len = length(t);
    float facing = max(0.0, -dot(n, t) / len);
    float far = along / (11.0 * LampShape.z);
    float spot = (0.55 * edge + 0.45 * hot) * (0.25 + 0.75 * facing) / (1.0 + far * far);
    // (gone into the fog with everything else)
    float d = length(p);
    spot *= 1.0 - smoothstep(LightParams.z * 0.75, LightParams.z, d);
    if (LightParams.x * spot < 0.002) discard;
    spot *= shade(p, n, -t / len, d);
    float a = clamp(LightParams.x * spot, 0.0, 1.0);
    if (a < 0.002) discard;
    fragColor = vec4(pow(vec3(1.0) + LampColor * a, vec3(1.0 / LightParams.y)) - vec3(1.0), 1.0);
}
