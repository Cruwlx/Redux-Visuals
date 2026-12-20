#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p = rot * p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return v;
}

void main() {
    float t = ModelOffset.x;
    vec2 mouse = ModelOffset.yz;
    vec3 accent = ColorModulator.rgb;
    float dim = ColorModulator.a;
    vec3 secondary = TextureMat[0].rgb;
    float aspect = max(TextureMat[0].a, 0.5);

    vec2 uv = vUv;
    vec2 centered = uv - 0.5;
    vec2 p = vec2(centered.x * aspect, centered.y);

    vec3 bgTop = vec3(0.105, 0.118, 0.148);
    vec3 bgMid = vec3(0.078, 0.088, 0.112);
    vec3 bgBot = vec3(0.052, 0.058, 0.076);
    vec3 col = mix(bgBot, bgMid, smoothstep(0.0, 0.58, uv.y));
    col = mix(col, bgTop, smoothstep(0.45, 1.0, uv.y));

    vec2 drift1 = vec2(sin(t * 0.085) * 0.08, cos(t * 0.07) * 0.05) - mouse * 0.045;
    vec2 drift2 = vec2(cos(t * 0.065) * 0.10, sin(t * 0.08) * 0.06) + mouse * 0.032;

    float flow = fbm(p * 1.35 + vec2(t * 0.022, -t * 0.015) + drift1 * 0.5);
    float ridge = fbm(p * 2.2 - vec2(t * 0.018, t * 0.012) + flow * 0.85);
    float silk = smoothstep(0.24, 0.82, ridge);

    vec2 lightA = vec2(0.32 * aspect, 0.22) + drift1;
    float distA = length((p - lightA) * vec2(0.72, 1.02));
    float glowA = exp(-distA * distA * 2.05);

    vec2 lightB = vec2(-0.38 * aspect, -0.28) + drift2;
    float distB = length((p - lightB) * vec2(0.82, 1.08));
    float glowB = exp(-distB * distB * 2.45);

    float lumaA = dot(accent, vec3(0.2126, 0.7152, 0.0722));
    vec3 softAccent = mix(vec3(lumaA), accent, 0.82);
    float lumaB = dot(secondary, vec3(0.2126, 0.7152, 0.0722));
    vec3 softSecondary = mix(vec3(lumaB), secondary, 0.60);

    col += softAccent * glowA * (0.26 + 0.18 * silk);
    col += softSecondary * glowB * (0.14 + 0.09 * flow);

    float bandY = centered.y - sin(p.x * 1.15 + t * 0.11 + flow * 1.2) * 0.11 - 0.02;
    float band = exp(-bandY * bandY * 18.0) * smoothstep(0.22, 0.84, flow);
    col += mix(vec3(0.84, 0.88, 0.96), softAccent, 0.45) * band * 0.11;

    vec2 gridUv = p * 18.0 - mouse * 0.25;
    vec2 gridCell = fract(gridUv) - 0.5;
    float dotDist = length(gridCell);
    float dotMask = (1.0 - smoothstep(0.035, 0.075, dotDist));
    float gridFade = exp(-dot(p, p) * 0.95) * (0.40 + 0.60 * glowA);
    col += vec3(0.85, 0.89, 0.96) * dotMask * gridFade * 0.028;

    float edgeHighlight = pow(clamp(1.0 - abs(centered.y * 2.0), 0.0, 1.0), 0.85);
    float vignette = 1.0 - smoothstep(0.36, 1.25, length(centered * vec2(1.06, 1.12)));
    col *= mix(0.76, 1.0, vignette) * mix(0.94, 1.0, edgeHighlight);

    col *= mix(1.0, 0.72, clamp(dim, 0.0, 1.0));

    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    col = clamp(col + dither / 255.0, 0.0, 1.0);

    fragColor = vec4(col, 1.0);
}
