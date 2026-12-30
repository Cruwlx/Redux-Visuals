#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Scene color copy (RGBA8 sRGB)
uniform sampler2D Sampler1; // Scene depth (Reverse-Z)
uniform sampler2D Sampler2; // Half-res blurred AO (R=ssao, G=contactShadow, B=packedDist)
uniform sampler2D Sampler3; // Quarter/half-res volumetric sun/moon rays (RGBA16F)
uniform sampler2D Sampler4; // Half-res HDR bloom pyramid output (RGBA16F)

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;   // xyz = wrappedCamPos (mod 256), w = timeSec
    vec4 LightDirAndDay;     // xyz = activeLightDir, w = dayFactor
    vec4 SunScreenAndVis;    // xy = sunUv, z = lightFacing, w = onScreenVis
    vec4 SunColorAndRain;    // xyz = lightColor, w = rainClearness
    vec4 FogColorAndDim;     // xyz = skyColor (sRGB), w = dimType (0=Overworld, 1=Nether, 2=End)
    vec4 ResolutionAndQuality; // xy = res, z = quality, w = masterIntensity
    vec4 EffectFlags0;       // x = sunRays, y = bloom, z = ssao, w = contactShadows
    vec4 EffectFlags1;       // x = waterSSR, y = atmosphere, z = tonemap, w = lensFlare
    vec4 EffectFlags2;       // x = vignette, y = sharpen, z = underwaterFlag, w = depthFar
    vec4 TuneBloom;          // x = threshold, y = knee, z = bloomStrength, w = emissiveBoost
    vec4 TuneRaysAO;         // x = rayStrength, y = rayDensity, z = ssaoStrength, w = contactStrength
    vec4 TuneAtmosphere;     // x = fogScatter, y = fogHeightFalloff, z = waterStrength, w = sunWarmth
    vec4 TuneGrade0;         // x = exposure, y = contrast, z = saturation, w = vibrance
    vec4 TuneGrade1;         // x = vignetteStrength, y = lensFlareStrength, z = sharpenStrength, w = chromaticStrength
    vec4 TuneColor;          // x = shadowCoolness, y = presetId, z = rayDecay, w = bloomSpread
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
}

float luminance(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), u.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

vec3 reconstructRelPos(vec2 uv, float depth) {
    #ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    float clipZ = depth;
    #else
    float clipZ = depth * 2.0 - 1.0;
    #endif
    vec4 clip = vec4(uv * 2.0 - 1.0, clipZ, 1.0);
    vec4 world = InvViewProj * clip;
    return world.xyz / max(abs(world.w), 1e-6);
}

vec2 projectRelPos(vec3 relPos) {
    vec4 clip = ViewProj * vec4(relPos, 1.0);
    if (clip.w <= 1e-4) {
        return vec2(-1.0);
    }
    return (clip.xy / clip.w) * 0.5 + 0.5;
}

vec3 reconstructNormal(vec2 uv, float dC, vec3 pC, vec2 texel) {
    vec2 uvL = clamp(uv - vec2(texel.x, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvR = clamp(uv + vec2(texel.x, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvD = clamp(uv - vec2(0.0, texel.y), vec2(0.001), vec2(0.999));
    vec2 uvU = clamp(uv + vec2(0.0, texel.y), vec2(0.001), vec2(0.999));

    float dL = texture(Sampler1, uvL).r;
    float dR = texture(Sampler1, uvR).r;
    float dD = texture(Sampler1, uvD).r;
    float dU = texture(Sampler1, uvU).r;

    vec3 pL = reconstructRelPos(uvL, dL);
    vec3 pR = reconstructRelPos(uvR, dR);
    vec3 pD = reconstructRelPos(uvD, dD);
    vec3 pU = reconstructRelPos(uvU, dU);

    vec3 dX = (abs(dR - dC) < abs(dC - dL)) ? (pR - pC) : (pC - pL);
    vec3 dY = (abs(dU - dC) < abs(dC - dD)) ? (pU - pC) : (pC - pD);
    vec3 n = cross(dX, dY);
    float len = length(n);
    if (len < 1e-6) {
        return vec3(0.0, 1.0, 0.0);
    }
    n /= len;
    if (dot(n, -pC) < 0.0) {
        n = -n;
    }
    return n;
}

// Calibrated ACES Fitted curve (Stephen Hill) — silky filmic highlight rolloff
vec3 acesFilm(vec3 x) {
    x = max(x, vec3(0.0));
    const mat3 ACESInputMat = mat3(
        0.59719, 0.07600, 0.02840,
        0.35458, 0.90834, 0.13383,
        0.04823, 0.01566, 0.83777
    );
    const mat3 ACESOutputMat = mat3(
        1.60475, -0.10208, -0.00327,
        -0.53108, 1.10813, -0.07276,
        -0.07367, -0.00605, 1.07602
    );
    x = ACESInputMat * x;
    vec3 a = x * (x + 0.0245786) - 0.000090537;
    vec3 b = x * (0.983729 * x + 0.4329510) + 0.238081;
    return clamp(ACESOutputMat * (a / b), 0.0, 1.0);
}

// Bilateral 4-tap depth-weighted upsample for half-res AO so block edges stay razor sharp
vec2 sampleAO(vec2 uv, float packedDist) {
    vec2 aoTexel = 1.0 / max(vec2(textureSize(Sampler2, 0)), vec2(1.0));
    vec2 offsets[4] = vec2[4](
        vec2(-0.45, -0.45),
        vec2( 0.45, -0.45),
        vec2(-0.45,  0.45),
        vec2( 0.45,  0.45)
    );
    vec2 acc = vec2(0.0);
    float wSum = 0.0;
    float invSigma = 1.0 / max(0.010 + packedDist * 0.075, 0.010);

    for (int i = 0; i < 4; i++) {
        vec3 s = texture(Sampler2, clamp(uv + offsets[i] * aoTexel, vec2(0.001), vec2(0.999))).rgb;
        float dd = abs(s.b - packedDist) * invSigma;
        float w = exp(-dd * dd * 3.0) + 0.002;
        acc += s.rg * w;
        wSum += w;
    }
    return acc / max(wSum, 1e-4);
}

// Edge-aware upsample for quarter/half-res god rays so roof silhouettes never bleed halos
vec3 sampleRays(vec2 uv, float isSky, float dist) {
    vec2 rTexel = 1.0 / max(vec2(textureSize(Sampler3, 0)), vec2(1.0));
    vec2 offsets[4] = vec2[4](
        vec2(-0.6, -0.6),
        vec2( 0.6, -0.6),
        vec2(-0.6,  0.6),
        vec2( 0.6,  0.6)
    );
    vec3 acc = texture(Sampler3, uv).rgb * 0.40;
    float wSum = 0.40;
    for (int i = 0; i < 4; i++) {
        vec2 sUv = clamp(uv + offsets[i] * rTexel, vec2(0.001), vec2(0.999));
        float sd = texture(Sampler1, sUv).r;
        float sSky = sd <= 0.000015 ? 1.0 : 0.0;
        float match = (sSky == isSky) ? 1.0 : 0.45;
        float w = 0.15 * match;
        acc += texture(Sampler3, sUv).rgb * w;
        wSum += w;
    }
    return acc / max(wSum, 1e-4);
}

// Smooth water capillary wave normal in wrapped world XZ space
vec3 evalWaterNormal(vec2 worldXZ, float timeSec, float dist) {
    float waveFade = 1.0 - smoothstep(26.0, 96.0, dist);
    if (waveFade <= 0.01) {
        return vec3(0.0, 1.0, 0.0);
    }
    vec2 p1 = worldXZ * 1.15 + vec2(timeSec * 0.42, timeSec * 0.24);
    vec2 p2 = worldXZ * 2.35 - vec2(timeSec * 0.31, -timeSec * 0.48);
    float eps = 0.08;
    float h0 = noise2(p1) * 0.62 + noise2(p2) * 0.38;
    float hx = noise2(p1 + vec2(eps, 0.0)) * 0.62 + noise2(p2 + vec2(eps * 1.4, 0.0)) * 0.38;
    float hz = noise2(p1 + vec2(0.0, eps)) * 0.62 + noise2(p2 + vec2(0.0, eps * 1.4)) * 0.38;
    vec2 grad = vec2(hx - h0, hz - h0) * (1.55 * waveFade / eps);
    return normalize(vec3(-grad.x, 1.0, -grad.y));
}

// Compact depth-checked screen-space reflection for water
vec3 traceWaterSSR(vec3 relPos, vec3 reflDir, vec3 skyFallback, float quality, float jitter) {
    int steps = quality >= 1.5 ? 10 : (quality >= 0.5 ? 6 : 3);
    float maxLen = quality >= 1.5 ? 28.0 : 18.0;
    vec3 rayStart = relPos + vec3(0.0, 0.08, 0.0);

    for (int s = 0; s < 10; s++) {
        if (s >= steps) break;
        float tNorm = (float(s) + 0.35 + jitter * 0.55) / float(steps);
        float t = maxLen * (tNorm * tNorm * 0.72 + tNorm * 0.28);
        vec3 sp = rayStart + reflDir * t;
        vec2 sUv = projectRelPos(sp);
        if (sUv.x < 0.01 || sUv.x > 0.99 || sUv.y < 0.01 || sUv.y > 0.99) {
            break;
        }
        float sd = texture(Sampler1, sUv).r;
        if (sd <= 0.000015) {
            continue;
        }
        vec3 hitPos = reconstructRelPos(sUv, sd);
        float diff = length(sp) - length(hitPos);
        if (diff > 0.12 && diff < (0.85 + t * 0.24)) {
            vec2 edge = min(sUv, 1.0 - sUv);
            float edgeFade = smoothstep(0.01, 0.14, min(edge.x, edge.y));
            vec3 hitCol = pow(max(texture(Sampler0, sUv).rgb, vec3(1e-5)), vec3(2.2));
            return mix(skyFallback, hitCol, edgeFade * 0.78);
        }
    }
    return skyFallback;
}

// Lightweight optical lens glare / anamorphic streak when looking toward unoccluded sun
vec3 evalLensFlare(vec2 uv, vec2 sunUv, float onScreenVis, float rainClear, float dayFactor, vec3 lightCol, float strength) {
    if (onScreenVis <= 0.01 || strength <= 0.005 || rainClear <= 0.08) {
        return vec3(0.0);
    }
    // Check sun occlusion directly at sun disk (single fast depth tap!)
    float sunDepth = texture(Sampler1, clamp(sunUv, vec2(0.002), vec2(0.998))).r;
    float sunVis = (sunDepth <= 0.000025) ? 1.0 : 0.22;
    float vis = onScreenVis * sunVis * smoothstep(0.08, 0.65, rainClear) * mix(0.28, 1.0, dayFactor);
    if (vis <= 0.005) {
        return vec3(0.0);
    }

    vec2 aspect = vec2(ResolutionAndQuality.x / max(ResolutionAndQuality.y, 1.0), 1.0);
    vec2 center = vec2(0.5);
    vec2 dir = center - sunUv;

    vec3 flare = vec3(0.0);
    // Soft horizontal anamorphic sun streak
    vec2 dSun = (uv - sunUv) * aspect;
    float streak = exp(-abs(dSun.y) * 28.0) * exp(-abs(dSun.x) * 2.2);
    flare += lightCol * streak * 0.22;

    // 3 tasteful subtle optical ghosts across the screen axis
    const float pos[3] = float[3](0.45, 0.88, 1.42);
    const float rad[3] = float[3](18.0, 26.0, 12.0);
    const vec3 tint[3] = vec3[3](
        vec3(1.00, 0.82, 0.56),
        vec3(0.58, 0.84, 1.00),
        vec3(0.95, 0.72, 0.90)
    );
    for (int i = 0; i < 3; i++) {
        vec2 gPos = sunUv + dir * pos[i];
        float d = length((uv - gPos) * aspect);
        float ring = exp(-d * rad[i]) * 0.14;
        flare += tint[i] * ring;
    }

    return flare * vis * strength * 0.55;
}

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    vec2 res = max(ResolutionAndQuality.xy, vec2(1.0));
    vec2 texel = 1.0 / res;
    float quality = ResolutionAndQuality.z;
    float master = clamp(ResolutionAndQuality.w, 0.0, 1.5);
    float timeSec = CameraPosAndTime.w;
    float dayFactor = LightDirAndDay.w;
    float rainClear = SunColorAndRain.w;
    float dimType = FogColorAndDim.w;
    float underwaterFlag = EffectFlags2.z;
    vec3 lightDir = normalize(LightDirAndDay.xyz);
    vec3 lightCol = SunColorAndRain.xyz;
    vec3 vanillaSkyLin = pow(max(FogColorAndDim.rgb, vec3(1e-5)), vec3(2.2));

    // Read raw original sRGB for clean master mix
    vec3 origSrgb = texture(Sampler0, uv).rgb;
    float depth = texture(Sampler1, uv).r;
    bool isSky = depth <= 0.000015;

    // 1. Optional subtle optical edge chromatic aberration (zero blur at center!)
    vec2 centered = uv - 0.5;
    float radial2 = dot(centered, centered);
    float caPx = TuneGrade1.w * radial2 * 4.0;
    vec3 srgb;
    if (caPx > 0.04) {
        vec2 caOff = centered * (caPx * texel * 6.0);
        srgb.r = texture(Sampler0, clamp(uv + caOff, vec2(0.001), vec2(0.999))).r;
        srgb.g = origSrgb.g;
        srgb.b = texture(Sampler0, clamp(uv - caOff, vec2(0.001), vec2(0.999))).b;
    } else {
        srgb = origSrgb;
    }

    // 2. Optional edge-limited micro-sharpening (CAS-lite) keeps voxel textures crisp with soft bloom
    if (EffectFlags2.y > 0.5 && !isSky && TuneGrade1.z > 0.01) {
        vec3 sL = texture(Sampler0, clamp(uv - vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).rgb;
        vec3 sR = texture(Sampler0, clamp(uv + vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).rgb;
        vec3 sD = texture(Sampler0, clamp(uv - vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).rgb;
        vec3 sU = texture(Sampler0, clamp(uv + vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).rgb;
        vec3 avgN = (sL + sR + sD + sU) * 0.25;
        vec3 minN = min(srgb, min(min(sL, sR), min(sD, sU)));
        vec3 maxN = max(srgb, max(max(sL, sR), max(sD, sU)));
        float edgeDelta = length(maxN - minN);
        float sharpGate = 1.0 - smoothstep(0.18, 0.65, edgeDelta);
        srgb = clamp(srgb + (srgb - avgN) * (TuneGrade1.z * 0.68 * sharpGate), minN, maxN);
    }

    // Work in physically meaningful linear HDR space
    vec3 col = pow(max(srgb, vec3(1e-5)), vec3(2.2));
    vec3 relPos = reconstructRelPos(uv, isSky ? 0.0005 : depth);
    float dist = isSky ? 1000.0 : length(relPos);
    vec3 rayDir = normalize(relPos);
    vec3 viewDir = -rayDir;
    float sunDot = max(dot(rayDir, lightDir), 0.0);
    float horizonFactor = pow(max(1.0 - clamp(abs(rayDir.y), 0.0, 1.0), 0.0001), 3.0);
    float jitter = ign(gl_FragCoord.xy);

    // Rich atmosphere horizon color (golden sunset / crisp sky day / deep indigo night / Nether / End)
    float isNight = 1.0 - dayFactor;
    float lowSun = 1.0 - smoothstep(0.04, 0.50, max(0.0, lightDir.y));
    vec3 dayHaze = mix(vec3(0.46, 0.64, 0.90), vec3(0.95, 0.62, 0.36), lowSun * TuneAtmosphere.w * 0.65);
    vec3 nightHaze = vec3(0.045, 0.072, 0.145);
    vec3 hazeCol = mix(nightHaze, dayHaze, dayFactor);
    hazeCol = mix(hazeCol, mix(vanillaSkyLin, hazeCol, 0.45), 0.55);
    if (dimType > 1.5) {
        hazeCol = vec3(0.14, 0.08, 0.24);
    } else if (dimType > 0.5) {
        hazeCol = vec3(0.28, 0.085, 0.042);
    }

    // ==================== SKY ENHANCEMENT ====================
    if (isSky && dimType < 0.5 && underwaterFlag < 0.5) {
        float up = clamp(rayDir.y, 0.0, 1.0);
        // Subtle Rayleigh zenith depth + crisp golden horizon wrap
        float skyRich = 0.08 + 0.18 * TuneAtmosphere.x;
        vec3 zenithTint = mix(vec3(0.025, 0.045, 0.115), vec3(0.16, 0.36, 0.80), dayFactor);
        col = mix(col, zenithTint * (0.55 + luminance(col) * 1.1), up * skyRich * rainClear * 0.42);
        // Mie solar aureole & soft horizon haze
        float mie = pow(max(sunDot, 0.0001), 7.5) * 0.34 + pow(max(sunDot, 0.0001), 42.0) * 0.55;
        float sunGlowVis = smoothstep(-0.14, 0.10, lightDir.y) * smoothstep(0.05, 0.65, rainClear);
        col += lightCol * mie * sunGlowVis * mix(0.26, 1.0, dayFactor) * (0.45 + TuneAtmosphere.w * 0.45);
        if (EffectFlags1.y > 0.5) {
            col = mix(col, hazeCol * mix(0.85, 1.15, dayFactor), horizonFactor * clamp(TuneAtmosphere.x * 0.34, 0.0, 0.45) * smoothstep(-0.08, 0.05, rayDir.y));
        }
    }

    // ==================== WORLD SURFACE LIGHTING, AO, CONTACT SHADOWS & WATER SSR ====================
    if (!isSky && underwaterFlag < 0.5) {
        vec3 normal = reconstructNormal(uv, depth, relPos, texel);
        float nDotL = dot(normal, lightDir);
        float packedDist = clamp(dist / 128.0, 0.0, 1.0);

        // Read bilateral half-res SSAO + contact shadows
        float aoVal = 1.0;
        float contactVal = 1.0;
        if (EffectFlags0.z > 0.5 || EffectFlags0.w > 0.5) {
            vec2 aoPair = sampleAO(uv, packedDist);
            if (EffectFlags0.z > 0.5) {
                aoVal = mix(1.0, aoPair.x, clamp(TuneRaysAO.z, 0.0, 1.0));
            }
            if (EffectFlags0.w > 0.5) {
                contactVal = mix(1.0, aoPair.y, clamp(TuneRaysAO.w, 0.0, 1.0));
            }
        }

        // Preserve bright emissive light sources (lanterns/torches/lava) from getting darkened by shadows!
        float maxS = max(origSrgb.r, max(origSrgb.g, origSrgb.b));
        float minS = min(origSrgb.r, min(origSrgb.g, origSrgb.b));
        float satS = (maxS - minS) / max(maxS, 0.001);
        float emissiveProtect = smoothstep(0.68, 0.94, maxS) * smoothstep(0.28, 0.62, satS);
        float origLum = luminance(col);

        if (dimType < 0.5) {
            // Physical-style warm sun vs cool sky hemisphere fill shading
            float sunStrength = smoothstep(-0.10, 0.22, lightDir.y) * smoothstep(0.08, 0.72, rainClear);
            float wrapDiff = clamp((nDotL + 0.34) / 1.34, 0.0, 1.0);
            float litFactor = smoothstep(0.08, 0.85, wrapDiff) * contactVal;

            // Sunlit warm highlight tint (strongest on bright sky-exposed faces!)
            float brightGate = smoothstep(0.05, 0.32, origLum);
            vec3 sunTint = mix(vec3(1.0), mix(vec3(1.0), lightCol * 1.18, TuneAtmosphere.w * 0.68), litFactor * sunStrength * brightGate);
            float directBoost = 1.0 + (litFactor - 0.35) * 0.22 * sunStrength * dayFactor * brightGate;

            // Cool sky-blue ambient tint inside shaded porches/overhangs/backfaces
            float skyShadeMask = (1.0 - litFactor) * (0.35 + 0.65 * (1.0 - clamp(normal.y * 0.5 + 0.5, 0.0, 1.0)));
            vec3 coolShade = mix(vec3(1.0), vec3(0.76, 0.86, 1.06), TuneColor.x * 0.52 * dayFactor * rainClear);
            vec3 shadedMul = mix(vec3(1.0), coolShade, clamp(skyShadeMask * 0.75 + (1.0 - aoVal) * 0.65, 0.0, 1.0));

            vec3 lightingMul = sunTint * directBoost * shadedMul;
            // Apply crevice AO & soft contact darkening while protecting glowing blocks
            float finalAO = mix(aoVal, 1.0, emissiveProtect * 0.85);
            float finalContact = mix(contactVal, 1.0, emissiveProtect * 0.85);
            lightingMul *= mix(0.68, 1.0, finalAO) * mix(0.78, 1.0, finalContact);
            col *= mix(vec3(1.0), lightingMul, 1.0 - emissiveProtect * 0.65);

            // Subtle grazing Fresnel sunlit rim sheen on block edges & sunlit grass
            float ndv = max(dot(normal, viewDir), 0.0);
            float fresnel = pow(max(1.0 - ndv, 0.0001), 4.0);
            float rimLight = fresnel * smoothstep(0.0, 0.65, sunDot * 0.5 + 0.5) * sunStrength * dayFactor * brightGate * 0.14;
            col += lightCol * rimLight * finalContact;

            // Foliage / grass subsurface scattering (warm emerald-gold backlit glow!)
            float greenDom = smoothstep(0.025, 0.13, origSrgb.g - max(origSrgb.r * 0.90, origSrgb.b * 1.05));
            float foliageMask = greenDom * smoothstep(0.10, 0.28, satS) * brightGate;
            float backSun = pow(max(dot(rayDir, lightDir), 0.0001), 3.0);
            col += vec3(0.68, 1.00, 0.30) * foliageMask * backSun * sunStrength * dayFactor * 0.22 * finalContact;

            // Subtle water ripples, Schlick Fresnel, SSR-lite & GGX sun specular sparkle!
            if (EffectFlags1.x > 0.5 && dist < 130.0) {
                float flatUp = smoothstep(0.84, 0.95, normal.y);
                float blueWater = smoothstep(0.05, 0.18, origSrgb.b - origSrgb.r * 1.12)
                        * smoothstep(-0.04, 0.08, origSrgb.b - origSrgb.g * 0.88)
                        * smoothstep(0.16, 0.38, satS)
                        * smoothstep(0.03, 0.10, luminance(origSrgb))
                        * (1.0 - smoothstep(0.70, 0.92, luminance(origSrgb)));
                float waterMask = flatUp * blueWater * (1.0 - smoothstep(90.0, 130.0, dist));
                if (waterMask > 0.02) {
                    vec2 worldXZ = relPos.xz + CameraPosAndTime.xz;
                    vec3 wNorm = evalWaterNormal(worldXZ, timeSec, dist);
                    vec3 reflDir = reflect(rayDir, wNorm);
                    float wNdv = max(dot(wNorm, viewDir), 0.0);
                    float wFres = 0.03 + 0.97 * pow(max(1.0 - wNdv, 0.0001), 4.5);

                    // Sky reflection fallback tinted with atmospheric horizon
                    vec3 skyRefl = mix(hazeCol, mix(vec3(0.04, 0.08, 0.18), vec3(0.28, 0.52, 0.92), dayFactor), clamp(reflDir.y, 0.0, 1.0));
                    vec3 reflCol = traceWaterSSR(relPos, reflDir, skyRefl, quality, jitter);

                    // Crisp dancing sun/moon GGX-like specular sparkle
                    vec3 hVec = lightDir + viewDir;
                    vec3 halfV = dot(hVec, hVec) > 1e-6 ? normalize(hVec) : vec3(0.0, 1.0, 0.0);
                    float specPow = mix(96.0, 220.0, clamp(rainClear, 0.0, 1.0));
                    float spec = pow(max(dot(wNorm, halfV), 0.0001), specPow) * smoothstep(-0.05, 0.15, lightDir.y) * rainClear;
                    float broadSpec = pow(max(dot(wNorm, halfV), 0.0001), 22.0) * 0.18 * sunStrength;

                    float wStr = clamp(TuneAtmosphere.z, 0.0, 1.5);
                    vec3 waterOut = mix(col * 0.90, reflCol, clamp(wFres * 0.62 * wStr, 0.0, 0.68));
                    waterOut += lightCol * (spec * 1.65 + broadSpec) * wStr * mix(0.35, 1.0, dayFactor);
                    col = mix(col, waterOut, waterMask);
                }
            }
        } else {
            // Nether / End clean crevice AO depth without daylight tinting
            float finalAO = mix(aoVal, 1.0, emissiveProtect * 0.85);
            col *= mix(0.62, 1.0, finalAO);
        }

        // ==================== ATMOSPHERIC DEPTH SCATTERING (AERIAL PERSPECTIVE) ====================
        if (EffectFlags1.y > 0.5 && TuneAtmosphere.x > 0.01) {
            float depthFar = max(EffectFlags2.w, 64.0);
            float heightRel = max(0.0, relPos.y + CameraPosAndTime.y - 62.0);
            float heightDensity = exp(-heightRel * 0.012 * clamp(TuneAtmosphere.y, 0.2, 1.5));
            float distNorm = clamp(dist / max(depthFar * 1.25, 128.0), 0.0, 1.0);
            float fogExp = 1.0 - exp(-distNorm * distNorm * (2.6 + TuneAtmosphere.x * 2.2) * (0.45 + 0.55 * heightDensity));
            fogExp *= smoothstep(10.0, 38.0, dist);

            if (dimType < 0.5) {
                float mieAmt = pow(max(sunDot, 0.0001), 5.5) * smoothstep(-0.10, 0.18, lightDir.y) * rainClear;
                vec3 scatterCol = mix(hazeCol, lightCol * 1.15, mieAmt * 0.55 * mix(0.28, 1.0, dayFactor));
                float maxFog = clamp(0.18 + TuneAtmosphere.x * 0.42, 0.0, 0.62);
                col = mix(col, scatterCol, clamp(fogExp * maxFog, 0.0, maxFog));
            } else {
                // Nether ember mist / End cosmic mist
                float maxFog = clamp(0.22 + TuneAtmosphere.x * 0.36, 0.0, 0.56);
                col = mix(col, hazeCol, clamp(fogExp * maxFog, 0.0, maxFog));
            }
        }
    } else if (underwaterFlag > 0.5 && underwaterFlag < 1.5) {
        // Clean subtle underwater sunlit blue-cyan clarity boost
        float caustFade = 1.0 - smoothstep(4.0, 36.0, dist);
        if (!isSky && caustFade > 0.01) {
            vec2 cUv = (relPos.xz + CameraPosAndTime.xz) * 0.65 + vec2(timeSec * 0.25, -timeSec * 0.18);
            float c1 = noise2(cUv);
            float c2 = noise2(cUv * 1.73 - vec2(timeSec * 0.32, timeSec * 0.21));
            float caust = pow(clamp(1.0 - abs(c1 - c2) * 2.2, 0.0001, 1.0), 4.0);
            col += vec3(0.24, 0.56, 0.72) * caust * caustFade * dayFactor * 0.28;
        }
    }

    // ==================== VOLUMETRIC SUN / MOON RAYS ====================
    if (EffectFlags0.x > 0.5 && TuneRaysAO.x > 0.005) {
        vec3 rays = sampleRays(uv, isSky ? 1.0 : 0.0, dist);
        col += rays * TuneRaysAO.x * 0.72;
    }

    // ==================== MULTI-SCALE HDR BLOOM (BLOCK GLOW + SUNLIGHT) ====================
    if (EffectFlags0.y > 0.5 && TuneBloom.z > 0.005) {
        vec3 bloom = texture(Sampler4, uv).rgb;
        col += bloom * TuneBloom.z * 0.42;
    }

    // ==================== SUBTLE LENS FLARE / ANAMORPHIC SUN STREAK ====================
    if (EffectFlags1.w > 0.5 && TuneGrade1.y > 0.005) {
        col += evalLensFlare(uv, SunScreenAndVis.xy, SunScreenAndVis.w, rainClear, dayFactor, lightCol, TuneGrade1.y);
    }

    // ==================== EXPOSURE, FILMIC TONE MAPPING & COLOR GRADING ====================
    float exposure = max(TuneGrade0.x, 0.1);
    if (EffectFlags1.z > 0.5) {
        // Compensate ACES Fitted mid-gray so daylight matches crisp balanced brightness
        col = acesFilm(col * (exposure * 1.28));
    } else {
        col = clamp(col * exposure, vec3(0.0), vec3(1.0));
    }

    // Contrast pivot around natural mid-gray in linear space
    float contrast = clamp(TuneGrade0.y, 0.75, 1.45);
    col = clamp((col - 0.18) * contrast + 0.18, vec3(0.0), vec3(1.0));

    // Warm-highlight / cool-shadow split toning (subtle, cinematic!)
    if (dimType < 0.5 && underwaterFlag < 0.5) {
        float l = luminance(col);
        float shMask = pow(max(1.0 - l, 0.0001), 2.2) * TuneColor.x * 0.10 * dayFactor;
        float hiMask = pow(max(l, 0.0001), 1.8) * TuneAtmosphere.w * 0.075 * dayFactor;
        col = mix(col, col * vec3(0.86, 0.94, 1.12), shMask);
        col = mix(col, col * vec3(1.10, 1.02, 0.88), hiMask);
    }

    // Smart vibrance (lifts muted grass/wood/sky while guarding saturated reds/skins)
    float luma = luminance(col);
    float maxCh = max(col.r, max(col.g, col.b));
    float minCh = min(col.r, min(col.g, col.b));
    float curSat = maxCh - minCh;
    float vibBoost = TuneGrade0.w * (1.0 - curSat);
    float totalSat = clamp(TuneGrade0.z + vibBoost * 0.45, 0.0, 2.0);
    col = clamp(mix(vec3(luma), col, totalSat), vec3(0.0), vec3(1.0));

    // Soft elliptical vignette (matching creamy photographic corners)
    if (EffectFlags2.x > 0.5 && TuneGrade1.x > 0.005) {
        vec2 vUv = centered * vec2(1.05, 1.02);
        float vDist = dot(vUv, vUv);
        float vig = 1.0 - smoothstep(0.18, 0.78, vDist) * clamp(TuneGrade1.x * 0.72, 0.0, 0.65);
        col *= vig;
    }

    // Convert back to sRGB + micro-dither to eliminate 8-bit sky/fog/vignette banding
    vec3 outSrgb = pow(max(col, vec3(1e-5)), vec3(1.0 / 2.2));
    float dither = (ign(gl_FragCoord.xy) - 0.5) / 255.0;
    outSrgb = clamp(outSrgb + dither, vec3(0.0), vec3(1.0));

    // Blend cleanly with original frame by master intensity (supports > 1.0 punch subtly)
    vec3 blended = mix(origSrgb, outSrgb, clamp(master, 0.0, 1.0));
    if (master > 1.0) {
        blended = clamp(blended + (outSrgb - origSrgb) * (master - 1.0) * 0.45, vec3(0.0), vec3(1.0));
    }

    fragColor = vec4(blended, 1.0);
}
