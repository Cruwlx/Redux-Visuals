#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in ivec2 params;

layout(location = 0) out vec4 fragColor;

float median(float r, float g, float b) {
    return max(min(r, g), min(max(r, g), b));
}

float sampleMtsdf(vec2 uv, float msdfBlend) {
    vec4 msd = texture(Sampler0, uv);
    float msdf = median(msd.r, msd.g, msd.b);
    return mix(msd.a, msdf, msdfBlend);
}

void main() {
    float range = float(params.x & 255) * 0.5;
    vec2 unitRange = vec2(range) / vec2(textureSize(Sampler0, 0));
    vec2 dx = dFdx(texCoord);
    vec2 dy = dFdy(texCoord);
    vec2 screenTexSize = vec2(1.0) / max(abs(dx) + abs(dy), vec2(1e-6));
    float screenPxRange = max(0.5 * dot(unitRange, screenTexSize), 1.0);

    float msdfBlend = smoothstep(1.2, 3.2, screenPxRange);
    float sd;
    if (screenPxRange < 3.5) {
        sd = 0.25 * (
            sampleMtsdf(texCoord + 0.35 * dx + 0.15 * dy, msdfBlend) +
            sampleMtsdf(texCoord - 0.35 * dx - 0.15 * dy, msdfBlend) +
            sampleMtsdf(texCoord - 0.15 * dx + 0.35 * dy, msdfBlend) +
            sampleMtsdf(texCoord + 0.15 * dx - 0.35 * dy, msdfBlend)
        );
    } else {
        sd = sampleMtsdf(texCoord, msdfBlend);
    }

    float a = vertexColor.a * clamp((sd - 0.5) * screenPxRange + 0.5, 0.0, 1.0);
    if (a <= 0.001) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, a);
}
