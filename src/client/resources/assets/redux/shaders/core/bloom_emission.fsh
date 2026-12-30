#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in vec3 worldPos;
layout(location = 0) out vec4 fragColor;

float hash(float cell) {
    return fract(sin(cell * 127.1 + 74.7) * 43758.5453);
}

float smokeNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float i = cell.x + cell.y * 41.0;
    return mix(mix(hash(i), hash(i + 1.0), f.x),
               mix(hash(i + 41.0), hash(i + 42.0), f.x), f.y);
}

vec3 smokeLight(float arc, float across, vec3 tint) {
    vec2 flow = TextureMat[0].xy;
    vec2 uv = vec2(arc * 6.0, across * 3.2);
    float curl = smokeNoise(uv + flow * 0.65);
    float filaments = smokeNoise(uv * vec2(2.2, 1.75) + vec2(curl * 1.5, -curl) - flow * 0.8);
    float shape = smokeNoise(vec2(arc * 3.1, 5.0) + flow * 0.7);
    float center = -0.29 - shape * 0.16;
    float width = mix(0.23, 0.39, shape);
    float body = exp(-pow(abs(across - center) / width, 2.0));
    float fringe = exp(-pow(abs(across - center + 0.10) / (width * 1.35), 2.0));
    float wisps = smoothstep(0.20, 0.84, curl * 0.62 + filaments * 0.38);
    vec3 blue = mix(vec3(0.20, 0.37, 0.95), vec3(0.46, 0.37, 0.91), filaments);
    blue = mix(blue, tint, 0.12);
    return blue * (body * (0.17 + 0.57 * wisps) + fringe * (0.07 + 0.12 * curl));
}

void main() {
    if (texCoord0.y > 8.5) {
        // A radial profile stays centred when the camera-facing ribbon changes handedness.
        float across = texCoord0.y - 10.0;
        float radius = abs(across);
        float arc = texCoord0.x * 0.25;
        vec2 flow = TextureMat[0].xy;
        float curls = smokeNoise(vec2(arc * 9.0, radius * 2.1) + flow);
        float sigma = mix(0.080, 0.116, curls);
        float viewHeight = abs(worldPos.y) / max(length(worldPos), 0.001);
        float overhead = smoothstep(0.52, 0.93, viewHeight);
        vec2 gradient = vec2(dFdx(across), dFdy(across));
        float pixelSpan = length(gradient);
        float aa = min(pixelSpan * 0.60, 0.85);
        float width = sqrt(sigma * sigma + aa * aa);
        // Keep a minimum projected core width from steep angles.
        width = max(width, min(pixelSpan * mix(0.72, 1.35, overhead), 0.48));
        float core = exp(-across * across / (width * width)) * max(mix(0.62, 0.90, overhead), sigma / width);
        float taper = 1.0 - smoothstep(0.44, 1.0, radius);
        float distanceFade = TextureMat[0].w > 0.5
                           ? min(TextureMat[0].z, 1.0)
                           : smoothstep(0.28, 0.95, length(worldPos));
        float visibility = vertexColor.a * taper * taper * distanceFade;
        vec3 coreColor = mix(vertexColor.rgb, vec3(1.0), smoothstep(0.12, 0.88, core) * 0.9);
        vec3 wisps = (smokeLight(arc, radius, vertexColor.rgb) + smokeLight(arc, -radius, vertexColor.rgb)) * 0.5;
        float envelope = exp(-radius * 3.4) * mix(0.53, 0.92, curls);
        fragColor = vec4((coreColor * core * mix(1.22, 1.85, overhead) + wisps * 0.53) * visibility,
                         (envelope * 0.63 + core * 0.27) * visibility * TextureMat[0].z);
        return;
    }
    vec2 uv = texCoord0 - vec2(0.0, 3.0);
    float radius = length(uv);
    float coverage = (1.0 - smoothstep(0.54, 1.0, radius))
                     * vertexColor.a * smoothstep(0.25, 0.70, length(worldPos));
    float sigma = max(0.18, fwidth(radius) * 0.8);
    float core = exp(-radius * radius / (sigma * sigma));
    float mist = exp(-radius * radius * 4.8);
    vec3 tint = mix(vec3(0.37, 0.43, 0.94), vertexColor.rgb, 0.55);
    vec3 coreColor = mix(vertexColor.rgb, vec3(1.0), core * 0.85);
    fragColor = vec4((coreColor * core * 1.25 + tint * mist * 0.32) * coverage,
                     (mist * 0.52 + core * 0.25) * coverage);
}
