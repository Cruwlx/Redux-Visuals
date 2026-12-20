#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 hsv2rgb(vec3 c) {
    vec4 k = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + k.xyz) * 6.0 - k.www);
    return c.z * mix(k.xxx, clamp(p - k.xxx, 0.0, 1.0), c.y);
}

float evalNeonWave1(vec2 uv, float timeSec) {
    return 0.065 * sin(uv.y * 24.0 - timeSec * 3.4 + uv.x * 11.0)
         + 0.030 * cos(uv.y * 41.0 + timeSec * 2.3);
}

void main() {
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / size;
    vec2 texel = 1.0 / size;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    vec2 trail = texture(Sampler0, clampedUv).rg;
    float body = clamp(trail.r, 0.0, 1.0);
    float echo = clamp(trail.g, 0.0, 1.0);

    vec3 secondaryRgb = TextureMat[0].rgb;
    float styleMode = TextureMat[0].w;
    float bloomStrength = TextureMat[1].x;
    float timeSec = TextureMat[1].y;
    float neonSync = TextureMat[1].z;
    float masterAlpha = ColorModulator.a;

    vec2 hStep = texel * 5.0;
    float halo = body * 0.36
        + (texture(Sampler0, clamp(uv + vec2( hStep.x, 0.0), vec2(0.001), vec2(0.999))).r
         + texture(Sampler0, clamp(uv + vec2(-hStep.x, 0.0), vec2(0.001), vec2(0.999))).r
         + texture(Sampler0, clamp(uv + vec2(0.0,  hStep.y), vec2(0.001), vec2(0.999))).r
         + texture(Sampler0, clamp(uv + vec2(0.0, -hStep.y), vec2(0.001), vec2(0.999))).r) * 0.16;

    float liveCov;
    if (neonSync > 0.5) {
        float b = clamp(texture(Sampler2, clampedUv).r, 0.0, 1.0);
        float iso1 = clamp(0.49 + evalNeonWave1(uv, timeSec), 0.14, 0.86);
        liveCov = smoothstep(iso1 - 0.028, iso1 + 0.032, b);
    } else {
        liveCov = clamp(texture(Sampler1, clampedUv).a, 0.0, 1.0);
    }
    float behindMask = 1.0 - smoothstep(0.15, 0.85, liveCov) * 0.92;

    float bodySoft = pow(body, 1.25) * smoothstep(0.015, 0.25, body);
    float echoSharp = smoothstep(0.05, 0.78, echo);
    float haloSoft = pow(halo, 1.45) * smoothstep(0.01, 0.20, halo);

    float intensity = max(max(bodySoft, echoSharp), haloSoft * bloomStrength);
    if (intensity * behindMask <= 0.002) {
        discard;
    }

    vec3 baseCol = ColorModulator.rgb;
    vec3 secCol = secondaryRgb;
    if (styleMode > 1.5) {
        float h1 = fract(uv.x * 0.85 + uv.y * 0.65 - timeSec * 0.24);
        float h2 = fract(h1 + 0.16);
        baseCol = hsv2rgb(vec3(h1, 0.82, 1.0));
        secCol = hsv2rgb(vec3(h2, 0.70, 1.0));
    } else if (styleMode < 0.5) {
        float wave = 0.5 + 0.5 * cos((uv.x * 9.5 + uv.y * 7.5) - timeSec * 1.85);
        float smoothWave = wave * wave * (3.0 - 2.0 * wave);
        float wave2 = 0.5 + 0.5 * sin((uv.x * 8.0 + uv.y * 6.5) - timeSec * 2.15);
        baseCol = mix(ColorModulator.rgb, secondaryRgb, smoothWave);
        secCol = mix(secondaryRgb, ColorModulator.rgb, wave2 * 0.55);
    } else {
        secCol = mix(ColorModulator.rgb, vec3(1.0), 0.35);
    }

    vec3 flameRgb = mix(baseCol, secCol, smoothstep(0.15, 0.85, bodySoft));
    vec3 echoColor = mix(mix(baseCol, secCol, 0.55), vec3(1.0), 0.68);

    float dither = (hash12(gl_FragCoord.xy) - 0.5) * 0.004;
    vec3 totalRgb = flameRgb * (bodySoft * 0.50 + haloSoft * bloomStrength * 0.44)
                  + echoColor * (echoSharp * 0.90);
    totalRgb = max(vec3(0.0), totalRgb * (behindMask * masterAlpha) + dither * behindMask);

    if (dot(totalRgb, vec3(0.3333)) <= 0.001) {
        discard;
    }

    fragColor = vec4(totalRgb, 1.0);
}
