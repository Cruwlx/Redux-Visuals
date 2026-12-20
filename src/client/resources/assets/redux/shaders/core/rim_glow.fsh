#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:oit.glsl>

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec3 viewPos;
layout(location = 2) in vec3 viewNormal;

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
    vec3 n = normalize(viewNormal);
    vec3 v = normalize(-viewPos);
    float ndv = clamp(dot(n, v), 0.0, 1.0);

    float d2 = max(0.0, 1.0 - ndv * ndv);

    float edgeFade = smoothstep(0.0, 0.36, ndv);
    float glow = exp(-d2 * 6.8) * edgeFade;

    float dither = (hash12(gl_FragCoord.xy) - 0.5) * 0.004;

    vec3 rgb = vertexColor.rgb * ColorModulator.rgb;
    float alpha = clamp(glow * vertexColor.a * ColorModulator.a + dither * glow, 0.0, 1.0);

    if (alpha <= 0.001) {
        discard;
    }

    vec4 color = vec4(rgb, alpha);

    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    fragColor = calculateFinalColor(color);
    #endif
}
