#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 2) in vec2 UV0;
layout(location = 0) out vec2 skinUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // Keep coincident arm surfaces visible in the reverse-Z depth test.
    gl_Position.z += 0.000002 * gl_Position.w;
    skinUv = UV0;
}
