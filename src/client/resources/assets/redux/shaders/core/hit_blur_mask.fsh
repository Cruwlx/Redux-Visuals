#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec3 delta0;
layout(location = 2) in vec3 delta1;
layout(location = 3) in vec3 viewPos;
layout(location = 4) in vec3 viewNormal;

layout(location = 0) out vec4 fragColor;

float evalBoxyDist(vec3 delta, float radius, float seed, float aspectX, float aspectY, float rot) {
    float c = cos(rot);
    float s = sin(rot);
    vec3 d = delta;
    d.xy = mat2(c, -s, s, c) * d.xy;
    d.xz = mat2(c, s, -s, c) * d.xz;

    float aspectZ = clamp(2.0 - 0.5 * (aspectX + aspectY), 0.78, 1.25);
    d /= vec3(max(aspectX, 0.5), max(aspectY, 0.5), aspectZ);

    vec3 ad = abs(d);
    float lInf = max(ad.x, max(ad.y, ad.z));
    float l2 = length(d);
    float boxy = mix(l2, lInf * 1.15, 0.78);

    float wobble = 0.08 * sin(d.x * 13.0 + seed * 1.7) * cos(d.y * 11.0 - seed * 2.3)
                 + 0.06 * sin(d.z * 15.0 + seed * 3.1);
    return boxy + wobble * max(radius, 0.08);
}

void evalWave(
    vec3 delta,
    float radius,
    float softness,
    float alpha,
    float waveWidth,
    float seed,
    float aspectX,
    float aspectY,
    float rot,
    inout float outBlur,
    inout float outWaveRim,
    inout float outSil
) {
    if (alpha <= 0.002) {
        return;
    }
    float dist = evalBoxyDist(delta, radius, seed, aspectX, aspectY, rot);
    float spread = 1.0 - smoothstep(max(0.0, radius - softness), radius + softness * 0.25, dist);
    float blur = spread * alpha;
    float rimDist = (dist - radius * 0.88) / max(waveWidth, 0.02);
    float rim = exp(-rimDist * rimDist) * alpha * smoothstep(0.01, 0.12, spread);
    float sil = smoothstep(0.02, 0.14, spread) * alpha;

    outBlur = max(outBlur, blur);
    outWaveRim = max(outWaveRim, rim);
    outSil = max(outSil, sil);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.1) {
        discard;
    }

    float outBlur = 0.0;
    float outWaveRim = 0.0;
    float outSil = 0.0;

    evalWave(
        delta0,
        TextureMat[0].x,
        TextureMat[0].y,
        TextureMat[0].z,
        TextureMat[0].w,
        TextureMat[2].w,
        TextureMat[3].x,
        TextureMat[3].y,
        TextureMat[3].z,
        outBlur,
        outWaveRim,
        outSil
    );

    float s1 = TextureMat[3].w;
    evalWave(
        delta1,
        TextureMat[1].w,
        TextureMat[2].x,
        TextureMat[2].y,
        TextureMat[2].z,
        s1,
        1.0 + 0.18 * sin(s1 * 1.9),
        1.0 + 0.18 * cos(s1 * 2.3),
        0.45 * sin(s1 * 3.1),
        outBlur,
        outWaveRim,
        outSil
    );

    if (outBlur <= 0.002 && outSil <= 0.002) {
        discard;
    }

    float fresnel = pow(1.0 - clamp(abs(dot(normalize(viewNormal), normalize(-viewPos))), 0.0, 1.0), 2.0) * outBlur;
    fragColor = vec4(clamp(outBlur, 0.0, 1.0), clamp(outWaveRim, 0.0, 1.0), clamp(fresnel, 0.0, 1.0), clamp(outSil, 0.0, 1.0));
}
