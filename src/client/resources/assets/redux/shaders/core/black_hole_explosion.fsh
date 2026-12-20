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
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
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
        p = rot * p * 2.05 + vec2(3.1, 7.4);
        amp *= 0.5;
    }
    return v;
}

void main() {
    float time = TextureMat[0][0];
    vec3 baseCol = vertexColor.rgb * ColorModulator.rgb;
    float lifeAlpha = clamp(vertexColor.a * ColorModulator.a, 0.0, 1.0);

    #ifdef BH_SMOKE
    float d = length(texCoord0);
    if (d >= 1.0) {
        discard;
    }
    vec2 p = texCoord0 * 2.35;
    float warp = fbm(p * 0.9 + vec2(time * 0.28, -time * 0.22));
    float cloud = fbm(p * 1.35 + vec2(warp * 1.4 - time * 0.24, warp * 1.1 + time * 0.18));
    float radial = 1.0 - smoothstep(0.18, 0.98, d);
    float density = smoothstep(0.24, 0.82, cloud * 0.82 + radial * 0.62) * radial;
    density = smoothstep(1.0 - lifeAlpha * 1.18, 1.0 - lifeAlpha * 0.15 + 0.35, density + 0.15 * radial);

    float underGlow = clamp(smoothstep(0.25, -0.65, texCoord0.y) * radial * lifeAlpha * 1.15, 0.0, 1.0);
    vec3 darkAsh = vec3(0.055, 0.050, 0.068);
    vec3 midSmoke = mix(darkAsh, baseCol * 0.42, 0.30 * lifeAlpha);
    vec3 rgb = mix(midSmoke, mix(baseCol, vec3(1.0, 0.92, 0.82), 0.35), underGlow * 0.68);
    float alpha = clamp(density * lifeAlpha * 0.88, 0.0, 1.0);
    #elif defined(BH_SHOCKWAVE)
    float v = clamp(texCoord0.y, 0.0, 1.0);
    float u = texCoord0.x;
    float turb = fbm(vec2(u * 5.0 + time * 0.8, v * 4.0 - time * 2.4));
    float band = exp(-pow((v - 0.18) * 5.2, 2.0)) + exp(-pow((v - 0.52) * 3.8, 2.0)) * 0.55;
    float edgeFade = smoothstep(0.0, 0.12, v) * (1.0 - smoothstep(0.72, 1.0, v));
    float intensity = (band * 0.85 + 0.35 * turb) * edgeFade;
    vec3 rgb = mix(baseCol, vec3(1.0, 0.98, 1.0), clamp(band * 0.65, 0.0, 1.0));
    float alpha = clamp(intensity * lifeAlpha, 0.0, 1.0);
    #else
    vec2 uv = texCoord0 * 3.4;
    float n1 = fbm(uv + vec2(time * 0.85, -time * 1.15));
    float n2 = fbm(uv * 2.15 + vec2(n1 * 2.2 - time * 1.45, n1 * 1.8 + time * 0.95));
    float plasma = clamp(n1 * 0.45 + n2 * 0.72, 0.0, 1.0);

    float erode = smoothstep(clamp(1.0 - lifeAlpha * 1.35, 0.0, 0.95), 1.0, plasma + lifeAlpha * 0.35);
    float hotCore = smoothstep(0.45, 0.96, plasma) * smoothstep(0.20, 0.90, lifeAlpha);
    float filament = smoothstep(0.30, 0.78, n2) * (1.0 - smoothstep(0.80, 1.0, n2) * 0.25);

    vec3 ember = baseCol * 0.55;
    vec3 whiteHot = vec3(1.0, 0.97, 0.90);
    vec3 rgb = mix(ember, baseCol * 1.15, filament);
    rgb = mix(rgb, whiteHot, clamp(hotCore * 0.92, 0.0, 1.0));

    float alpha = clamp((erode * 0.88 + hotCore * 0.40) * lifeAlpha, 0.0, 1.0);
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
