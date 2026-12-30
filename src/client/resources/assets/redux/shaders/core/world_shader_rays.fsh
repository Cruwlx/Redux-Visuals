#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Scene color copy
uniform sampler2D Sampler1; // Scene depth (Reverse-Z)

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;
    vec4 LightDirAndDay;     // xyz = lightDir, w = dayFactor
    vec4 SunScreenAndVis;    // xy = sunUv, z = lightFacing, w = onScreenVis
    vec4 SunColorAndRain;    // xyz = lightColor, w = rainClearness
    vec4 FogColorAndDim;     // xyz = skyColor, w = dimType
    vec4 ResolutionAndQuality; // xy = res, z = quality, w = master
    vec4 EffectFlags0;       // x = sunRays
    vec4 EffectFlags1;
    vec4 EffectFlags2;
    vec4 TuneBloom;
    vec4 TuneRaysAO;         // x = rayStrength, y = rayDensity
    vec4 TuneAtmosphere;
    vec4 TuneGrade0;
    vec4 TuneGrade1;
    vec4 TuneColor;          // z = rayDecay
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
}

float luminance(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec2 uv = clamp(texCoord, vec2(0.001), vec2(0.999));
    float lightFacing = SunScreenAndVis.z;
    float rainClear = SunColorAndRain.w;
    float dayFactor = LightDirAndDay.w;
    vec3 lightDir = LightDirAndDay.xyz;

    float heightGate = smoothstep(-0.14, 0.12, lightDir.y);
    float facingGate = smoothstep(-0.08, 0.36, lightFacing);
    float activeAmt = heightGate * facingGate * smoothstep(0.05, 0.65, rainClear);

    if (EffectFlags0.x < 0.5 || activeAmt <= 0.005) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 aspect = vec2(ResolutionAndQuality.x / max(ResolutionAndQuality.y, 1.0), 1.0);
    // Clamp off-screen sun softly so side crepuscular shafts still stream cleanly across roofs & hills
    vec2 sunUvRaw = SunScreenAndVis.xy;
    vec2 sunUv = clamp(sunUvRaw, vec2(-0.35), vec2(1.35));

    float quality = ResolutionAndQuality.z;
    int samples = quality >= 1.5 ? 24 : (quality >= 0.5 ? 16 : 10);
    float density = clamp(TuneRaysAO.y, 0.35, 1.15);
    float decay = clamp(TuneColor.z, 0.86, 0.975);

    vec2 deltaUv = (sunUv - uv) * (density / float(samples));
    // Cap max ray length so wide FOV corners never undersample
    float dLen = length(deltaUv);
    if (dLen > 0.075) {
        deltaUv *= 0.075 / dLen;
    }

    float jitter = ign(gl_FragCoord.xy);
    vec2 curUv = uv + deltaUv * jitter;

    float illuminationDecay = 1.0;
    vec3 accum = vec3(0.0);
    float skyAccum = 0.0;
    float invSamples = 1.0 / float(samples);

    for (int i = 0; i < 24; i++) {
        if (i >= samples) break;
        vec2 sUv = clamp(curUv, vec2(0.001), vec2(0.999));
        float d = texture(Sampler1, sUv).r;
        // True geometric sky occlusion (roofs, pillars, trees, terrain block rays cleanly!)
        float isSky = 1.0 - smoothstep(0.000010, 0.000080, d);
        if (isSky > 0.01) {
            vec3 skyCol = texture(Sampler0, sUv).rgb;
            vec3 skyLin = pow(max(skyCol, vec3(1e-5)), vec3(2.2));
            float skyLum = luminance(skyLin);
            // Weight strongly toward sun disk / bright clouds / horizon opening
            float distToSun = length((sUv - sunUvRaw) * aspect);
            float sunFocus = exp(-distToSun * 1.95) * 0.85 + exp(-distToSun * 0.58) * 0.35;
            float openWeight = isSky * (0.28 + skyLum * 0.95) * (0.35 + sunFocus * 1.35);
            accum += skyLin * openWeight * illuminationDecay;
            skyAccum += isSky * openWeight * illuminationDecay;
        }
        curUv += deltaUv;
        illuminationDecay *= decay;
    }

    vec3 avgCol = accum * invSamples;
    float avgMask = skyAccum * invSamples;

    // Blend real sampled sky hue with golden/moonlit shaft tint for lush atmospheric shafts
    vec3 shaftTint = SunColorAndRain.xyz;
    float isNight = 1.0 - dayFactor;
    shaftTint = mix(shaftTint, vec3(0.55, 0.72, 1.0), isNight * 0.75);
    vec3 rayColor = mix(avgCol, shaftTint * (avgMask * 1.15), 0.52);

    // Distance radial falloff from projected sun position
    float viewDistSun = length((uv - sunUvRaw) * aspect);
    float radial = exp(-viewDistSun * mix(0.85, 0.55, isNight)) * 0.88 + 0.12;

    // Soften night moonbeams vs bright daytime god rays
    float timeScale = mix(0.32, 1.0, dayFactor);
    // Keep soft foreground haze occlusion balanced so sky doesn't over-blow
    float selfDepth = texture(Sampler1, uv).r;
    float selfGeoBoost = selfDepth <= 0.000015 ? 0.58 : 1.0;

    vec3 finalRay = rayColor * radial * activeAmt * timeScale * selfGeoBoost * 1.28;
    // Clamp extreme HDR spikes for silky stability
    finalRay = clamp(finalRay, vec3(0.0), vec3(2.8));
    fragColor = vec4(finalRay, clamp(avgMask, 0.0, 1.0));
}
