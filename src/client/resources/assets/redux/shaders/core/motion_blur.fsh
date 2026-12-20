#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    float mode = TextureMat[0].x;

    if (mode > 0.5) {
        float blendFactor = clamp(TextureMat[1].z, 0.0, 0.65);
        fragColor = vec4(texture(Sampler0, uv).rgb, blendFactor);
        return;
    }

    float projScaleX = max(TextureMat[0].z, 0.1);
    float projScaleY = max(TextureMat[0].w, 0.1);
    float quality = TextureMat[1].x;
    float maxShift = max(TextureMat[1].y, 0.001);

    vec2 ndc = uv * 2.0 - 1.0;
    vec3 ray = vec3(ndc.x / projScaleX, ndc.y / projScaleY, -1.0);
    vec3 prevRay = mat3(ModelViewMat) * ray;

    float denom = max(-prevRay.z, 0.12);
    vec2 prevNdc = vec2(prevRay.x * projScaleX, prevRay.y * projScaleY) / denom;
    vec2 velocity = (prevNdc * 0.5 + 0.5) - uv;

    float speedSq = dot(velocity, velocity);
    vec3 center = texture(Sampler0, uv).rgb;
    if (speedSq < 0.00000036) {
        fragColor = vec4(center, 1.0);
        return;
    }

    float maxShiftSq = maxShift * maxShift;
    if (speedSq > maxShiftSq) {
        velocity *= maxShift * inversesqrt(speedSq);
    }

    vec2 uvMin = vec2(0.0005);
    vec2 uvMax = vec2(0.9995);
    vec3 color;

    if (quality < 4.0) {
        color = center * 0.50
              + (texture(Sampler0, clamp(uv - velocity * 0.50, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.50, uvMin, uvMax)).rgb) * 0.25;
    } else if (quality < 6.0) {
        color = center * 0.32
              + (texture(Sampler0, clamp(uv - velocity * 0.25, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.25, uvMin, uvMax)).rgb) * 0.22
              + (texture(Sampler0, clamp(uv - velocity * 0.50, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.50, uvMin, uvMax)).rgb) * 0.12;
    } else if (quality < 8.0) {
        color = center * 0.20
              + (texture(Sampler0, clamp(uv - velocity * 0.1667, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.1667, uvMin, uvMax)).rgb) * 0.18
              + (texture(Sampler0, clamp(uv - velocity * 0.3333, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.3333, uvMin, uvMax)).rgb) * 0.14
              + (texture(Sampler0, clamp(uv - velocity * 0.50, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.50, uvMin, uvMax)).rgb) * 0.08;
    } else {
        color = center * 0.16
              + (texture(Sampler0, clamp(uv - velocity * 0.125, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.125, uvMin, uvMax)).rgb) * 0.15
              + (texture(Sampler0, clamp(uv - velocity * 0.250, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.250, uvMin, uvMax)).rgb) * 0.13
              + (texture(Sampler0, clamp(uv - velocity * 0.375, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.375, uvMin, uvMax)).rgb) * 0.09
              + (texture(Sampler0, clamp(uv - velocity * 0.500, uvMin, uvMax)).rgb
               + texture(Sampler0, clamp(uv + velocity * 0.500, uvMin, uvMax)).rgb) * 0.05;
    }

    fragColor = vec4(color, 1.0);
}
