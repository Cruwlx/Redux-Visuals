#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 accent = ColorModulator.rgb;
    float dim = clamp(ColorModulator.a, 0.0, 1.0);
    float aspect = max(TextureMat[0].a, 0.5);

    vec2 uv = vUv;
    vec2 centered = uv - 0.5;
    vec2 p = vec2(centered.x * aspect, centered.y);

    // Calm graphite base ramp (#141418 -> #2a2a32)
    vec3 baseBottom = vec3(0.078, 0.078, 0.094);
    vec3 baseMid = vec3(0.118, 0.118, 0.136);
    vec3 baseTop = vec3(0.165, 0.165, 0.188);
    vec3 col = mix(baseBottom, baseMid, smoothstep(0.0, 0.52, uv.y));
    col = mix(col, baseTop, smoothstep(0.45, 1.0, uv.y));

    // Soft muted accent kiss (~28% saturation) for cohesion with the active theme
    float luma = dot(accent, vec3(0.2126, 0.7152, 0.0722));
    vec3 mutedAccent = mix(vec3(luma), accent, 0.28);

    // Broad calm light band crossing behind the centered frosted card so Kawase blur reads clearly
    vec2 lightPos = vec2(-0.14 * aspect, 0.16);
    float dLight = length((p - lightPos) * vec2(0.72, 1.0));
    float keyLight = exp(-dLight * dLight * 1.15);
    col += mix(vec3(0.22, 0.22, 0.25), mutedAccent, 0.36) * keyLight * 0.42;

    // Subtle crisp architectural diagonal horizon so edges visibly soften inside the blurred glass
    float edgeCoord = p.x * 0.48 + p.y * 0.88 - 0.02;
    float plane = smoothstep(-0.08, 0.10, edgeCoord);
    col = mix(col * 0.90, col + vec3(0.048, 0.048, 0.056), plane);

    // Soft counter-vignette around corners
    float vig = 1.0 - smoothstep(0.44, 1.28, length(centered * vec2(1.04, 1.10)));
    col *= mix(0.76, 1.0, vig);

    // Gentle dim on sub-screens while keeping blur clearly legible
    col *= mix(1.0, 0.86, dim);

    // Fine anti-banding dither
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    col = clamp(col + dither / 255.0, 0.0, 1.0);

    fragColor = vec4(col, 1.0);
}
