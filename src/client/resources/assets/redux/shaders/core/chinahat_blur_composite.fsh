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
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    vec2 aaStep = texel * 1.25;
    vec4 c0 = texture(Sampler1, clampedUv);
    vec4 cL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, 0.0), vec2(0.001), vec2(0.999)));
    vec4 cR = texture(Sampler1, clamp(uv + vec2( aaStep.x, 0.0), vec2(0.001), vec2(0.999)));
    vec4 cD = texture(Sampler1, clamp(uv + vec2(0.0, -aaStep.y), vec2(0.001), vec2(0.999)));
    vec4 cU = texture(Sampler1, clamp(uv + vec2(0.0,  aaStep.y), vec2(0.001), vec2(0.999)));
    vec4 cDL = texture(Sampler1, clamp(uv + vec2(-aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999)));
    vec4 cDR = texture(Sampler1, clamp(uv + vec2( aaStep.x, -aaStep.y), vec2(0.001), vec2(0.999)));
    vec4 cUL = texture(Sampler1, clamp(uv + vec2(-aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999)));
    vec4 cUR = texture(Sampler1, clamp(uv + vec2( aaStep.x,  aaStep.y), vec2(0.001), vec2(0.999)));

    float aaAlpha = c0.a * 0.25
        + (cL.a + cR.a + cD.a + cU.a) * 0.125
        + (cDL.a + cDR.a + cUL.a + cUR.a) * 0.0625;

    if (aaAlpha <= 0.004) {
        discard;
    }

    vec3 rgbSum = c0.rgb * (c0.a * 0.25)
        + (cL.rgb * cL.a + cR.rgb * cR.a + cD.rgb * cD.a + cU.rgb * cU.a) * 0.125
        + (cDL.rgb * cDL.a + cDR.rgb * cDR.a + cUL.rgb * cUL.a + cUR.rgb * cUR.a) * 0.0625;
    vec3 tintColor = clamp(rgbSum / max(aaAlpha, 0.001), vec3(0.0), vec3(1.0));

    float blurStrength = TextureMat[0].x;
    float bloomStrength = TextureMat[0].y;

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

    float minN = aaAlpha;
    for (int i = 0; i < 8; i++) {
        float ang = float(i) * 0.78539816339;
        vec2 dir = vec2(cos(ang), sin(ang)) * texel;
        minN = min(minN, texture(Sampler1, clamp(uv + dir * 2.2, vec2(0.001), vec2(0.999))).a);
    }
    float innerEdge = clamp((aaAlpha - minN) * 1.15, 0.0, 1.0) * smoothstep(0.08, 0.40, aaAlpha);

    vec3 glowAdd = tintColor * clamp(0.22 + 0.18 * aaAlpha, 0.14, 0.38);
    vec3 edgeAdd = mix(tintColor, vec3(1.0), 0.18) * (innerEdge * (0.16 + 0.14 * clamp(bloomStrength, 0.0, 1.5)));
    vec3 frosted = blurred + glowAdd + edgeAdd;

    fragColor = vec4(frosted, clamp(aaAlpha, 0.0, 0.92));
}
