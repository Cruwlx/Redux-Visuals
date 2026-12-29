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

vec3 safeNorm(vec3 v) {
    float len = length(v);
    return len > 0.0001 ? v / len : vec3(0.0, 1.0, 0.0);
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

float sampleSdf(vec2 uv) {
    return clamp(texture(Sampler1, clamp(uv, vec2(0.001), vec2(0.999))).r, 0.0, 1.0);
}

vec2 sampleSdfGrad(vec2 uv, vec2 texel, float r) {
    vec2 dx = vec2(texel.x * r, 0.0);
    vec2 dy = vec2(0.0, texel.y * r);
    float tl = sampleSdf(uv - dx + dy);
    float t  = sampleSdf(uv + dy);
    float tr = sampleSdf(uv + dx + dy);
    float l  = sampleSdf(uv - dx);
    float ri = sampleSdf(uv + dx);
    float bl = sampleSdf(uv - dx - dy);
    float b  = sampleSdf(uv - dy);
    float br = sampleSdf(uv + dx - dy);
    float gx = (tr + 2.0 * ri + br) - (tl + 2.0 * l + bl);
    float gy = (tl + 2.0 * t + tr) - (bl + 2.0 * b + br);
    return vec2(gx, gy) * 0.25;
}

vec3 evalPalette(float phase, vec2 uv, float timeSec, float styleMode, vec3 primaryRgb, vec3 secondaryRgb, vec3 headGlowRgb) {
    float w = 0.5 + 0.5 * cos(phase);
    float s = w * w * (3.0 - 2.0 * w);
    if (abs(styleMode - 2.0) < 0.25) {
        float hue = fract(uv.x * 0.78 + uv.y * 0.60 - timeSec * 0.22 + phase * 0.10);
        return hsv2rgb(vec3(hue, 0.78, 1.0));
    } else if (styleMode < 0.5) {
        float crest = s * s * s;
        vec3 c = mix(primaryRgb, secondaryRgb, s);
        return mix(c, headGlowRgb, crest * 0.28);
    } else {
        float crest = s * s;
        return mix(primaryRgb, vec3(1.0), s * 0.14 + crest * 0.14);
    }
}

// 5x7 crisp monospace bitmap glyphs ordered by ink density: . : - + = x * % # @
float asciiGlyph(int idx, int gx, int gy) {
    if (gx < 0 || gx > 4 || gy < 0 || gy > 6) {
        return 0.0;
    }
    int bits = 0;
    if (idx == 0) {
        if (gy == 5) bits = 4;
    } else if (idx == 1) {
        if (gy == 2 || gy == 4) bits = 4;
    } else if (idx == 2) {
        if (gy == 3) bits = 14;
    } else if (idx == 3) {
        if (gy == 2 || gy == 4) bits = 4;
        else if (gy == 3) bits = 14;
    } else if (idx == 4) {
        if (gy == 2 || gy == 4) bits = 14;
    } else if (idx == 5) {
        if (gy == 1 || gy == 5) bits = 17;
        else if (gy == 2 || gy == 4) bits = 10;
        else if (gy == 3) bits = 4;
    } else if (idx == 6) {
        if (gy == 1 || gy == 5) bits = 4;
        else if (gy == 2 || gy == 4) bits = 21;
        else if (gy == 3) bits = 14;
    } else if (idx == 7) {
        if (gy == 0) bits = 25;
        else if (gy == 1) bits = 26;
        else if (gy == 2) bits = 2;
        else if (gy == 3) bits = 4;
        else if (gy == 4) bits = 8;
        else if (gy == 5) bits = 11;
        else bits = 19;
    } else if (idx == 8) {
        if (gy == 1 || gy == 3 || gy == 5) bits = 10;
        else if (gy == 2 || gy == 4) bits = 31;
    } else {
        if (gy == 0) bits = 14;
        else if (gy == 1) bits = 27;
        else if (gy == 2 || gy == 4) bits = 23;
        else if (gy == 3) bits = 21;
        else if (gy == 5) bits = 16;
        else bits = 15;
    }
    return float((bits >> (4 - gx)) & 1);
}

void main() {
    vec2 maskSize = max(vec2(textureSize(Sampler0, 0)), vec2(1.0));
    vec2 uv = gl_FragCoord.xy / maskSize;
    vec2 texel = 1.0 / maskSize;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));
    float aspect = maskSize.x / maskSize.y;
    vec2 p = vec2(uv.x * aspect, uv.y);

    float chamsMode = ModelOffset.x;
    float detailMix = clamp(ModelOffset.z, 0.0, 1.0);
    vec3 primaryRgb = ColorModulator.rgb;
    float masterAlpha = ColorModulator.a;
    vec3 secondaryRgb = TextureMat[0].rgb;
    float styleMode = TextureMat[0].w;
    float fillStrength = TextureMat[1].x;
    float outlineMode = TextureMat[1].y;
    float outlinePx = TextureMat[1].z;
    float bloomStrength = TextureMat[1].w;
    float timeSec = TextureMat[2].x;
    vec3 headGlowRgb = TextureMat[2].yzw;
    float outlineBright = TextureMat[3].x;
    bool isNormalBlend = TextureMat[3].y > 0.5;

    float bloomRaw = sampleSdf(clampedUv);
    float sdfGradLen = max(length(vec2(dFdx(bloomRaw), dFdy(bloomRaw))), 0.0025);
    vec2 grad = sampleSdfGrad(uv, texel, 3.0) * 0.45 + sampleSdfGrad(uv, texel, 7.0) * 0.55;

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

    float gSq = dot(grad, grad);
    vec2 sg = grad / sqrt(1.0 + gSq * 1.15);
    vec3 N = normalize(vec3(-sg.x * 2.9, -sg.y * 2.9, 1.0));
    float fresnel = pow(max(1.0 - N.z, 0.0), 1.85);

    vec3 bodyCol = vec3(0.0);
    vec3 bloomTint = evalPalette(uv.x * 6.0 + uv.y * 4.8 - timeSec * 1.4, uv, timeSec, styleMode, primaryRgb, secondaryRgb, headGlowRgb);
    vec3 outlineColorBase = bloomTint;
    float fillAlphaScale = 1.0;

    if (chamsMode < 1.5) {
        // 1: Liquid Glass — sleek translucent glass specular/prism overlay over the liquid-distorted backdrop
        vec2 rippleGrad = vec2(
            cos(p.y * 12.0 + p.x * 5.0 - timeSec * 1.45),
            -sin(p.x * 11.0 - p.y * 6.5 + timeSec * 1.15)
        ) * 0.11;
        vec3 Ng = normalize(vec3(-sg.x * 2.9 + rippleGrad.x, -sg.y * 2.9 + rippleGrad.y, 1.0));
        float gFresnel = pow(max(1.0 - Ng.z, 0.0), 1.85);

        vec3 glassTint = evalPalette(p.x * 4.4 + p.y * 3.8 - timeSec * 1.05 + sg.x * 2.0, uv, timeSec, styleMode, primaryRgb, secondaryRgb, headGlowRgb);

        vec3 L1 = normalize(vec3(-0.52, 0.85, 0.56));
        vec3 L2 = normalize(vec3(0.52, -0.85, 0.52));
        vec3 H1 = normalize(L1 + vec3(0.0, 0.0, 1.0));

        float ndl1 = dot(Ng, L1);
        float primaryDir = pow(clamp(ndl1 * 0.5 + 0.5, 0.0001, 1.0), 3.2);
        float secondaryDir = pow(clamp(dot(Ng, L2) * 0.5 + 0.5, 0.0001, 1.0), 3.7);
        float crispSpec = pow(max(dot(Ng, H1), 0.0), 26.0);

        float edgeAngle = dot(Ng.xy, Ng.xy) > 0.000001 ? atan(Ng.y, Ng.x) : 0.0;
        vec3 prism = 0.5 + 0.5 * cos(vec3(0.0, 2.094395, 4.18879) + edgeAngle * 2.0 + timeSec * 1.0);
        float prismAmt = abs(styleMode - 1.0) < 0.25 ? 0.14 : (abs(styleMode - 2.0) < 0.25 ? 0.62 : 0.34);
        vec3 rimColor = mix(vec3(0.96, 0.97, 1.0), mix(glassTint, prism, prismAmt), 0.42);

        float innerGlow = pow(max(gFresnel, 0.0001), 1.35) * (0.35 + 0.65 * (primaryDir + secondaryDir * 0.5));
        float bevelMask = smoothstep(0.18, 0.72, gFresnel);
        float subBevel = smoothstep(0.06, 0.48, gFresnel);
        float rimSpec = 0.18 + 0.82 * primaryDir + 0.38 * secondaryDir;

        float topDome = pow(clamp(Ng.y * 0.5 + 0.5, 0.0001, 1.0), 2.8) * (0.28 + 0.72 * gFresnel);
        float sheenCoord = (p.x * 0.62 + p.y * 0.76) * 0.5 + 0.5;
        float sheenPos = fract(timeSec * 0.18);
        float sheenD = (sheenCoord - (sheenPos * 1.85 - 0.42)) * 8.0;
        float sheen = exp(-(sheenD * sheenD));

        float tintWeight = isNormalBlend ? 0.34 : 0.22;
        bodyCol = glassTint * (tintWeight + 0.18 * primaryDir + 0.20 * innerGlow);
        bodyCol += vec3(0.96, 0.98, 1.0) * (topDome * 0.26 + crispSpec * 1.15 + sheen * 0.34 * (0.35 + 0.65 * gFresnel));
        bodyCol += rimColor * (bevelMask * rimSpec * 0.78 + subBevel * (primaryDir * 0.26 + secondaryDir * 0.14));

        fillAlphaScale = clamp(0.32 + bevelMask * 0.56 + crispSpec * 0.40 + innerGlow * 0.24 + topDome * 0.16, 0.0, 1.0);
        bloomTint = mix(glassTint, rimColor, 0.32);
        outlineColorBase = mix(glassTint, rimColor, 0.48);
    } else if (chamsMode < 2.5) {
        // 2: Ascii — integer-pixel-snapped crisp 5x7 monospace glyphs driven by real hand/item luminance
        float pxScale = clamp(floor(maskSize.y / 640.0 + 0.5), 1.0, 4.0);
        vec2 cellPx = vec2(6.0, 8.0) * pxScale;
        vec2 cellId = floor(gl_FragCoord.xy / cellPx);
        vec2 cellOriginPx = cellId * cellPx;
        vec2 cellLocalPx = floor((gl_FragCoord.xy - cellOriginPx) / pxScale);

        int gx = int(cellLocalPx.x);
        int gy = 6 - int(cellLocalPx.y);

        vec2 cellCenterUv = clamp((cellOriginPx + cellPx * 0.5) / maskSize, vec2(0.001), vec2(0.999));
        vec2 tapOff = (cellPx * 0.30) / maskSize;

        vec4 sC = texture(Sampler0, cellCenterUv);
        vec4 s1 = texture(Sampler0, clamp(cellCenterUv + vec2( tapOff.x,  tapOff.y), vec2(0.001), vec2(0.999)));
        vec4 s2 = texture(Sampler0, clamp(cellCenterUv + vec2(-tapOff.x,  tapOff.y), vec2(0.001), vec2(0.999)));
        vec4 s3 = texture(Sampler0, clamp(cellCenterUv + vec2( tapOff.x, -tapOff.y), vec2(0.001), vec2(0.999)));
        vec4 s4 = texture(Sampler0, clamp(cellCenterUv + vec2(-tapOff.x, -tapOff.y), vec2(0.001), vec2(0.999)));

        float wSum = sC.a * 2.0 + s1.a + s2.a + s3.a + s4.a;
        vec3 cellRgb = wSum > 0.001
            ? (sC.rgb * (sC.a * 2.0) + s1.rgb * s1.a + s2.rgb * s2.a + s3.rgb * s3.a + s4.rgb * s4.a) / wSum
            : vec3(0.75);

        float cellLuma = dot(cellRgb, vec3(0.2126, 0.7152, 0.0722));
        float cellSdf = sampleSdf(cellCenterUv);
        vec2 cellGrad = sampleSdfGrad(cellCenterUv, texel, 3.0) * 0.5 + sampleSdfGrad(cellCenterUv, texel, 6.0) * 0.5;
        float cellEdge = clamp(length(cellGrad) * 2.3, 0.0, 1.0);

        float cellNoise = hash12(cellId);
        float wave = 0.5 + 0.5 * sin(cellCenterUv.y * 14.0 - timeSec * 2.8 + cellCenterUv.x * 7.5);
        float scD = (fract(cellCenterUv.y * 1.15 + timeSec * 0.34) - 0.5) * 14.0;
        float scan = exp(-(scD * scD));
        float flicker = 0.06 * sin(timeSec * 5.2 + cellNoise * 25.1327);

        float density = clamp(cellLuma * 0.72 + cellEdge * 0.42 + wave * 0.14 + scan * 0.26 + flicker, 0.0, 0.999);
        int glyphIdx = clamp(int(density * 10.0), 0, 9);
        float glyph = asciiGlyph(glyphIdx, gx, gy);

        vec3 palCol = evalPalette(cellCenterUv.x * 4.6 + cellCenterUv.y * 3.8 - timeSec * 1.15, cellCenterUv, timeSec, styleMode, primaryRgb, secondaryRgb, headGlowRgb);
        vec3 liftedItemRgb = clamp(cellRgb * 1.25 + vec3(0.06), 0.0, 1.0);
        vec3 charBase = mix(palCol, liftedItemRgb, detailMix * 0.88);
        vec3 charHot = mix(charBase, vec3(0.96, 0.99, 1.0), 0.45);
        vec3 charCol = mix(charBase, charHot, clamp(scan * 0.65 + cellEdge * 0.35 + (glyphIdx >= 8 ? 0.22 : 0.0), 0.0, 1.0));

        float plateBase = isNormalBlend ? 0.14 : 0.04;
        vec3 plateCol = palCol * (plateBase + scan * 0.10 + cellEdge * 0.10);
        float glyphEnergy = 1.50 + cellLuma * 0.45 + scan * 0.70 + cellEdge * 0.42 + (cellSdf * 0.12);

        bodyCol = mix(plateCol, charCol * glyphEnergy, glyph);
        fillAlphaScale = clamp((isNormalBlend ? 0.52 : 0.16) + glyph * 0.84 + fresnel * 0.18, 0.0, 1.0);
        bloomTint = palCol;
        outlineColorBase = mix(palCol, vec3(0.96, 0.99, 1.0), 0.22 + scan * 0.25);
    } else {
        // 3: Шейдер — Plasma (same interference formula as sky_shader.fsh / hit_color.fsh)
        float t = timeSec * 10.0;
        vec3 plasmaP1 = safeNorm(vec3(cos(t / 98.0), 0.35 + 0.45 * sin(t / 131.0), sin(t / 178.0))) * 140.0;
        vec3 plasmaP2 = safeNorm(vec3(sin(-t / 124.0), 0.30 + 0.50 * cos(t / 151.0), cos(-t / 104.0))) * 140.0;
        vec3 plasmaP3 = safeNorm(vec3(cos(-t / 165.0), 0.40 + 0.40 * sin(t / 89.0), cos(t / 45.0))) * 140.0;

        vec3 rd = normalize(vec3((uv.x - 0.5) * aspect * 2.2, (uv.y - 0.5) * 2.2, -1.0));
        vec3 p0 = rd * 140.0;
        vec3 p1d = plasmaP1 - p0;
        vec3 p2d = plasmaP2 - p0;
        vec3 p3d = plasmaP3 - p0;

        float sum = 0.5 + 0.5 * (
            cos(length(p1d) / 30.0) +
            cos(length(p2d) / 20.0) +
            sin(length(p3d) / 25.0) * sin(p3d.x / 20.0) * sin((p3d.y + p3d.z) / 15.0)
        );

        float idxWave = fract(sum);
        float phase = idxWave * 6.283185287 + timeSec * 0.25;
        float wave = 0.5 + 0.5 * cos(phase);
        float val = mix(0.10, 1.0, pow(max(wave, 0.0001), 1.15));

        vec3 palCol = evalPalette(idxWave * 6.283185287 + timeSec * 0.35, uv, timeSec, styleMode, primaryRgb, secondaryRgb, headGlowRgb);
        vec3 hotTint = mix(palCol, mix(headGlowRgb, vec3(1.0), 0.35), 0.35);
        float crest = val * val * val;

        bodyCol = mix(palCol * val, hotTint, crest * 0.28) + palCol * (fresnel * 0.32);
        fillAlphaScale = isNormalBlend
            ? clamp(mix(0.24, 0.90, val) + fresnel * 0.20, 0.0, 1.0)
            : clamp(0.18 + val * 0.72 + fresnel * 0.22, 0.0, 1.0);
        bloomTint = palCol;
        outlineColorBase = mix(palCol, hotTint, 0.25);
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

        float bandMask = smoothstep(0.06, 0.22, bloomRaw) * (1.0 - smoothstep(0.78, 0.96, bloomRaw));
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

    float dither = (hash12(gl_FragCoord.xy) - 0.5) * 0.004 * smoothstep(0.0, 0.05, outerBloom);
    float fillCov = bodyCov * fillStrength * masterAlpha;
    float outCov = outlineAmt * outlineBright * masterAlpha;
    float blmCov = max(0.0, outerBloom * bloomStrength * masterAlpha + dither * masterAlpha);

    vec3 insideGlow = bodyCol * fillCov;
    vec3 outlineGlow = mix(outlineColorBase, vec3(1.0), outlineWhiteMix) * outCov;
    vec3 bloomGlow = bloomTint * blmCov;

    float outAlpha = clamp(max(fillCov * fillAlphaScale, max(outCov, blmCov)), 0.0, 1.0);
    vec3 totalRgb = insideGlow + outlineGlow + bloomGlow;

    if (dot(totalRgb, vec3(0.3333)) <= 0.001 && outAlpha <= 0.002) {
        discard;
    }

    fragColor = vec4(totalRgb, outAlpha);
}
