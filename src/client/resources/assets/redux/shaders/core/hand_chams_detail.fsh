#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <redux:hand_smoke.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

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

    float detailAlpha = clamp(ColorModulator.a, 0.0, 1.0);
    float smokeMode = TextureMat[0].x;
    float timeSec = TextureMat[0].y;

    vec4 src = texture(Sampler0, clampedUv);
    if (src.a <= 0.004 || detailAlpha <= 0.002) {
        discard;
    }

    float maskCov;
    if (smokeMode > 0.5) {
        float b = clamp(texture(Sampler1, clampedUv).r, 0.0, 1.0);
        float iso1 = smokeProfile(uv, texel, b, timeSec).x;
        maskCov = smokeCoverage(b, iso1);
    } else {
        maskCov = sampleSilAA(uv, texel);
    }

    float outAlpha = clamp(src.a * maskCov * detailAlpha, 0.0, 1.0);
    if (outAlpha <= 0.002) {
        discard;
    }

    fragColor = vec4(src.rgb, outAlpha);
}
