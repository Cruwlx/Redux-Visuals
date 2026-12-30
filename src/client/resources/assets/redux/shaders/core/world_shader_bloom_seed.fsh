#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Scene color copy (RGBA8 sRGB)

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;
    vec4 LightDirAndDay;
    vec4 SunScreenAndVis;
    vec4 SunColorAndRain;
    vec4 FogColorAndDim;     // w = dimType (0=Overworld, 1=Nether, 2=End)
    vec4 ResolutionAndQuality;
    vec4 EffectFlags0;
    vec4 EffectFlags1;
    vec4 EffectFlags2;
    vec4 TuneBloom;          // x = threshold, y = knee, z = bloomStrength, w = emissiveBoost
    vec4 TuneRaysAO;
    vec4 TuneAtmosphere;
    vec4 TuneGrade0;
    vec4 TuneGrade1;
    vec4 TuneColor;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float luminance(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec3 extractBloom(vec3 srgb, float threshold, float knee, float emissiveBoost, float dimType, float dayFactor) {
    srgb = clamp(srgb, vec3(0.0), vec3(1.0));
    vec3 lin = pow(max(srgb, vec3(1e-5)), vec3(2.2));
    float lum = luminance(lin);
    float maxC = max(srgb.r, max(srgb.g, srgb.b));
    float minC = min(srgb.r, min(srgb.g, srgb.b));
    float sat = (maxC - minC) / max(maxC, 0.001);

    // 1. Soft quadratic highlight threshold (sunlit grass, roof highlights, sky horizon, clouds, speculars)
    float k = max(knee, 0.05);
    float soft = clamp(lum - threshold + k, 0.0, 2.0 * k);
    soft = (soft * soft) / (4.0 * k);
    float contrib = max(soft, lum - threshold) / max(lum, 1e-4);
    vec3 highlightBloom = lin * clamp(contrib, 0.0, 2.5);

    // 2. Smart emissive block glow detector (lanterns, torches, fire, lava, glowstone, froglight, sea lanterns)
    float warmCore = smoothstep(0.24, 0.58, srgb.r - srgb.b)
            * smoothstep(0.42, 0.80, srgb.g)
            * smoothstep(0.68, 0.94, maxC)
            * smoothstep(0.26, 0.60, sat);
    // Super bright white-yellow flame center inside lanterns/torches/glowstone
    float whiteHot = smoothstep(0.84, 0.98, maxC) * smoothstep(0.76, 0.95, srgb.r) * smoothstep(0.62, 0.92, srgb.g);
    // Cool emissive blocks (sea lanterns, soul lanterns, cyan froglight, beacon, amethyst/end crystal)
    float coolEmissive = smoothstep(0.18, 0.50, srgb.b - srgb.r)
            * smoothstep(0.45, 0.85, srgb.g)
            * smoothstep(0.60, 0.92, maxC)
            * smoothstep(0.20, 0.55, sat);

    // Boost emissives more vividly at night & in Nether/End where light blocks pop magically
    float darkBoost = mix(1.55, 0.92, dayFactor);
    if (dimType > 0.5) {
        darkBoost = 1.65;
    }

    float emAmt = max(max(warmCore, whiteHot * 0.72), coolEmissive * 0.78) * emissiveBoost * darkBoost;
    vec3 emColor = lin * emAmt;
    // Slight warm bloom halation for torches/lanterns
    if (warmCore > 0.05) {
        emColor *= mix(vec3(1.0), vec3(1.22, 0.96, 0.70), warmCore * 0.55);
    }

    vec3 total = highlightBloom + emColor;
    return clamp(total, vec3(0.0), vec3(4.0));
}

void main() {
    vec2 uv = clamp(texCoord, vec2(0.001), vec2(0.999));
    vec2 texel = 1.0 / max(vec2(textureSize(Sampler0, 0)), vec2(1.0));

    float threshold = TuneBloom.x;
    float knee = TuneBloom.y;
    float emissiveBoost = TuneBloom.w;
    float dimType = FogColorAndDim.w;
    float dayFactor = LightDirAndDay.w;

    // 4-tap Karis-averaged box filter eliminates subpixel shimmering & lantern fireflies
    vec2 o = texel * 0.75;
    vec3 c0 = extractBloom(texture(Sampler0, uv + vec2(-o.x, -o.y)).rgb, threshold, knee, emissiveBoost, dimType, dayFactor);
    vec3 c1 = extractBloom(texture(Sampler0, uv + vec2( o.x, -o.y)).rgb, threshold, knee, emissiveBoost, dimType, dayFactor);
    vec3 c2 = extractBloom(texture(Sampler0, uv + vec2(-o.x,  o.y)).rgb, threshold, knee, emissiveBoost, dimType, dayFactor);
    vec3 c3 = extractBloom(texture(Sampler0, uv + vec2( o.x,  o.y)).rgb, threshold, knee, emissiveBoost, dimType, dayFactor);

    float w0 = 1.0 / (1.0 + luminance(c0));
    float w1 = 1.0 / (1.0 + luminance(c1));
    float w2 = 1.0 / (1.0 + luminance(c2));
    float w3 = 1.0 / (1.0 + luminance(c3));

    vec3 result = (c0 * w0 + c1 * w1 + c2 * w2 + c3 * w3) / max(w0 + w1 + w2 + w3, 1e-4);
    fragColor = vec4(result, 1.0);
}
