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
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 31.41);
    return fract(p.x * p.y);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * noise2(p);
        p = rot * p * 2.04 + vec2(5.2, 1.3);
        amp *= 0.5;
    }
    return v;
}

float voronoiEdge(vec2 p) {
    vec2 n = floor(p);
    vec2 f = fract(p);
    vec2 mr, mg;
    float md = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < md) {
                md = d;
                mr = r;
                mg = g;
            }
        }
    }
    md = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            vec2 r = g + o - f;
            if (dot(mg - g, mg - g) > 0.0001) {
                md = min(md, dot(0.5 * (mr + r), normalize(r - mr)));
            }
        }
    }
    return md;
}

void main() {
    float r = length(texCoord0);
    if (r >= 1.0) {
        discard;
    }

    float angle = atan(texCoord0.y, texCoord0.x);
    float fade = clamp(vertexColor.a * ColorModulator.a, 0.0, 1.0);
    if (fade <= 0.002) {
        discard;
    }

    float nWarp = fbm(texCoord0 * 3.2 + vec2(1.4, -2.7));
    float warpedR = r + (nWarp - 0.5) * 0.24;

    float streakNoise = fbm(vec2(angle * 4.5, r * 1.8) + vec2(2.3, 0.7));
    float rays = smoothstep(0.32, 0.85, streakNoise) * (1.0 - smoothstep(0.28, 0.96, r));

    vec2 crackCoord = texCoord0 * 3.6 + (vec2(nWarp, fbm(texCoord0 * 4.1 + 7.2)) - 0.5) * 0.48;
    float edge = voronoiEdge(crackCoord);
    float crackMask = (1.0 - smoothstep(0.015, 0.095, edge)) * (1.0 - smoothstep(0.22, 0.82, r));
    float radialCrack = pow(abs(sin(angle * 6.0 + nWarp * 4.8)), 14.0) * (1.0 - smoothstep(0.10, 0.72, r));
    float cracks = clamp(crackMask + radialCrack * 0.92, 0.0, 1.0);

    #ifdef BH_SCORCH_CRACKS
    float time = TextureMat[0][0];
    float pulse = 0.88 + 0.12 * sin(time * 7.0 + nWarp * 8.0);
    float centerHeat = exp(-warpedR * warpedR * 12.5) * 0.95;
    float glow = (cracks * 1.15 + centerHeat * 0.85) * pulse;
    if (glow <= 0.005) {
        discard;
    }
    vec3 baseCol = vertexColor.rgb * ColorModulator.rgb;
    vec3 whiteHot = vec3(1.0, 0.96, 0.90);
    vec3 rgb = mix(baseCol, whiteHot, clamp((centerHeat * 0.65 + cracks * 0.42) * fade, 0.0, 1.0));
    float alpha = clamp(glow * fade, 0.0, 1.0);
    #else
    float centerChar = 1.0 - smoothstep(0.08, 0.58, warpedR);
    float midScorch = (1.0 - smoothstep(0.28, 0.92, warpedR)) * 0.58;
    float outerRing = exp(-pow((warpedR - 0.68) * 7.5, 2.0)) * 0.34;
    float density = clamp(centerChar * 0.90 + midScorch * (0.45 + 0.55 * nWarp) + rays * 0.42 + outerRing + cracks * 0.48, 0.0, 1.0);
    density *= (1.0 - smoothstep(0.76, 1.0, r));

    vec3 ashColor = mix(vec3(0.02, 0.018, 0.025), vec3(0.09, 0.075, 0.08), nWarp * (1.0 - centerChar * 0.7));
    vec3 rgb = ashColor;
    float alpha = clamp(density * fade * 0.86, 0.0, 1.0);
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
