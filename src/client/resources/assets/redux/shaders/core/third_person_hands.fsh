#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 skinUv;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 skin = texture(Sampler0, skinUv);
    if (skin.a < 0.1) {
        discard;
    }
    fragColor = skin;
}
