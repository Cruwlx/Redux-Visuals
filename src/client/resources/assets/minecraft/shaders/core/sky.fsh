#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;

layout(location = 0) out vec4 fragColor;

void main() {
    float skyEnd = abs(FogSkyEnd);
    vec4 skyFogColor = vec4(FogColor.rgb, FogSkyEnd < 0.0 ? FogColor.a : 1.0);
    fragColor = apply_fog(ColorModulator, sphericalVertexDistance, cylindricalVertexDistance, 0.0, skyEnd, skyEnd, skyEnd, skyFogColor);
}
