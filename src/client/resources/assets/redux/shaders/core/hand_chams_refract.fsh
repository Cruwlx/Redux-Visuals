#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float evalNeonWave1(vec2 uv, float timeSec) {
    return 0.065 * sin(uv.y * 24.0 - timeSec * 3.4 + uv.x * 11.0)
         + 0.030 * cos(uv.y * 41.0 + timeSec * 2.3);
}

float sampleSdf(vec2 uv) {
    return clamp(texture(Sampler2, clamp(uv, vec2(0.001), vec2(0.999))).r, 0.0, 1.0);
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

vec3 boostVibrancy(vec3 col, float sat, float lift) {
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    vec3 boosted = mix(vec3(luma), col, sat);
    return clamp(boosted + vec3(lift), 0.0, 1.0);
}

float sampleSilAA(vec2 uv, vec2 texel) {
    vec2 aaStep = texel * 1.15;
    float a0 = texture(Sampler1, clamp(uv, vec2(0.001), vec2(0.999))).a;
    float aL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
    float aR = texture(Sampler1, clamp(uv + vec2( aaStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
    float aD = texture(Sampler1, clamp(uv + vec2(0.0, -aaStep.y), vec2(0.001), vec2(0.999))).a;
    float aU = texture(Sampler1, clamp(uv + vec2(0.0,  aaStep.y), vec2(0.001), vec2(0.999))).a;
    float aDL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999))).a;
    float aDR = texture(Sampler1, clamp(uv + vec2( aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999))).a;
    float aUL = texture(Sampler1, clamp(uv + vec2(-aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999))).a;
    float aUR = texture(Sampler1, clamp(uv + vec2( aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999))).a;
    return a0 * 0.25 + (aL + aR + aD + aU) * 0.125 + (aDL + aDR + aUL + aUR) * 0.0625;
}

void main() {
    vec2 maskSize = max(vec2(textureSize(Sampler1, 0)), vec2(1.0));
    vec2 uv = gl_FragCoord.xy / maskSize;
    vec2 texel = 1.0 / maskSize;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    float blurStrength = TextureMat[0].x;
    float masterAlpha = TextureMat[0].y;
    float neonMode = TextureMat[0].z;
    float timeSec = TextureMat[0].w;
    float backdropMode = ModelOffset.x;

    float sdf = sampleSdf(clampedUv);
    vec2 grad = sampleSdfGrad(uv, texel, 3.0) * 0.45 + sampleSdfGrad(uv, texel, 7.0) * 0.55;
    float iso1 = clamp(0.49 + evalNeonWave1(uv, timeSec), 0.14, 0.86);

    float maskCov;
    if (neonMode > 0.5) {
        maskCov = smoothstep(iso1 - 0.028, iso1 + 0.032, sdf);
    } else {
        maskCov = sampleSilAA(uv, texel);
    }

    if (maskCov <= 0.004) {
        discard;
    }

    float frost = clamp(blurStrength, 0.0, 2.0);
    vec2 blurTexel = 1.0 / max(vec2(textureSize(Sampler0, 0)), vec2(1.0));

    if (backdropMode > 0.5) {
        // Ascii: dark frosted terminal glass backdrop so glyphs stay sharp on bright skies & dark caves.
        float extra = clamp(0.85 + frost * 1.15, 0.5, 3.0);
        vec3 blurred = texture(Sampler0, clampedUv).rgb * 0.36
            + texture(Sampler0, clamp(clampedUv + vec2( blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.12
            + texture(Sampler0, clamp(clampedUv - vec2( blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.12
            + texture(Sampler0, clamp(clampedUv + vec2(0.0,  blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.12
            + texture(Sampler0, clamp(clampedUv - vec2(0.0,  blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.12
            + texture(Sampler0, clamp(clampedUv + vec2( blurTexel.x * extra,  blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
            + texture(Sampler0, clamp(clampedUv + vec2(-blurTexel.x * extra,  blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
            + texture(Sampler0, clamp(clampedUv + vec2( blurTexel.x * extra, -blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
            + texture(Sampler0, clamp(clampedUv + vec2(-blurTexel.x * extra, -blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04;
        vec3 darkPlate = mix(blurred * 0.24, vec3(0.02, 0.025, 0.035), 0.58);
        float outAlpha = clamp(maskCov * clamp(frost, 0.0, 1.0) * (0.35 + 0.55 * masterAlpha), 0.0, 0.90);
        fragColor = vec4(darkPlate, outAlpha);
        return;
    }

    // Liquid Glass: crisp Kawase refraction with true unit SDF meniscus + flowing liquid wave distortion + RGB dispersion
    bool ultraClear = frost < 0.35;
    bool frosted = frost >= 1.15;
    float resScale = clamp(maskSize.y / 720.0, 0.85, 2.0);

    float gradLen = length(grad);
    vec2 uvNormal = (-grad) / sqrt(gradLen * gradLen + 0.0020);
    float edgeIso = neonMode > 0.5 ? iso1 : 0.49;
    float u = clamp((sdf - (edgeIso - 0.07)) / 0.50, 0.0, 1.0);
    float meniscus = pow(max(1.0 - u, 0.0001), 1.9);

    float aspect = maskSize.x / maskSize.y;
    vec2 p = vec2(uv.x * aspect, uv.y);
    float r1 = sin(p.y * 12.0 + p.x * 5.0 - timeSec * 1.45);
    float r2 = cos(p.x * 11.0 - p.y * 6.5 + timeSec * 1.15);
    float r3 = sin(p.x * 18.0 + p.y * 15.0 - timeSec * 1.80) * 0.35;
    vec2 liquidWave = vec2(r1 + r3, r2 - r3) * (5.2 * resScale * (0.40 + 0.60 * meniscus));

    float refractPx = (ultraClear ? 30.0 : (frosted ? 22.0 : 28.0)) * resScale;
    float dispPx = (ultraClear ? 4.4 : (frosted ? 2.6 : 3.8)) * resScale;

    vec2 waveDir = vec2(r1, r2);
    float wLen = length(waveDir);
    vec2 waveUnit = wLen > 0.001 ? waveDir / wLen : vec2(0.0);

    vec2 bendOffset = (-uvNormal * (meniscus * refractPx) + liquidWave) * texel;
    vec2 dispVec = (uvNormal * meniscus + waveUnit * 0.22) * (dispPx * texel);

    vec2 uvR = clamp(clampedUv + bendOffset + dispVec, vec2(0.002), vec2(0.998));
    vec2 uvG = clamp(clampedUv + bendOffset, vec2(0.002), vec2(0.998));
    vec2 uvB = clamp(clampedUv + bendOffset - dispVec, vec2(0.002), vec2(0.998));

    vec3 refracted = vec3(
        texture(Sampler0, uvR).r,
        texture(Sampler0, uvG).g,
        texture(Sampler0, uvB).b
    );

    if (!ultraClear) {
        vec2 micro = 1.15 / max(vec2(textureSize(Sampler0, 0)) * 2.0, vec2(1.0));
        vec3 tap = (
            texture(Sampler0, clamp(uvG + vec2( micro.x,  micro.y), vec2(0.002), vec2(0.998))).rgb +
            texture(Sampler0, clamp(uvG + vec2(-micro.x,  micro.y), vec2(0.002), vec2(0.998))).rgb +
            texture(Sampler0, clamp(uvG + vec2( micro.x, -micro.y), vec2(0.002), vec2(0.998))).rgb +
            texture(Sampler0, clamp(uvG + vec2(-micro.x, -micro.y), vec2(0.002), vec2(0.998))).rgb
        ) * 0.25;
        refracted = mix(refracted, tap, frosted ? 0.48 : 0.22);
    }

    vec3 glassBg = boostVibrancy(refracted, 1.18, 0.025);
    float bgLuma = dot(glassBg, vec3(0.2126, 0.7152, 0.0722));
    glassBg *= (1.0 - smoothstep(0.55, 0.96, bgLuma) * 0.16);

    float outAlpha = clamp(maskCov * min(1.0, masterAlpha * 1.45), 0.0, 1.0);
    fragColor = vec4(glassBg, outAlpha);
}
