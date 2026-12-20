#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in vec3 worldPos;

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

vec4 calculateFinalColor(vec4 color) {
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    #endif
    return color;
}

void main() {
    float d = length(texCoord0);
    if (d >= 1.0) {
        discard;
    }

    float core = exp(-d * d * 48.0);
    float inner = exp(-d * 5.2) * 0.72;
    float outer = pow(1.0 - d, 2.5) * 0.40;
    float intensity = clamp(core + inner + outer, 0.0, 1.35);

    float time = TextureMat[0][0];
    float flicker = 0.90 + 0.10 * sin(time * 32.0 + worldPos.x * 11.0 + worldPos.y * 15.0 + worldPos.z * 9.0);

    vec3 baseRgb = vertexColor.rgb * ColorModulator.rgb;
    vec3 glowRgb = mix(baseRgb, vec3(1.0), clamp(core * 0.95, 0.0, 1.0));
    float alpha = clamp(intensity * vertexColor.a * ColorModulator.a * flicker, 0.0, 1.0);

    if (alpha <= 0.001) {
        discard;
    }

    vec4 color = vec4(glowRgb, alpha);

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
