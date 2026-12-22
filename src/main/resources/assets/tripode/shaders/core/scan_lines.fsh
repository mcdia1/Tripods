#version 150

// The scan laser where it lands (ScanLight): for each pixel, where it is in the world (from the depth drawn there),
// and where that lies in the picture the laser throws from its muzzle: lines sweeping over whom it scans, following
// every edge of them and of the ground, a fine grid left glowing behind each a moment, the mark that closes on them,
// and the ring that runs out over the ground as it has them. Their own shadow in it, cast behind them.

uniform sampler2D DepthSampler;
uniform sampler2D BlocksSampler;   // the blocks' depth alone, before anything else was drawn
uniform mat4 InvViewProj;
uniform vec2 ScreenSize;
uniform vec3 Tip;      // the muzzle, relative to the camera
uniform vec3 Dir;      // toward their chest; and the picture's own right and up
uniform vec3 Side;
uniform vec3 Up;
uniform vec3 Foot;     // where they stand, relative to the camera
uniform vec3 Grain;    // the camera's place in its block (so its grain stays put on the blocks)
uniform vec4 Body;     // how far they are, half their width, their feet and their head in the picture
uniform vec3 Lines;    // where the two level lines are (up), and the upright one (right)
uniform vec3 Power;    // how strong each
uniform vec3 Going;    // which way each is going (1 or -1)
uniform vec2 Fan;      // how far the level lines reach to each side, the upright one up and down
uniform vec4 Mark;     // the mark: how wide, how far turned, how strong, its flash
uniform vec4 Wave;     // the ring: how wide, how strong; the red light of it all round them; how tall they are
uniform vec3 Tint;     // its colour
uniform float OnBlocks; // 1: it lies only on blocks; 0.5: its glow on all; 0: on whatever is there
uniform float Within;   // how far from the muzzle it goes at most (0: no limit)
uniform float Spread;  // how soon the light all round them fades

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

// A line of light there: a thread, and a soft glow round it (never thinner than a pixel).
float thread(float d, float w) {
    d = abs(d) / w;
    return exp(-d * d) + 0.22 * exp(-d * 0.32);
}

// What a line leaves behind it: a fine grid, fading.
float trail(vec2 a, float behind, float px) {
    if (behind < 0.0) return 0.0;
    vec2 g = abs(fract(a * 6.0 + 0.5) - 0.5) / 6.0;
    float w = max(0.006, px * 0.6);
    float net = max(exp(-g.x * g.x / (w * w)), exp(-g.y * g.y / (w * w)));
    float knot = exp(-dot(g, g) / (w * w * 5.0));
    return (0.10 + 0.42 * net + 0.9 * knot) * exp(-behind * 2.1);
}

void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float depth = texture(DepthSampler, uv).r;
    vec4 w4 = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 p = w4.xyz / w4.w;
    vec3 n = cross(dFdx(p), dFdy(p));
    if (depth >= 1.0) discard;
    vec3 off = p - Foot;
    if (dot(off, off) > 400.0) discard;
    // (a mark on the ground: not on what hangs over it, the leg that fires. Near the ground anything takes it: whoever
    // stands there, water)
    bool block = true;
    if (OnBlocks > 0.0 && off.y > 1.2) {
        vec4 b4 = InvViewProj * vec4(uv * 2.0 - 1.0, texture(BlocksSampler, uv).r * 2.0 - 1.0, 1.0);
        block = length(p) > length(b4.xyz / b4.w) - 0.3;
        if (!block && OnBlocks > 0.75) discard;
    }
    vec3 q = p - Tip;
    float z = dot(q, Dir);
    if (z < 1.0 || (Within > 0.0 && length(q) > Within * 1.15)) discard;
    float nl = length(n);
    n = nl > 1e-9 ? n / nl : vec3(0.0, 1.0, 0.0);
    if (dot(n, p) > 0.0) n = -n;

    float stretch = Body.x / z;
    vec2 a = vec2(dot(q, Side), dot(q, Up)) * stretch;
    float px = clamp(length(p) * 1.5 / ScreenSize.y * stretch, 0.002, 0.2);
    float facing = -dot(n, normalize(q));
    float lit = facing <= 0.02 || !block ? 0.0 : 0.45 + 0.55 * facing;

    // is it them, or what is behind them (in their shadow)?
    bool them = length(off.xz) < Body.y + 0.35 && off.y > 0.06 && off.y < Wave.w + 0.25;
    if (!them && z > Body.x - 0.4) {
        vec2 s = vec2(abs(a.x) - Body.y, max(Body.z - a.y, a.y - Body.w));
        lit *= smoothstep(-0.02, 0.05, max(s.x, s.y));
    }

    float w = max(0.016, px * 0.9);
    float acrossH = 1.0 - smoothstep(Fan.x * 0.9, Fan.x, abs(a.x)), acrossV = 1.0 - smoothstep(Fan.y * 0.9, Fan.y, abs(a.y));
    float line = thread(a.y - Lines.x, w) * Power.x * acrossH + thread(a.y - Lines.y, w) * Power.y * acrossH + thread(a.x - Lines.z, w) * Power.z * acrossV;
    float left = trail(a, (Lines.x - a.y) * Going.x, px) * Power.x * acrossH + trail(a, (Lines.y - a.y) * Going.y, px) * Power.y * acrossH
            + trail(a, (Lines.z - a.x) * Going.z, px) * Power.z * acrossV;

    // the mark: three arcs turning one way, a ring of ticks in them turning the other
    if (Mark.z > 0.001) {
        float r = length(a), t = atan(a.y, a.x) / 6.2831853;
        float arcs = abs(fract(t * 3.0 + Mark.y) - 0.5), ticks = abs(fract(t * 24.0 - Mark.y * 5.0) - 0.5);
        float mark = thread(r - Mark.x, w * 1.5) * smoothstep(0.36, 0.34, arcs)
                + 0.7 * smoothstep(0.14, 0.1, ticks) * smoothstep(0.0, w, r - Mark.x * 0.78) * smoothstep(0.0, w, Mark.x * 0.88 - r)
                + 0.5 * thread(r - Mark.x * 0.7, w * 0.8)
                + 0.9 * thread(abs(a.y), w * 1.2) * step(Mark.x * 1.06, r) * step(r, Mark.x * 1.4)
                + 0.9 * thread(abs(a.x), w * 1.2) * step(Mark.x * 1.06, r) * step(r, Mark.x * 1.4);
        line += mark * Mark.z;
        left += Mark.w * exp(-r * r / (Mark.x * Mark.x * 1.2));
    }

    // the ring running out over the ground from their feet, what it passes glowing a moment
    float ring = 0.0;
    if (Wave.y > 0.001) {
        float r = length(off);
        float d = Wave.x - r;
        ring = (thread(d, max(0.05, px)) + (d > 0.0 ? 0.35 * exp(-d * 1.3) : 0.0)) * Wave.y;
    }

    // a laser's grain on what it lights, a texture's pixel each
    float grain = 0.62 + 0.76 * hash(floor((p - n * 0.01 + Grain) * 16.0) + 0.5);
    float haze = Wave.z * exp(-dot(off, off) * Spread) * (0.4 + 0.6 * max(facing, 0.0));
    float all = (line + left) * lit * grain + ring * (0.5 + 0.5 * grain) + haze;
    if (all < 0.004) discard;
    float hot = clamp((line * lit * grain + ring * 0.4) - 0.55, 0.0, 1.2);
    vec3 c = Tint * all + (Tint.b > Tint.r ? vec3(0.62, 0.78, 0.9) : vec3(0.9, 0.75, 0.62)) * hot;
    fragColor = vec4(c, clamp(all * 0.5, 0.0, 0.7));
}
