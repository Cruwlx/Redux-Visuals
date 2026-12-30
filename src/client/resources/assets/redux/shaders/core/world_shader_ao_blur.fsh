#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Half-res AO (R=ssao, G=contactShadow, B=packedDist)

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;
    vec4 LightDirAndDay;
    vec4 SunScreenAndVis;
    vec4 SunColorAndRain;
    vec4 FogColorAndDim;
    vec4 ResolutionAndQuality;
    vec4 EffectFlags0;
    vec4 EffectFlags1;
    vec4 EffectFlags2;
    vec4 TuneBloom;
    vec4 TuneRaysAO;
    vec4 TuneAtmosphere;
    vec4 TuneGrade0;
    vec4 TuneGrade1;
    vec4 TuneColor;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    vec2 texel = 1.0 / max(vec2(textureSize(Sampler0, 0)), vec2(1.0));
    #ifdef BLUR_VERTICAL
    vec2 dir = vec2(0.0, texel.y);
    #else
    vec2 dir = vec2(texel.x, 0.0);
    #endif

    vec4 center = texture(Sampler0, uv);
    float cDepth = center.b;
    // Skip blurring sky pixels
    if (cDepth <= 0.0001) {
        fragColor = center;
        return;
    }

    // Tight depth threshold preserves crisp voxel corners while smoothing flat walls
    float invDepthSigma = 1.0 / max(0.008 + cDepth * 0.08, 0.008);
    vec2 sum = center.rg * 0.30;
    float wSum = 0.30;

    const float weights[2] = float[2](0.23, 0.12);
    const float offsets[2] = float[2](1.35, 3.15);

    for (int i = 0; i < 2; i++) {
        float gW = weights[i];
        vec2 off = dir * offsets[i];

        vec3 sPos = texture(Sampler0, clamp(uv + off, vec2(0.001), vec2(0.999))).rgb;
        float dPos = abs(sPos.b - cDepth) * invDepthSigma;
        float wPos = gW * exp(-dPos * dPos * 2.8);
        sum += sPos.rg * wPos;
        wSum += wPos;

        vec3 sNeg = texture(Sampler0, clamp(uv - off, vec2(0.001), vec2(0.999))).rgb;
        float dNeg = abs(sNeg.b - cDepth) * invDepthSigma;
        float wNeg = gW * exp(-dNeg * dNeg * 2.8);
        sum += sNeg.rg * wNeg;
        wSum += wNeg;
    }

    fragColor = vec4(sum / max(wSum, 1e-4), cDepth, 1.0);
}
