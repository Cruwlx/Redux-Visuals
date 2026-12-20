#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float evalNeonWave1(vec2 uv, float timeSec) {
    return 0.065 * sin(uv.y * 24.0 - timeSec * 3.4 + uv.x * 11.0)
         + 0.030 * cos(uv.y * 41.0 + timeSec * 2.3);
}

float evalNeonWave2(vec2 uv, float timeSec) {
    return 0.095 * cos(uv.y * 20.0 + timeSec * 2.8 - uv.x * 12.0)
         + 0.040 * sin(uv.y * 34.0 - timeSec * 3.7);
}

void main() {
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / size;
    vec2 texel = 1.0 / size;
    vec2 clampedUv = clamp(uv, vec2(0.001), vec2(0.999));

    float shiftX = TextureMat[0].x;
    float shiftY = TextureMat[0].y;
    float dt = TextureMat[0].z;
    float decay = TextureMat[0].w;
    float fireAmount = TextureMat[1].x;
    float timeSec = TextureMat[1].y;
    float bodyStamp = TextureMat[1].z;
    float neonSync = TextureMat[1].w;

    float w1 = sin(uv.y * 16.0 - timeSec * 5.2 + uv.x * 11.0);
    float w2 = cos(uv.x * 19.0 + timeSec * 4.1 - uv.y * 13.0);
    vec2 turb = vec2(w1 * 0.65 + w2 * 0.35, 0.35 * sin(uv.x * 23.0 - timeSec * 6.0)) * (0.0028 * fireAmount * dt * 60.0);
    float buoyancy = 0.0038 * fireAmount * dt * 60.0;

    vec2 advUv = uv + vec2(shiftX, shiftY - buoyancy) - turb;
    bool inBounds = advUv.x >= 0.001 && advUv.x <= 0.999 && advUv.y >= 0.001 && advUv.y <= 0.999;

    float prevBody = 0.0;
    float prevEcho = 0.0;
    if (inBounds) {
        vec2 bStep = texel * (1.2 + 0.8 * fireAmount);
        vec2 sC = texture(Sampler0, advUv).rg;
        vec2 sL = texture(Sampler0, clamp(advUv + vec2(-bStep.x, 0.0), vec2(0.001), vec2(0.999))).rg;
        vec2 sR = texture(Sampler0, clamp(advUv + vec2( bStep.x, 0.0), vec2(0.001), vec2(0.999))).rg;
        vec2 sD = texture(Sampler0, clamp(advUv + vec2(0.0, -bStep.y), vec2(0.001), vec2(0.999))).rg;
        vec2 sU = texture(Sampler0, clamp(advUv + vec2(0.0,  bStep.y), vec2(0.001), vec2(0.999))).rg;

        prevBody = (sC.r * 2.2 + sL.r + sR.r + sD.r + sU.r) / 6.2;
        prevEcho = (sC.g * 5.0 + sL.g + sR.g + sD.g + sU.g) / 9.0;

        float flicker = 0.96 + 0.04 * hash21(uv * 120.0 + timeSec);
        prevBody *= decay * flicker;
        prevEcho *= mix(decay, decay * 0.975, 0.55);
    }

    float liveBody;
    float liveEdge;
    if (neonSync > 0.5) {
        float b = clamp(texture(Sampler2, clampedUv).r, 0.0, 1.0);
        float bx = texture(Sampler2, clamp(uv + vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).r
                 - texture(Sampler2, clamp(uv - vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).r;
        float by = texture(Sampler2, clamp(uv + vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).r
                 - texture(Sampler2, clamp(uv - vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).r;
        float gradLen = max(0.5 * length(vec2(bx, by)), 0.003);

        float iso1 = clamp(0.49 + evalNeonWave1(uv, timeSec), 0.14, 0.86);
        float iso2 = clamp(0.39 + evalNeonWave2(uv, timeSec), 0.12, 0.84);
        float dPx1 = abs(b - iso1) / gradLen;
        float dPx2 = abs(b - iso2) / gradLen;

        float c1 = exp(-(dPx1 * dPx1) / 3.4);
        float c2 = exp(-(dPx2 * dPx2) / 2.8);
        float bandMask = smoothstep(0.06, 0.22, b) * smoothstep(0.96, 0.78, b);

        liveBody = smoothstep(iso1 - 0.030, iso1 + 0.035, b);
        liveEdge = clamp((c1 + c2 * 0.90) * bandMask, 0.0, 1.0);
    } else {
        float liveSil = clamp(texture(Sampler1, clampedUv).a, 0.0, 1.0);
        vec2 edgeStep = texel * 1.45;
        float ringCov = 0.0;
        ringCov += texture(Sampler1, clamp(uv + vec2( edgeStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2(-edgeStep.x, 0.0), vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2(0.0,  edgeStep.y), vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2(0.0, -edgeStep.y), vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2( edgeStep.x,  edgeStep.y) * 0.72, vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2(-edgeStep.x,  edgeStep.y) * 0.72, vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2( edgeStep.x, -edgeStep.y) * 0.72, vec2(0.001), vec2(0.999))).a;
        ringCov += texture(Sampler1, clamp(uv + vec2(-edgeStep.x, -edgeStep.y) * 0.72, vec2(0.001), vec2(0.999))).a;
        ringCov *= 0.125;

        liveBody = liveSil;
        liveEdge = smoothstep(0.06, 0.65, clamp((liveSil - ringCov) * 2.2, 0.0, 1.0));
    }

    float newBody = max(prevBody, liveBody * bodyStamp);
    float newEcho = max(prevEcho, liveEdge * 0.98);

    fragColor = vec4(clamp(newBody, 0.0, 1.0), clamp(newEcho, 0.0, 1.0), 0.0, 1.0);
}
