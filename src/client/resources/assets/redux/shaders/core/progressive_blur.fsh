#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 halfSize;
layout(location = 3) flat in ivec2 radii;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 q = abs(localPos) - halfSize;
    float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0));
    float coverage = clamp(0.5 - d / max(fwidth(d), 1e-4), 0.0, 1.0);
    if (coverage <= 0.0) {
        discard;
    }

    float totalH = max(halfSize.y * 2.0, 1.0);
    float yNorm = clamp((localPos.y + halfSize.y) / totalH, 0.0, 1.0);
    float t = 1.0 - yNorm;
    float alpha = coverage * smoothstep(0.0, 0.85, t) * vertexColor.a;
    if (alpha <= 0.001) {
        discard;
    }

    vec2 texSize = vec2(textureSize(Sampler0, 0));
    vec2 uv = gl_FragCoord.xy / (texSize * 2.0);
    vec3 color = texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    fragColor = vec4(color + dither / 255.0, alpha);
}
