#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec3 delta0;
layout(location = 2) out vec3 delta1;
layout(location = 3) out vec3 viewPos;
layout(location = 4) out vec3 viewNormal;

void main() {
    vec4 mvPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * mvPos;
    texCoord0 = UV0;
    delta0 = Position - ModelOffset;
    delta1 = Position - TextureMat[1].xyz;
    viewPos = mvPos.xyz;
    viewNormal = normalize(mat3(ModelViewMat) * Normal);
}
