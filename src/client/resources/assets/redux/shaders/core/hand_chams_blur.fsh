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

void main() {
    vec2 maskSize = vec2(textureSize(Sampler1, 0));
    vec2 uv = gl_FragCoord.xy / maskSize;
    vec2 texel = 1.0 / maskSize;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    float blurStrength = TextureMat[0].x;
    float masterAlpha = TextureMat[0].y;
    float neonMode = TextureMat[0].z;
    float timeSec = TextureMat[0].w;

    float maskCov;
    if (neonMode > 0.5) {
        float b = clamp(texture(Sampler2, clampedUv).r, 0.0, 1.0);
        float iso1 = clamp(0.49 + evalNeonWave1(uv, timeSec), 0.14, 0.86);
        maskCov = smoothstep(iso1 - 0.028, iso1 + 0.032, b);
    } else {
        vec2 aaStep = texel * 1.15;
        float a0 = texture(Sampler1, clampedUv).a;
        float aL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
        float aR = texture(Sampler1, clamp(uv + vec2( aaStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
        float aD = texture(Sampler1, clamp(uv + vec2(0.0, -aaStep.y), vec2(0.001), vec2(0.999))).a;
        float aU = texture(Sampler1, clamp(uv + vec2(0.0,  aaStep.y), vec2(0.001), vec2(0.999))).a;
        float aDL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999))).a;
        float aDR = texture(Sampler1, clamp(uv + vec2( aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999))).a;
        float aUL = texture(Sampler1, clamp(uv + vec2(-aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999))).a;
        float aUR = texture(Sampler1, clamp(uv + vec2( aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999))).a;
        maskCov = a0 * 0.25 + (aL + aR + aD + aU) * 0.125 + (aDL + aDR + aUL + aUR) * 0.0625;
    }

    if (maskCov <= 0.004) {
        discard;
    }

    vec2 blurTexel = 1.0 / vec2(textureSize(Sampler0, 0));
    float extra = clamp(0.85 + blurStrength * 1.15, 0.5, 3.2);
    vec3 blurred = texture(Sampler0, clampedUv).rgb * 0.36
        + texture(Sampler0, clamp(clampedUv + vec2(blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.12
        + texture(Sampler0, clamp(clampedUv - vec2(blurTexel.x * extra, 0.0), vec2(0.001), vec2(0.999))).rgb * 0.12
        + texture(Sampler0, clamp(clampedUv + vec2(0.0, blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.12
        + texture(Sampler0, clamp(clampedUv - vec2(0.0, blurTexel.y * extra), vec2(0.001), vec2(0.999))).rgb * 0.12
        + texture(Sampler0, clamp(clampedUv + vec2( blurTexel.x * extra,  blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
        + texture(Sampler0, clamp(clampedUv + vec2(-blurTexel.x * extra,  blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
        + texture(Sampler0, clamp(clampedUv + vec2( blurTexel.x * extra, -blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04
        + texture(Sampler0, clamp(clampedUv + vec2(-blurTexel.x * extra, -blurTexel.y * extra) * 0.75, vec2(0.001), vec2(0.999))).rgb * 0.04;

    float exactMode = TextureMat[3].x;
    float outAlpha;
    if (exactMode > 0.5) {
        outAlpha = clamp(maskCov * clamp(blurStrength, 0.0, 1.0) * masterAlpha, 0.0, 1.0);
    } else {
        outAlpha = clamp(maskCov * min(blurStrength, 1.0) * (0.62 + 0.34 * masterAlpha), 0.0, 0.94);
    }
    fragColor = vec4(blurred, outAlpha);
}
