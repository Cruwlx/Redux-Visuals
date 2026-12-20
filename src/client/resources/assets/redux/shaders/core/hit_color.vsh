#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out vec3 viewPos;
layout(location = 5) out vec3 localPos;
#ifdef HIT_PLASMA
layout(location = 6) flat out vec3 plasmaP1;
layout(location = 7) flat out vec3 plasmaP2;
layout(location = 8) flat out vec3 plasmaP3;
#endif

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vec4 mvPos = ModelViewMat * vec4(Position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);

    vec4 lit = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
    vertexColor = vec4(mix(Color.rgb, lit.rgb, 0.35), Color.a);
    texCoord0 = UV0;
    viewPos = mvPos.xyz;
    localPos = Position;

    #ifdef HIT_PLASMA
    float t = TextureMat[0][0] * 10.0;
    plasmaP1 = normalize(vec3(cos(t / 98.0), 0.35 + 0.45 * sin(t / 131.0), sin(t / 178.0))) * 140.0;
    plasmaP2 = normalize(vec3(sin(-t / 124.0), 0.30 + 0.50 * cos(t / 151.0), cos(-t / 104.0))) * 140.0;
    plasmaP3 = normalize(vec3(cos(-t / 165.0), 0.40 + 0.40 * sin(t / 89.0), cos(t / 45.0))) * 140.0;
    #endif
}
