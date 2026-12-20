#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in vec3 localPos;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif
    return color;
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * noise2(p);
        p = rot * p * 2.06 + vec2(1.7, 9.2);
        amp *= 0.5;
    }
    return v;
}

void main() {
    float r = length(texCoord0);
    if (r >= 1.0) {
        discard;
    }

    float time = TextureMat[0][0];
    float angle = atan(texCoord0.y, texCoord0.x);

    #ifdef BH_PHOTON_RING
    float photonR = 0.34;
    float ringThin = exp(-pow((r - photonR) * 26.0, 2.0));
    float ringMid = exp(-pow((r - photonR) * 8.5, 2.0)) * 0.68;
    float outerAura = exp(-pow(max(0.0, r - photonR) * 3.1, 1.4)) * 0.52 * (1.0 - smoothstep(0.68, 1.0, r));
    float n1 = fbm(vec2(cos(angle) * 2.2, sin(angle) * 2.2) * 1.4 + vec2(time * 0.55, -time * 0.42));
    float swirl = fbm(vec2(r * 5.0 - time * 1.8, angle * 1.9 + r * 8.0 - time * 2.1));
    float arc = 0.72 + 0.45 * sin(angle * 2.0 - time * 3.4 + swirl * 2.2);

    float intensity = (ringThin * 1.35 + ringMid * (0.65 + 0.55 * n1) + outerAura * (0.55 + 0.55 * swirl)) * arc;
    intensity *= smoothstep(0.24, 0.325, r);

    vec3 hotWhite = vec3(1.0, 0.98, 1.0);
    vec3 baseCol = vertexColor.rgb * ColorModulator.rgb;
    vec3 rgb = mix(baseCol, hotWhite, clamp(ringThin * 0.92 + ringMid * 0.30, 0.0, 1.0));
    float alpha = clamp(intensity * vertexColor.a * ColorModulator.a, 0.0, 1.0);
    #else
    float innerEdge = 0.25;
    float outerEdge = 0.98;
    float bandMask = smoothstep(innerEdge, innerEdge + 0.09, r) * (1.0 - smoothstep(0.55, outerEdge, r));
    if (bandMask <= 0.002) {
        discard;
    }

    float spiral = angle + 4.8 * log(max(r, 0.08)) - time * 3.6;
    float nA = fbm(vec2(cos(spiral) * 1.8 + r * 1.5, sin(spiral) * 1.8 - time * 0.55) * 1.8);
    float nB = fbm(vec2(r * 7.2 + time * 1.6, cos(spiral * 2.0) * 1.4 + sin(spiral * 2.0) * 1.4));
    float filaments = smoothstep(0.18, 0.85, nA * 0.65 + nB * 0.50);

    float innerHeat = exp(-pow(max(0.0, r - (innerEdge + 0.04)) * 7.5, 1.35));
    float doppler = 0.72 + 0.38 * cos(angle + time * 0.35);

    vec3 baseCol = vertexColor.rgb * ColorModulator.rgb;
    vec3 whiteHot = vec3(1.0, 0.97, 0.94);
    float heat = clamp(innerHeat * 0.85 + filaments * 0.32, 0.0, 1.0);
    vec3 rgb = mix(baseCol * 0.85, whiteHot, heat * 0.82);

    float intensity = bandMask * (0.28 + 0.95 * filaments + innerHeat * 0.95) * doppler;
    float alpha = clamp(intensity * vertexColor.a * ColorModulator.a, 0.0, 1.0);
    #endif

    if (alpha <= 0.002) {
        discard;
    }

    vec4 color = vec4(rgb, alpha);

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
