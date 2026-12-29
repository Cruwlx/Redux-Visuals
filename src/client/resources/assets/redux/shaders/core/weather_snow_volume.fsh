#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // 256x256 toroidal snow track field (R=depth, G=rim, B=pack)

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = lightningFlash, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 TrackParams;        // x = trackSpan, y = hasTracks, z = trackTexel, w = snowDepthScale
    vec4 WeatherColorB;      // x = rainLevel, y = thunderLevel, z = weatherDim, w = dayFactor
    vec4 WindAndRain;        // xy = windDirXZ, z = rainAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = lightningDirX, z = lightningDirZ, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec3 vWorldPos;
layout(location = 1) in float vEdgeRound;
layout(location = 2) in float vCoverage;
layout(location = 3) in float vSkirt;
layout(location = 4) in float vDistFade;
layout(location = 5) in vec3 vTrack;
layout(location = 6) in float vDune;
layout(location = 7) in vec3 vRelPos;

layout(location = 0) out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
    return fract(p.x * p.y);
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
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

const mat2 FBM_ROT = mat2(0.80, -0.60, 0.60, 0.80);

float evalSnowDunes(vec2 worldXZ, vec2 windDir) {
    vec2 perp = vec2(-windDir.y, windDir.x);
    vec2 windCoord = vec2(dot(worldXZ, windDir), dot(worldXZ, perp));
    float n1 = noise2(worldXZ * 0.21 + vec2(5.7, -2.3));
    float n2 = noise2(FBM_ROT * worldXZ * 0.56 - vec2(3.1, 7.4));
    float sastrugi = smoothstep(0.08, 0.92, sin(windCoord.y * 1.45 + n1 * 4.1) * 0.5 + 0.5);
    return n1 * 0.48 + n2 * 0.30 + sastrugi * 0.22;
}

vec3 sampleTrack(vec2 worldXZ, float span, float fade) {
    return texture(Sampler0, fract(worldXZ / span)).rgb * fade;
}

void main() {
    float intensity = clamp(WeatherParams0.y, 0.0, 1.0);
    if (intensity <= 0.02 || vDistFade <= 0.01) {
        discard;
    }

    float timeSec = CameraPosAndTime.w;
    vec3 sunDir = normalize(WeatherParams1.xyz);
    float rainLvl = clamp(WeatherColorB.x, 0.0, 1.0);
    float thunderLvl = clamp(WeatherColorB.y, 0.0, 1.0);
    float weatherDim = clamp(WeatherColorB.z, 0.50, 1.0);
    float dayFactor = clamp(WeatherColorB.w, 0.0, 1.0);
    float overcast = clamp(max(rainLvl, thunderLvl), 0.0, 1.0);
    float sunClear = (1.0 - rainLvl * 0.72) * (1.0 - thunderLvl * 0.85);
    vec3 viewDir = normalize(-vRelPos);
    vec2 windDir = normalize(WindAndRain.xy + vec2(0.0001));

    // Geometric screen-space normal (captures true 3D rounded cap & plump overhanging skirt silhouette!)
    vec3 dpdx = dFdx(vWorldPos);
    vec3 dpdy = dFdy(vWorldPos);
    vec3 geoNormal = cross(dpdx, dpdy);
    float gnLen = length(geoNormal);
    geoNormal = gnLen > 1e-6 ? geoNormal / gnLen : vec3(0.0, 1.0, 0.0);
    if (dot(geoNormal, viewDir) < 0.0) {
        geoNormal = -geoNormal;
    }

    float trackSpan = max(TrackParams.x, 8.0);
    float hasTracks = TrackParams.y;
    float trackTexel = max(TrackParams.z, 1.0 / 512.0);
    float trackDist = length(vRelPos.xz);
    float trackDistFade = hasTracks * (1.0 - smoothstep(14.5, 22.0, trackDist));

    // High-res per-pixel footprint & dune normal refinement
    vec3 tC = (trackDistFade > 0.005 && vSkirt < 0.65)
            ? sampleTrack(vWorldPos.xz, trackSpan, trackDistFade)
            : vTrack;
    float trackDepth = clamp(tC.r, 0.0, 1.0);
    float trackRim = clamp(tC.g, 0.0, 1.0);
    float trackPack = clamp(tC.b, 0.0, 1.0);

    vec3 snowNormal = geoNormal;
    if (geoNormal.y > 0.25) {
        float eps = 0.14;
        float d0 = evalSnowDunes(vWorldPos.xz, windDir);
        float dx = evalSnowDunes(vWorldPos.xz + vec2(eps, 0.0), windDir);
        float dz = evalSnowDunes(vWorldPos.xz + vec2(0.0, eps), windDir);
        vec2 grad = vec2((dx - d0) / eps, (dz - d0) / eps) * 0.58;

        if (trackDistFade > 0.005 && vSkirt < 0.65) {
            float stepW = trackSpan * trackTexel;
            vec3 tL = sampleTrack(vWorldPos.xz - vec2(stepW, 0.0), trackSpan, trackDistFade);
            vec3 tR = sampleTrack(vWorldPos.xz + vec2(stepW, 0.0), trackSpan, trackDistFade);
            vec3 tD = sampleTrack(vWorldPos.xz - vec2(0.0, stepW), trackSpan, trackDistFade);
            vec3 tU = sampleTrack(vWorldPos.xz + vec2(0.0, stepW), trackSpan, trackDistFade);
            float hL = tL.g * 0.85 - tL.r * 1.55;
            float hR = tR.g * 0.85 - tR.r * 1.55;
            float hD = tD.g * 0.85 - tD.r * 1.55;
            float hU = tU.g * 0.85 - tU.r * 1.55;
            float inv2h = 0.5 / max(stepW, 0.05);
            grad += vec2((hR - hL) * inv2h, (hU - hD) * inv2h) * 0.95;
        }
        vec3 detailN = normalize(vec3(-grad.x, 1.0, -grad.y));
        snowNormal = normalize(mix(geoNormal, detailN, smoothstep(0.25, 0.78, geoNormal.y) * (1.0 - vSkirt * 0.55)));
    }

    // Soft velvety wrap-diffuse snow shading
    float wrapSun = clamp((dot(snowNormal, sunDir) + 0.50) / 1.50, 0.0, 1.0);
    float skyDome = 0.5 + 0.5 * snowNormal.y;
    // Slight shadow tint when snow sits under an overhang/tree (vCoverage < 0.95)
    float underShade = mix(0.76, 1.0, smoothstep(0.45, 0.98, vCoverage));

    float nightShade = mix(0.80, 1.0, dayFactor) * weatherDim;
    vec3 overcastTint = mix(vec3(1.0), vec3(0.88), rainLvl * 0.65 + thunderLvl * 0.35);
    vec3 shadowCol = mix(vec3(0.18), vec3(0.68), dayFactor);
    vec3 litCol = mix(vec3(0.36), vec3(0.990), dayFactor);
    float overcastMix = mix(0.30 * skyDome + 0.76 * wrapSun, 0.55 * skyDome + 0.45 * wrapSun, overcast);
    vec3 col = mix(shadowCol, litCol, clamp(overcastMix, 0.0, 1.0)) * overcastTint * underShade * nightShade;

    // Gentle crest lift on tall pillowy drifts + micro powder grain
    float micro = noise2(vWorldPos.xz * 12.0 + vWorldPos.y * 5.0);
    col *= mix(0.91, 1.06, smoothstep(0.20, 0.85, vDune)) * (0.96 + micro * 0.07);

    // Subtle neutral subsurface scattering glow through tall rounded snow mounds, skirts & footprint rims
    float sss = pow(max(dot(-viewDir, sunDir), 0.0001), 2.8) * dayFactor * sunClear * (0.35 + 0.65 * (1.0 - trackDepth));
    float edgeSSS = (1.0 - vEdgeRound) * 0.45 + trackRim * 0.55;
    col += vec3(0.22) * (sss * 0.32 + edgeSSS * 0.12 * dayFactor * sunClear);

    // Soft catch-light on pushed-up boot rim collars
    col += vec3(mix(0.05, 0.11, dayFactor)) * trackRim * weatherDim;

    // Pressed footprints: neutral gray AO + packed sheen
    float trackAO = 1.0 - trackDepth * 0.52;
    vec3 packedCol = mix(vec3(0.13), vec3(0.54), dayFactor) * overcastTint * underShade * nightShade;
    col = mix(col * trackAO, packedCol, clamp(trackDepth * 0.76 + trackPack * 0.26, 0.0, 0.76));

    // Crisp specular glint inside compressed boot hollows
    vec3 halfV = normalize(sunDir + viewDir);
    float packedSpec = pow(max(dot(snowNormal, halfV), 0.0001), 36.0) * trackPack * dayFactor * sunClear;
    col += vec3(0.96) * packedSpec * 0.62;

    // Soft AO shading tucked right at the bottom edge of outer rounded snow skirts
    if (vSkirt > 0.3) {
        col *= mix(0.76, 1.0, smoothstep(0.0, 0.62, vEdgeRound));
    }

    // Sparkling diamond-dust ice crystals on fresh undisturbed snow
    vec3 sparkCell = floor(vWorldPos * 16.0);
    float sHash = hash31(sparkCell);
    float sparkDir = pow(max(dot(normalize(snowNormal + (hash22(sparkCell.xz).x - 0.5) * 0.28), halfV), 0.0001), 44.0);
    float sparkle = step(0.952, sHash) * sparkDir * (0.45 + 0.55 * sin(timeSec * 3.8 + sHash * 120.0))
            * (1.0 - trackDepth * 0.88) * dayFactor * sunClear;
    col += vec3(0.98) * sparkle * 0.95;

    // Match neutral winter gray mist over distance (scales with both time-of-day and weather)
    vec3 winterMist = mix(vec3(0.14), vec3(0.84), dayFactor) * weatherDim * overcastTint;
    col = mix(col, winterMist, smoothstep(14.0, 60.0, trackDist) * (0.14 + rainLvl * 0.08 + thunderLvl * 0.06));

    fragColor = vec4(clamp(col, vec3(0.0), vec3(1.5)), 1.0);
}
