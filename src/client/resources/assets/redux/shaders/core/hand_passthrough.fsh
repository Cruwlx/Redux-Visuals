#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 uv = clamp(gl_FragCoord.xy / size, vec2(0.001), vec2(0.999));
    vec4 c = texture(Sampler0, uv);
    if (c.a <= 0.004) {
        discard;
    }
    fragColor = c;
}
