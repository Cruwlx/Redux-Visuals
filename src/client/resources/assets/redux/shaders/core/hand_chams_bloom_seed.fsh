#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 uv = 2.0 * gl_FragCoord.xy / size;
    vec2 texel = 1.0 / size;

    float a = texture(InSampler, clamp(uv, vec2(0.001), vec2(0.999))).a * 4.0;
    a += texture(InSampler, clamp(uv + vec2(-texel.x, -texel.y), vec2(0.001), vec2(0.999))).a;
    a += texture(InSampler, clamp(uv + vec2( texel.x, -texel.y), vec2(0.001), vec2(0.999))).a;
    a += texture(InSampler, clamp(uv + vec2(-texel.x,  texel.y), vec2(0.001), vec2(0.999))).a;
    a += texture(InSampler, clamp(uv + vec2( texel.x,  texel.y), vec2(0.001), vec2(0.999))).a;
    a *= 0.125;

    fragColor = vec4(a, a, a, 1.0);
}
