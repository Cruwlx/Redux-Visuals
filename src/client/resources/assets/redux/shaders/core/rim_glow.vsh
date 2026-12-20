#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec3 Normal;

layout(location = 0) out vec4 vertexColor;
layout(location = 1) out vec3 viewPos;
layout(location = 2) out vec3 viewNormal;

void main() {
    vec4 mvPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * mvPos;
    vertexColor = Color;
    viewPos = mvPos.xyz;
    viewNormal = normalize(mat3(ModelViewMat) * Normal);
}
