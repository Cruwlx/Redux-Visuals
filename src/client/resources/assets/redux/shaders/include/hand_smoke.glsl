float smokeHash(vec2 cell) {
    vec3 q = fract(cell.xyx * vec3(0.1031, 0.11369, 0.13787));
    q += dot(q, q.yzx + 19.19);
    return fract((q.x + q.y) * q.z);
}

float smokeNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(smokeHash(cell), smokeHash(cell + vec2(1, 0)), f.x);
    float b = mix(smokeHash(cell + vec2(0, 1)), smokeHash(cell + vec2(1, 1)), f.x);
    return mix(a, b, f.y);
}

// x is the shared silhouette threshold, y controls local thickness, z is mist density.
vec3 smokeProfile(vec2 uv, vec2 texel, float field, float time) {
    if (field <= 0.05 || field >= 0.95) return vec3(0.48, 0.0, 0.0);
    vec2 p = uv * vec2(texel.y / texel.x, 1.0) * 13.0;
    float drift = smokeNoise(p + vec2(0.31, -0.54) * time) - 0.5;
    vec2 warped = p + vec2(0.85, 0.53) * drift;
    float curl = smokeNoise(warped * 2.4 + vec2(-0.45, 0.72) * time);
    float bend = 0.18 * drift + 0.062 * (curl - 0.5);
    float mist = smokeNoise(warped * 5.2 - vec2(0.25, 0.8) * time);
    return vec3(0.48 + bend, curl, mist);
}

float smokeCoverage(float field, float threshold) {
    return smoothstep(threshold, threshold + 0.055, field);
}

vec2 handSmoke(vec3 profile, float field, float slope, float width) {
    float edge = smoothstep(0.05, 0.23, field) * (1.0 - smoothstep(0.74, 0.95, field));
    float distancePx = abs(field - profile.x) / slope;
    float curl = profile.y;
    float mist = profile.z;
    float radius = max(0.8, width * (1.02 + 0.30 * curl));
    float d = distancePx / radius;
    float core = exp(-d * d);
    float density = 0.46 + 0.52 * curl + 0.30 * mist;
    float haze = exp(-d * 0.36) * density;
    return vec2((1.22 * core + 0.76 * haze) * edge, 0.09 + 0.87 * core);
}
