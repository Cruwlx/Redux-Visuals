#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 params = TextureMat[0].xyz;
    if (params.z < 0.5) {
        // Sample consecutive source texels, avoiding repeated bright copies of a thin line.
        vec2 sourceSize = vec2(textureSize(Sampler0, 0));
        vec2 axis = step(vec2(0.000001), params.xy);
        vec2 texel = axis / sourceSize;
        float sigma = max(dot(params.xy, sourceSize), 0.6);
        vec4 halo = texture(Sampler0, texCoord);
        float totalWeight = 1.0;
        for (int i = 1; i <= 8; ++i) {
            float x = float(i) / sigma;
            float weight = exp(-0.5 * x * x);
            vec2 offset = texel * float(i);
            halo += (texture(Sampler0, texCoord + offset) + texture(Sampler0, texCoord - offset)) * weight;
            totalWeight += 2.0 * weight;
        }
        fragColor = halo / totalWeight;
    } else {
        vec3 emission = texture(Sampler1, texCoord).rgb;
        vec4 bloom = texture(Sampler0, texCoord);
        vec3 scattered = bloom.rgb * vec3(0.62, 0.60, 0.95)
                       + bloom.a * vec3(0.38, 0.49, 0.96) * 2.75;
        fragColor = vec4(vec3(1.0) - exp(-emission * 1.2 - scattered * 0.95), 0.0);
    }
}
