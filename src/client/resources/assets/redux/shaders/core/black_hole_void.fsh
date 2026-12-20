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

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    float r = length(texCoord0);
    if (r >= 1.0) {
        discard;
    }

    float time = TextureMat[0][0];
    float angle = atan(texCoord0.y, texCoord0.x);

    float ripple = 0.008 * sin(angle * 7.0 - time * 5.2) + 0.005 * sin(angle * 13.0 + time * 8.1);
    float edgeR = 0.44 + ripple;

    float core = 1.0 - smoothstep(edgeR - 0.035, edgeR + 0.025, r);
    float shadowHalo = exp(-pow(max(0.0, r - edgeR) * 4.0, 1.5)) * 0.72 * (1.0 - smoothstep(0.75, 1.0, r));
    float rim = exp(-pow((r - edgeR) * 16.0, 2.0)) * 0.35;

    float dither = (hash12(gl_FragCoord.xy) - 0.5) * 0.005;
    float alpha = clamp((core + shadowHalo * 0.55) * vertexColor.a * ColorModulator.a + dither, 0.0, 1.0);
    if (alpha <= 0.002) {
        discard;
    }

    vec3 rgb = mix(vec3(0.005, 0.003, 0.015), vertexColor.rgb * 0.32, rim * (1.0 - core * 0.85));
    vec4 color = vec4(rgb, alpha);

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
