#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Source mip (smaller mip on upsample, larger mip on downsample)
#ifdef BLOOM_UPSAMPLE
uniform sampler2D Sampler1; // Base mip at current destination resolution
#endif

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;
    vec4 LightDirAndDay;
    vec4 SunScreenAndVis;
    vec4 SunColorAndRain;
    vec4 FogColorAndDim;
    vec4 ResolutionAndQuality;
    vec4 EffectFlags0;
    vec4 EffectFlags1;
    vec4 EffectFlags2;
    vec4 TuneBloom;
    vec4 TuneRaysAO;
    vec4 TuneAtmosphere;
    vec4 TuneGrade0;
    vec4 TuneGrade1;
    vec4 TuneColor;          // w = bloomSpread
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    vec2 t = 1.0 / max(vec2(textureSize(Sampler0, 0)), vec2(1.0));

    #ifdef BLOOM_UPSAMPLE
    // Smooth 9-tap tent filter upsample (Jimenez 2014 / CoD AW)
    vec3 sum = texture(Sampler0, uv + vec2(-t.x, -t.y)).rgb * 1.0;
    sum += texture(Sampler0, uv + vec2( 0.0, -t.y)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2( t.x, -t.y)).rgb * 1.0;
    sum += texture(Sampler0, uv + vec2(-t.x,  0.0)).rgb * 2.0;
    sum += texture(Sampler0, uv).rgb * 4.0;
    sum += texture(Sampler0, uv + vec2( t.x,  0.0)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2(-t.x,  t.y)).rgb * 1.0;
    sum += texture(Sampler0, uv + vec2( 0.0,  t.y)).rgb * 2.0;
    sum += texture(Sampler0, uv + vec2( t.x,  t.y)).rgb * 1.0;
    vec3 up = sum * (1.0 / 16.0);

    vec3 base = texture(Sampler1, uv).rgb;
    float spread = clamp(TuneColor.w, 0.45, 0.96);
    fragColor = vec4(mix(base, up, spread) + base * 0.14, 1.0);
    #else
    // Energy-preserving 13-tap downsample (Jimenez 2014) — silky, flicker-free
    vec3 a = texture(Sampler0, uv + vec2(-2.0 * t.x,  2.0 * t.y)).rgb;
    vec3 b = texture(Sampler0, uv + vec2( 0.0,        2.0 * t.y)).rgb;
    vec3 c = texture(Sampler0, uv + vec2( 2.0 * t.x,  2.0 * t.y)).rgb;
    vec3 d = texture(Sampler0, uv + vec2(-2.0 * t.x,  0.0)).rgb;
    vec3 e = texture(Sampler0, uv).rgb;
    vec3 f = texture(Sampler0, uv + vec2( 2.0 * t.x,  0.0)).rgb;
    vec3 g = texture(Sampler0, uv + vec2(-2.0 * t.x, -2.0 * t.y)).rgb;
    vec3 h = texture(Sampler0, uv + vec2( 0.0,       -2.0 * t.y)).rgb;
    vec3 i = texture(Sampler0, uv + vec2( 2.0 * t.x, -2.0 * t.y)).rgb;
    vec3 j = texture(Sampler0, uv + vec2(-t.x,  t.y)).rgb;
    vec3 k = texture(Sampler0, uv + vec2( t.x,  t.y)).rgb;
    vec3 l = texture(Sampler0, uv + vec2(-t.x, -t.y)).rgb;
    vec3 m = texture(Sampler0, uv + vec2( t.x, -t.y)).rgb;

    vec3 outCol = e * 0.125;
    outCol += (a + c + g + i) * 0.03125;
    outCol += (b + d + f + h) * 0.0625;
    outCol += (j + k + l + m) * 0.125;
    fragColor = vec4(clamp(outCol, vec3(0.0), vec3(6.0)), 1.0);
    #endif
}
