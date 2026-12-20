#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in vec3 viewPos;
layout(location = 5) in vec3 localPos;
#ifdef HIT_PLASMA
layout(location = 6) flat in vec3 plasmaP1;
layout(location = 7) flat in vec3 plasmaP2;
layout(location = 8) flat in vec3 plasmaP3;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

const float PI = 3.1415926435;

#ifdef HIT_PLASMA
vec3 evalPlasma(vec3 rd, vec3 lp, float iTime) {
    vec3 p0 = rd * 140.0 + lp * 24.0;
    vec3 p1d = plasmaP1 - p0;
    vec3 p2d = plasmaP2 - p0;
    vec3 p3d = plasmaP3 - p0;

    float sum = 0.5 + 0.5 * (
        cos(length(p1d) / 30.0) +
        cos(length(p2d) / 20.0) +
        sin(length(p3d) / 25.0) * sin(p3d.x / 20.0) * sin((p3d.y + p3d.z) / 15.0)
    );

    float i = fract(sum);
    float phase = i * PI * 2.0 + iTime * 0.25;
    float wave = 0.5 + 0.5 * cos(phase);
    float val = mix(0.14, 1.0, pow(max(wave, 0.0001), 1.15));
    return vec3(val);
}
#endif

#ifdef HIT_AURORA
const mat2 m2 = mat2(0.95534, 0.29552, -0.29552, 0.95534);

float tri(in float x) {
    return clamp(abs(fract(x) - 0.5), 0.01, 0.49);
}

vec2 tri2(in vec2 p) {
    return vec2(tri(p.x) + tri(p.y), tri(p.y + tri(p.x)));
}

float triNoise2d(in vec2 p, mat2 dgRot) {
    float z = 1.8;
    float z2 = 2.5;
    float rz = 0.0;
    float px = p.x * 0.06;
    float cp = cos(px);
    float sp = sin(px);
    p = mat2(cp, sp, -sp, cp) * p;
    vec2 bp = p;

    for (int i = 0; i < 5; i++) {
        vec2 dg = tri2(bp * 1.85) * 0.75;
        dg *= dgRot;
        p -= dg / z2;

        bp *= 1.3;
        z2 *= 0.45;
        z *= 0.42;
        p *= 1.21 + (rz - 1.0) * 0.02;

        rz += tri(p.x + tri(p.y)) * z;
        p *= -m2;
    }
    if (rz <= 0.05465) {
        return 0.55;
    }
    return clamp(1.0 / pow(rz * 29.0, 1.3), 0.0, 0.55);
}

float hash21(in vec2 n) {
    return fract(sin(dot(n, vec2(12.9898, 4.1414))) * 43758.5453);
}

vec4 aurora(vec3 ro, vec3 rd, mat2 dgRot, int steps, float stepSize, float stepDecay, float scaleOut) {
    vec4 col = vec4(0.0);
    vec4 avgCol = vec4(0.0);
    float dither = 0.006 * hash21(gl_FragCoord.xy);
    float invDenom = 1.0 / (rd.y * 2.0 + 0.4);
    float decay = 0.1767767 * stepDecay;

    for (int k = 1; k <= steps; k++) {
        float fi = float(k) * stepSize;
        float of = dither * smoothstep(0.0, 15.0, fi);
        float pt = (0.8 + fi * sqrt(fi) * 0.00142 - ro.y) * invDenom - of;
        vec2 p = ro.zx + pt * rd.zx;
        float rzt = triNoise2d(p, dgRot);
        float band = 0.65 + 0.35 * sin(1.0 + fi * 0.08);
        vec4 col2 = vec4(vec3(band * rzt), rzt);
        avgCol = mix(avgCol, col2, 0.5);
        col += avgCol * (decay * smoothstep(0.0, 5.0, fi));
        decay *= stepDecay;
    }

    col *= clamp(rd.y * 15.0 + 0.4, 0.0, 1.0);
    return col * scaleOut;
}

vec3 evalAurora(vec3 rd, mat2 dgRot) {
    vec3 ro = vec3(0.0, 0.0, -6.7);
    vec3 col = vec3(0.08);
    vec4 aur = smoothstep(0.0, 1.5, aurora(ro, rd, dgRot, 20, 2.2, 0.915, 3.6));
    col = col * (1.0 - aur.a) + aur.rgb;
    return clamp(col, 0.0, 1.0);
}
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif

    return apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    vec3 baseCol = vec3(1.0);
    #ifdef HIT_PLASMA
    vec3 plasmaRd = normalize(viewPos * 0.65 + localPos * 0.35);
    baseCol = evalPlasma(plasmaRd, localPos, TextureMat[0][0]);
    #endif
    #ifdef HIT_AURORA
    vec3 auroraRd = normalize(vec3(viewPos.x / max(1.0, -viewPos.z) + localPos.x * 0.35, 0.22 + abs(localPos.y) * 0.35, -1.0));
    mat2 dgRot = mat2(TextureMat[1][1], TextureMat[2][2], -TextureMat[2][2], TextureMat[1][1]);
    baseCol = evalAurora(auroraRd, dgRot);
    #endif

    vec4 color = vec4(baseCol * vertexColor.rgb * ColorModulator.rgb, vertexColor.a * ColorModulator.a);
    if (color.a <= 0.002) {
        discard;
    }

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
