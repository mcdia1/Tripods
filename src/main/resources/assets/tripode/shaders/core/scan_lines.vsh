#version 150

// The whole screen (its corners given straight in screen space; only the part round whom it scans is kept: ScanLight).
in vec3 Position;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
}
