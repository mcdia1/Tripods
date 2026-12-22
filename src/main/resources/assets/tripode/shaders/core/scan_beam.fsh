#version 150

// The scan laser's light in the air (ScanLight): what it is goes by uv.x, in steps of 8 (0 a beam, 1 a sheet of light
// fanned out, 2 a glow, 3 a streak across the glow, 4 the heat ray, 5 a ring), and across it -1 to 1 round the middle of its step. The colour's
// alpha is how strong. Added on to what is there, its brightest hiding it a little too (or it would not show by day).

uniform float Clock;

in vec2 uv;
in vec4 tint;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    float kind = floor((uv.x + 4.0) / 8.0);
    float x = uv.x - kind * 8.0, y = uv.y;
    float glow = 0.0, core = 0.0;
    if (kind < 0.5) {
        // a beam: a white-hot thread in a red haze, pulses racing down it
        float pulse = pow(0.5 + 0.5 * sin(y * 0.9 - Clock * 34.0), 10.0);
        core = exp(-x * x * 110.0) * (0.85 + 0.5 * pulse);
        glow = (exp(-x * x * 9.0) * 0.42 + exp(-abs(x) * 9.0) * 0.35) * (0.8 + 0.7 * pulse);
        float edge = 1.0 - smoothstep(0.75, 1.0, abs(x));
        core *= edge;
        glow *= edge;
    } else if (kind < 1.5) {
        // a sheet: the smoke and dust of the air drifting through it, finely raked from its source, its edges brighter
        float smoke = noise(vec2(x * 3.0 + Clock * 0.35, y * 0.45 - Clock * 1.1)) * 0.6 + noise(vec2(x * 9.0 - Clock * 0.5, y * 1.3 - Clock * 2.3)) * 0.4;
        float rake = 0.72 + 0.28 * noise(vec2(x * 46.0, Clock * 5.0));
        glow = (0.12 + 1.05 * smoke * smoke) * rake;
        glow += 0.5 * smoothstep(0.95, 0.995, abs(x));
        // specks of dust catching it
        vec2 cell = vec2(x * 60.0, y * 5.0 - Clock * 1.5);
        float speck = step(0.988, hash(floor(cell) + floor(Clock * 3.0) * 7.0));
        core = speck * 0.55 * smoothstep(0.5, 0.1, length(fract(cell) - 0.5));
    } else if (kind < 2.5) {
        // a glow: a hot heart, a soft halo, thin rays turning in it
        float r = length(vec2(x, y));
        if (r >= 1.0) discard;
        float a = atan(y, x);
        float rays = pow(0.5 + 0.5 * sin(a * 6.0 + Clock * 1.7), 6.0) + 0.6 * pow(0.5 + 0.5 * sin(a * 10.0 - Clock * 2.6), 8.0);
        float fall = 1.0 - r;
        core = exp(-r * r * 190.0) * 1.3;
        glow = fall * fall * fall * (0.4 + 0.35 * rays * smoothstep(0.02, 0.2, r)) + exp(-r * r * 40.0) * 0.6;
    } else if (kind > 3.5 && kind < 4.5) {
        // the heat ray: a white-hot core, ragged flame tearing along it, two threads of light winding round it
        float n = noise(vec2(x * 3.5, y * 0.55 - Clock * 30.0)), m = noise(vec2(x * 8.0 + 7.0, y * 1.6 - Clock * 62.0));
        float ragged = abs(x) + (n - 0.5) * 0.26;
        float pulse = pow(0.5 + 0.5 * sin(y * 0.35 - Clock * 38.0), 6.0);
        float turn = y * 0.5 - Clock * 27.0, wind = 0.42 + 0.05 * n;
        float d1 = (x - wind * sin(turn)) * 15.0, d2 = (x + wind * sin(turn)) * 15.0;
        float near1 = 0.6 + 0.4 * cos(turn);
        core = exp(-ragged * ragged * 70.0) * (1.0 + 0.5 * pulse + 0.3 * m);
        core += 0.55 * exp(-d1 * d1) * near1 + 0.55 * exp(-d2 * d2) * (1.2 - near1);
        glow = exp(-ragged * ragged * 9.0) * (0.5 + 0.75 * m) + 0.3 * exp(-abs(x) * 3.2) * (0.8 + 0.5 * pulse);
        glow += 0.5 * (exp(-abs(d1) * 0.35) * near1 + exp(-abs(d2) * 0.35) * (1.2 - near1));
        float edge = 1.0 - smoothstep(0.7, 1.0, abs(x));
        core *= edge;
        glow *= edge;
    } else if (kind > 4.5) {
        // a ring, thrown out: its rim bright, a haze within it
        float r = length(vec2(x, y));
        if (r >= 1.0) discard;
        float a = atan(y, x), d = (r - 0.82) * 22.0;
        float torn = 0.55 + 0.75 * noise(vec2(a * 4.0, Clock * 6.0 + r * 3.0));
        core = exp(-d * d) * 0.45 * torn;
        glow = exp(-d * d * 0.2) * 0.8 * torn + 0.16 * smoothstep(0.25, 0.8, r) * (1.0 - smoothstep(0.84, 1.0, r));
    } else {
        // a streak across it, as a lens makes of a light too strong for it
        float along = max(0.0, 1.0 - abs(x));
        core = exp(-y * y * 900.0) * pow(along, 7.0) * 0.8;
        glow = exp(-y * y * 160.0) * along * along * 0.6;
    }
    float k = tint.a;
    vec3 hot = mix(tint.rgb, tint.b > tint.r ? vec3(0.78, 0.9, 1.0) : vec3(1.0, 0.86, 0.78), 0.82);
    vec3 c = (tint.rgb * glow + hot * core) * k;
    float most = max(c.r, max(c.g, c.b));
    if (most < 0.002) discard;
    c += (hash(gl_FragCoord.xy) - 0.5) / 255.0;
    fragColor = vec4(c, clamp(most * 0.55, 0.0, 0.8));
}
