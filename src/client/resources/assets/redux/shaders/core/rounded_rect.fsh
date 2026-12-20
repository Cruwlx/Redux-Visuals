#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 halfSize;
layout(location = 3) flat in ivec2 radii;

layout(location = 0) out vec4 fragColor;

float cornerRadius(vec2 p) {
    int bits = p.y < 0.0 ? radii.x : radii.y;
    int shift = p.x < 0.0 ? 0 : 8;
    return float((bits >> shift) & 255) * 0.5;
}

float evalRoundedRectSdf(vec2 p) {
    float r = cornerRadius(p);
    vec2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

void main() {
    vec2 dx = dFdx(localPos);
    vec2 dy = dFdy(localPos);
    float px = max(0.5 * (length(dx) + length(dy)), 1e-4);
    float aa = px * 0.65;

    float d0 = evalRoundedRectSdf(localPos + dx * (-0.125) + dy * (-0.375));
    float d1 = evalRoundedRectSdf(localPos + dx * ( 0.375) + dy * (-0.125));
    float d2 = evalRoundedRectSdf(localPos + dx * ( 0.125) + dy * ( 0.375));
    float d3 = evalRoundedRectSdf(localPos + dx * (-0.375) + dy * ( 0.125));
    float coverage = 0.25 * (
        (1.0 - smoothstep(-aa, aa, d0)) +
        (1.0 - smoothstep(-aa, aa, d1)) +
        (1.0 - smoothstep(-aa, aa, d2)) +
        (1.0 - smoothstep(-aa, aa, d3))
    );

    float a = vertexColor.a * coverage;
    if (a <= 0.0) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, a);
}
