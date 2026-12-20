#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;

layout(location = 0) out vec3 skyDir;
#ifdef SKY_PLASMA
layout(location = 1) flat out vec3 plasmaP1;
layout(location = 2) flat out vec3 plasmaP2;
layout(location = 3) flat out vec3 plasmaP3;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    skyDir = Position;

    #ifdef SKY_PLASMA
    float t = ModelOffset.x * 10.0;
    plasmaP1 = normalize(vec3(cos(t / 98.0), 0.35 + 0.45 * sin(t / 131.0), sin(t / 178.0))) * 140.0;
    plasmaP2 = normalize(vec3(sin(-t / 124.0), 0.30 + 0.50 * cos(t / 151.0), cos(-t / 104.0))) * 140.0;
    plasmaP3 = normalize(vec3(cos(-t / 165.0), 0.40 + 0.40 * sin(t / 89.0), cos(t / 45.0))) * 140.0;
    #endif
}
