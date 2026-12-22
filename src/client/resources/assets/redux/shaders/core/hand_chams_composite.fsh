#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 hsv2rgb(vec3 c) {
    vec4 k = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + k.xyz) * 6.0 - k.www);
    return c.z * mix(k.xxx, clamp(p - k.xxx, 0.0, 1.0), c.y);
}

float evalNeonWave1(vec2 uv, float timeSec) {
    return 0.065 * sin(uv.y * 24.0 - timeSec * 3.4 + uv.x * 11.0)
         + 0.030 * cos(uv.y * 41.0 + timeSec * 2.3);
}

float evalNeonWave2(vec2 uv, float timeSec) {
    return 0.095 * cos(uv.y * 20.0 + timeSec * 2.8 - uv.x * 12.0)
         + 0.040 * sin(uv.y * 34.0 - timeSec * 3.7);
}

float sampleSilAA(vec2 uv, vec2 texel) {
    vec2 stepUv = texel * 1.1;
    float s = texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).a * 0.25;
    s += (texture(Sampler0, clamp(uv + vec2(-stepUv.x, 0.0), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2( stepUv.x, 0.0), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2(0.0, -stepUv.y), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2(0.0,  stepUv.y), vec2(0.001), vec2(0.999))).a) * 0.125;
    s += (texture(Sampler0, clamp(uv + vec2(-stepUv.x, -stepUv.y), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2( stepUv.x, -stepUv.y), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2(-stepUv.x,  stepUv.y), vec2(0.001), vec2(0.999))).a
        + texture(Sampler0, clamp(uv + vec2( stepUv.x,  stepUv.y), vec2(0.001), vec2(0.999))).a) * 0.0625;
    return s;
}

void main() {
    vec2 maskSize = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / maskSize;
    vec2 texel = 1.0 / maskSize;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    vec3 secondaryRgb = TextureMat[0].rgb;
    float styleMode = TextureMat[0].w;
    float detailMix = TextureMat[1].x;
    float outlineMode = TextureMat[1].y;
    float outlinePx = TextureMat[1].z;
    float bloomStrength = TextureMat[1].w;
    float timeSec = TextureMat[2].x;
    vec3 headGlowRgb = TextureMat[2].yzw;
    float masterAlpha = ColorModulator.a;

    float bloomRaw = (bloomStrength > 0.01 || outlineMode > 1.5) ? clamp(texture(Sampler1, clampedUv).r, 0.0, 1.0) : 0.0;
    float sdfGradLen = max(length(vec2(dFdx(bloomRaw), dFdy(bloomRaw))), 0.0025);

    vec4 src = texture(Sampler0, clampedUv);
    float aaSil = sampleSilAA(uv, texel);

    float iso1 = clamp(0.49 + evalNeonWave1(uv, timeSec), 0.14, 0.86);
    float bodyCov = outlineMode > 1.5
        ? smoothstep(iso1 - 0.028, iso1 + 0.032, bloomRaw)
        : aaSil;

    float bloomSmooth = bloomStrength > 0.01 ? pow(bloomRaw, 1.18) * smoothstep(0.002, 0.10, bloomRaw) : 0.0;
    float outerBloom = bloomSmooth * (1.0 - bodyCov * 0.65);

    if (bodyCov <= 0.003 && outerBloom <= 0.002 && (outlineMode <= 1.5 || bloomRaw <= 0.05)) {
        discard;
    }

    float outlineAmt = 0.0;
    float outlineWhiteMix = 0.24;
    if (outlineMode > 1.5) {
        float pxW = max(1.0, outlinePx * 1.15);
        float iso2 = clamp(0.39 + evalNeonWave2(uv, timeSec), 0.12, 0.84);

        float dPx1 = abs(bloomRaw - iso1) / sdfGradLen;
        float dPx2 = abs(bloomRaw - iso2) / sdfGradLen;

        float core1 = exp(-(dPx1 * dPx1) / max(0.8, pxW * pxW * 0.72));
        float halo1 = exp(-(dPx1 * dPx1) / max(4.0, pxW * pxW * 5.2)) * 0.52;
        float core2 = exp(-(dPx2 * dPx2) / max(0.7, pxW * pxW * 0.58));
        float halo2 = exp(-(dPx2 * dPx2) / max(3.5, pxW * pxW * 4.4)) * 0.44;

        float bandMask = smoothstep(0.06, 0.22, bloomRaw) * smoothstep(0.96, 0.78, bloomRaw);
        float totalCore = min(1.3, core1 + core2);
        float totalHalo = min(1.0, halo1 + halo2);
        outlineAmt = (totalCore * 0.95 + totalHalo * 0.65) * bandMask;
        outlineWhiteMix = clamp(0.16 + totalCore * 0.68, 0.16, 0.86);
    } else if (outlineMode > 0.5 && aaSil > 0.01) {
        float ring1 = 0.0;
        float ring2 = 0.0;
        float r1 = max(0.65, outlinePx * 0.62);
        float r2 = max(1.10, outlinePx * 1.18);
        for (int i = 0; i < 16; i++) {
            float ang = float(i) * 0.39269908169;
            vec2 dir = vec2(cos(ang), sin(ang)) * texel;
            ring1 += texture(Sampler0, clamp(uv + dir * r1, vec2(0.001), vec2(0.999))).a;
            ring2 += texture(Sampler0, clamp(uv + dir * r2, vec2(0.001), vec2(0.999))).a;
        }
        float avgCov = (ring1 * 0.58 + ring2 * 0.42) / 16.0;
        float innerGrad = smoothstep(0.04, 0.62, 1.0 - avgCov);
        float outerAA = smoothstep(0.03, 0.55, aaSil);
        outlineAmt = innerGrad * outerAA;
    }

    float fillStrength = TextureMat[3].x;
    float outlineBright = TextureMat[3].y;
    bool isHandChams = TextureMat[3].z > 0.5;
    float fadeMult = clamp(TextureMat[3].w, 0.0, 1.0);

    vec3 gradColor;
    vec3 outlineColorBase;
    if (abs(styleMode - 2.0) < 0.25) {
        float hue = fract(uv.x * 0.85 + uv.y * 0.65 - timeSec * 0.24);
        gradColor = hsv2rgb(vec3(hue, 0.80, 1.0));
        outlineColorBase = hsv2rgb(vec3(fract(hue + 0.10), 0.72, 1.0));
    } else if (styleMode < 0.5) {
        float wave = 0.5 + 0.5 * cos((uv.x * 9.5 + uv.y * 7.5) - timeSec * 1.85);
        float smoothWave = wave * wave * (3.0 - 2.0 * wave);
        float crest = wave * wave * wave;
        gradColor = mix(ColorModulator.rgb, secondaryRgb, smoothWave);
        gradColor = mix(gradColor, headGlowRgb, crest * 0.32);

        float waveOut = 0.5 + 0.5 * sin((uv.x * 9.5 + uv.y * 7.5) - timeSec * 2.15);
        outlineColorBase = mix(ColorModulator.rgb, secondaryRgb, waveOut * waveOut * (3.0 - 2.0 * waveOut));
    } else {
        float wave = 0.5 + 0.5 * cos((uv.x * 8.0 + uv.y * 6.0) - timeSec * 1.65);
        float smoothWave = wave * wave * (3.0 - 2.0 * wave);
        float crest = wave * wave * wave;
        gradColor = mix(ColorModulator.rgb, vec3(1.0), smoothWave * 0.18 + crest * 0.16);
        outlineColorBase = gradColor;
    }

    float dither = (hash12(gl_FragCoord.xy) - 0.5) * 0.004 * smoothstep(0.0, 0.05, outerBloom);

    vec3 insideGlow;
    vec3 outlineGlow;
    vec3 bloomGlow;
    float outAlpha = 1.0;
    if (isHandChams) {
        float fillCov = bodyCov * fillStrength * masterAlpha;
        float outCov = outlineAmt * outlineBright * masterAlpha;
        float blmCov = max(0.0, outerBloom * bloomStrength * masterAlpha + dither * masterAlpha);
        insideGlow = gradColor * fillCov;
        outlineGlow = mix(outlineColorBase, vec3(1.0), outlineWhiteMix) * outCov;
        bloomGlow = gradColor * blmCov;
        outAlpha = clamp(max(fillCov, max(outCov, blmCov)), 0.0, 1.0) * fadeMult;
    } else {
        float detailMask = bodyCov * min(1.0, aaSil);
        insideGlow = gradColor * (bodyCov * (0.26 + 0.18 * masterAlpha)) + src.rgb * (detailMask * detailMix * 0.72);
        outlineGlow = mix(outlineColorBase, vec3(1.0), outlineWhiteMix) * (outlineAmt * (0.85 + 0.28 * masterAlpha));
        bloomGlow = gradColor * max(0.0, outerBloom * bloomStrength * (0.72 + 0.28 * masterAlpha) + dither);
    }

    vec3 totalRgb = (insideGlow + outlineGlow + bloomGlow) * fadeMult;
    if (dot(totalRgb, vec3(0.3333)) <= 0.001 && (!isHandChams || outAlpha <= 0.002)) {
        discard;
    }

    fragColor = vec4(totalRgb, outAlpha);
}
