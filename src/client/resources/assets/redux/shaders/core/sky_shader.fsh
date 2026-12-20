#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec3 skyDir;
#ifdef SKY_PLASMA
layout(location = 1) flat in vec3 plasmaP1;
layout(location = 2) flat in vec3 plasmaP2;
layout(location = 3) flat in vec3 plasmaP3;
#endif

layout(location = 0) out vec4 fragColor;

const float PI = 3.1415926435;

#ifdef SKY_PLASMA
vec3 evalPlasma(vec3 rd, float iTime) {
    vec3 p0 = rd * 140.0;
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
    float val = mix(0.10, 1.0, pow(max(wave, 0.0001), 1.15));
    return vec3(val);
}
#endif

#ifdef SKY_AURORA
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

vec3 nmzHash33(vec3 q) {
    uvec3 p = uvec3(ivec3(q));
    p = p * uvec3(374761393U, 1103515245U, 668265263U) + p.zxy + p.yzx;
    p = p.yzx * (p.zxy ^ (p >> 3U));
    return vec3(p ^ (p >> 16U)) * (1.0 / vec3(0xffffffffU));
}

vec3 stars(in vec3 p) {
    vec3 c = vec3(0.0);
    vec3 sp = p * 135.0;

    for (int i = 0; i < 4; i++) {
        vec3 q = fract(sp) - 0.5;
        vec3 id = floor(sp);
        vec2 rn = nmzHash33(id).xy;
        float fi = float(i);
        float c2 = 1.0 - smoothstep(0.0, 0.6, length(q));
        c2 *= step(rn.x, 0.0005 + fi * fi * 0.001);
        c += vec3(c2);
        sp *= 1.3;
    }
    return c * c * 0.85;
}

vec3 bg(in vec3 rd) {
    float sd = dot(normalize(vec3(-0.5, -0.6, 0.9)), rd) * 0.5 + 0.5;
    float sd2 = sd * sd;
    sd = sd2 * sd2 * sd;
    return mix(vec3(0.06), vec3(0.14), sd) * 0.63;
}

vec3 evalAurora(vec3 rd) {
    vec3 ro = vec3(0.0, 0.0, -6.7);
    mat2 dgRot = mat2(ModelOffset.y, ModelOffset.z, -ModelOffset.z, ModelOffset.y);
    float fade = smoothstep(0.0, 0.01, abs(rd.y)) * 0.1 + 0.9;
    vec3 col;

    if (rd.y > 0.0) {
        col = bg(rd) * fade;
        vec4 aur = smoothstep(0.0, 1.5, aurora(ro, rd, dgRot, 28, 1.75, 0.9241893, 3.494)) * fade;
        if (aur.a < 0.97) {
            col += stars(rd);
        }
        col = col * (1.0 - aur.a) + aur.rgb;
    } else {
        vec3 rrd = vec3(rd.x, abs(rd.y), rd.z);
        col = bg(rrd) * fade * 0.6;
        vec4 aur = smoothstep(0.0, 2.5, aurora(ro, rrd, dgRot, 14, 3.4, 0.8579647, 6.816));
        if (aur.a < 0.90) {
            col += stars(rrd) * 0.1;
        }
        col = col * (1.0 - aur.a) + aur.rgb;
        vec3 pos = ro + ((0.5 - ro.y) / max(rrd.y, 0.001)) * rrd;
        float nz2 = triNoise2d(pos.xz * vec2(0.5, 0.7), mat2(1.0, 0.0, 0.0, 1.0));
        col += mix(vec3(0.02), vec3(0.24), nz2 * 0.4);
    }

    return clamp(col, 0.0, 1.0);
}
#endif

void main() {
    vec3 rd = normalize(skyDir);

    float horizonT = 16.0 / max(abs(rd.y), 16.0 / 512.0);
    vec3 fogPos = rd * min(horizonT, 512.0);
    float sphericalDist = fog_spherical_distance(fogPos);
    float cylindricalDist = fog_cylindrical_distance(fogPos);
    float skyEnd = abs(FogSkyEnd);
    float fogFactor = total_fog_value(sphericalDist, cylindricalDist, 0.0, skyEnd, skyEnd, skyEnd) * FogColor.a;

    if (FogSkyEnd > 0.0 && fogFactor >= 0.998) {
        #ifdef SKY_ADDITIVE
        discard;
        #else
        fragColor = vec4(FogColor.rgb, 1.0);
        return;
        #endif
    }

    vec3 baseCol = vec3(1.0);
    #ifdef SKY_PLASMA
    baseCol = evalPlasma(rd, ModelOffset.x);
    #endif
    #ifdef SKY_AURORA
    baseCol = evalAurora(rd);
    #endif

    #ifdef SKY_ADDITIVE
    float horizonMask = FogSkyEnd > 0.0
            ? (1.0 - clamp(fogFactor, 0.0, 1.0))
            : (1.0 - clamp(fogFactor * 0.5, 0.0, 1.0));
    vec3 tinted = baseCol * ColorModulator.rgb;
    fragColor = vec4(tinted, ColorModulator.a * horizonMask);
    #else
    vec3 tinted = baseCol * (ColorModulator.rgb * ColorModulator.a);
    fragColor = apply_fog(vec4(tinted, 1.0), sphericalDist, cylindricalDist, 0.0, skyEnd, skyEnd, skyEnd, FogColor);
    #endif
}
