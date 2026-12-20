#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 maskSize = vec2(textureSize(Sampler1, 0));
    vec2 uv = gl_FragCoord.xy / maskSize;
    vec2 texel = 1.0 / maskSize;

    vec4 mask = texture(Sampler1, clamp(uv, vec2(0.001), vec2(0.999)));
    float blurMask = clamp(mask.r, 0.0, 1.0);
    float waveRim = clamp(mask.g, 0.0, 1.0);
    float fresnel = clamp(mask.b, 0.0, 1.0);
    float silCenter = clamp(mask.a, 0.0, 1.0);

    if (silCenter <= 0.005 && blurMask <= 0.005) {
        discard;
    }

    vec4 outlineCol = TextureMat[0];
    float outlineOn = TextureMat[1].x;
    float outlinePx = TextureMat[1].y;
    float blurStrength = TextureMat[1].z;
    float timeSec = TextureMat[1].w;
    vec3 secondaryRgb = TextureMat[2].rgb;

    float innerEdge = 0.0;
    if (outlineOn > 0.5 && silCenter > 0.005) {
        float minN = silCenter;
        for (int i = 0; i < 8; i++) {
            float ang = float(i) * 0.78539816339;
            vec2 dir = vec2(cos(ang), sin(ang)) * texel;
            minN = min(minN, texture(Sampler1, clamp(uv + dir * outlinePx, vec2(0.001), vec2(0.999))).a);
            minN = min(minN, texture(Sampler1, clamp(uv + dir * (outlinePx * 0.52), vec2(0.001), vec2(0.999))).a);
        }
        innerEdge = clamp((silCenter - minN) * 1.45, 0.0, 1.0);
    }

    float fillAlpha = clamp(blurMask * clamp(0.68 + 0.32 * min(blurStrength, 1.0), 0.35, 1.0), 0.0, 1.0);
    float outAlpha = outlineOn > 0.5 ? clamp(innerEdge * outlineCol.a, 0.0, 1.0) : 0.0;
    float totalAlpha = max(fillAlpha, outAlpha);
    if (totalAlpha <= 0.002) {
        discard;
    }

    vec2 blurTexel = 1.0 / vec2(textureSize(Sampler0, 0));
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));
    vec3 blurred = texture(Sampler0, clampedUv).rgb;
    if (blurStrength > 1.05) {
        float extra = clamp((blurStrength - 1.0) * 1.6, 0.0, 1.6);
        vec3 tapSum = blurred * 0.4
            + texture(Sampler0, clamp(clampedUv + vec2(blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.15
            + texture(Sampler0, clamp(clampedUv - vec2(blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.15
            + texture(Sampler0, clamp(clampedUv + vec2(0.0, blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.15
            + texture(Sampler0, clamp(clampedUv - vec2(0.0, blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.15;
        blurred = tapSum;
    }

    float gradWave = 0.5 + 0.5 * sin(uv.x * 5.0 + uv.y * 3.8 - timeSec * 1.9 + (1.0 - blurMask) * 2.4);
    vec3 gradFill = mix(ColorModulator.rgb, secondaryRgb, gradWave);
    vec3 gradOutline = mix(gradFill, outlineCol.rgb, 0.45);

    float tintStrength = clamp(0.18 + 0.26 * ColorModulator.a, 0.0, 0.46);
    vec3 tintedBlur = mix(blurred, gradFill, tintStrength);
    vec3 accentGlow = mix(gradFill, gradOutline, 0.55);
    vec3 fillRgb = tintedBlur + accentGlow * (waveRim * 0.40 + fresnel * 0.24) * (0.45 + 0.55 * ColorModulator.a);

    float outlineMix = clamp(outAlpha / max(totalAlpha, 0.001), 0.0, 1.0);
    vec3 finalRgb = mix(fillRgb, gradOutline, outlineMix);
    fragColor = vec4(finalRgb, totalAlpha);
}
