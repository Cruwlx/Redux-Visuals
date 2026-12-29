#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Scene color copy
uniform sampler2D Sampler1; // Scene depth (Reverse-Z)
uniform sampler2D Sampler2; // 96x96 heightmap (R=motionBlockingY, G=noLeavesY, B=class)
uniform sampler2D Sampler3; // 256x256 toroidal snow track field (R=depth, G=rim, B=pack)

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = unused, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 WeatherColorA;      // x = trackSpan, y = hasTracks, z = trackTexel, w = snowMeshActive
    vec4 WeatherColorB;      // x = rainLevel, y = thunderLevel, z = weatherDim, w = dayFactor
    vec4 WindAndRain;        // xy = windDirXZ, z = windAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = 0, z = 0, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
    return fract(p.x * p.y);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    return mix(
        mix(mix(n000, n100, u.x), mix(n010, n110, u.x), u.y),
        mix(mix(n001, n101, u.x), mix(n011, n111, u.x), u.y),
        u.z
    );
}

const mat2 FBM_ROT = mat2(0.80, -0.60, 0.60, 0.80);

float fbm2(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise2(p);
        p = FBM_ROT * p * 2.07 + vec2(11.3, 27.9);
        a *= 0.5;
    }
    return v;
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

vec3 reconstructNormal(vec2 uv, float dC, vec3 pC, vec2 texel) {
    float dL = texture(Sampler1, clamp(uv - vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).r;
    float dR = texture(Sampler1, clamp(uv + vec2(texel.x, 0.0), vec2(0.001), vec2(0.999))).r;
    float dD = texture(Sampler1, clamp(uv - vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).r;
    float dU = texture(Sampler1, clamp(uv + vec2(0.0, texel.y), vec2(0.001), vec2(0.999))).r;

    vec3 pL = reconstructRelPos(uv - vec2(texel.x, 0.0), dL);
    vec3 pR = reconstructRelPos(uv + vec2(texel.x, 0.0), dR);
    vec3 pD = reconstructRelPos(uv - vec2(0.0, texel.y), dD);
    vec3 pU = reconstructRelPos(uv + vec2(0.0, texel.y), dU);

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

float luminance(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float evalSnowDunes(vec2 worldXZ, vec2 windDir) {
    vec2 perp = vec2(-windDir.y, windDir.x);
    vec2 windCoord = vec2(dot(worldXZ, windDir), dot(worldXZ, perp));
    float largeDrift = fbm2(worldXZ * 0.22 + vec2(5.7, -2.3));
    float billow = fbm2(worldXZ * 0.62 - vec2(3.4, 8.1));
    float sastrugi = sin(windCoord.y * 1.55 + largeDrift * 4.2) * 0.5 + 0.5;
    sastrugi = smoothstep(0.08, 0.92, sastrugi);
    float fineGrain = noise2(worldXZ * 8.2);
    return largeDrift * 0.44 + billow * 0.28 + sastrugi * 0.18 + fineGrain * 0.10;
}

vec3 sampleSnowTrack(vec2 worldXZ, float trackSpan, float trackDistFade) {
    vec2 uv = fract(worldXZ / trackSpan);
    return texture(Sampler3, uv).rgb * trackDistFade;
}

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    vec3 sceneCol = texture(Sampler0, uv).rgb;
    float depth = texture(Sampler1, uv).r;

    float modeId = WeatherParams0.x;
    float intensity = clamp(WeatherParams0.y, 0.0, 1.0);
    float timeSec = CameraPosAndTime.w;
    vec3 sunDir = normalize(WeatherParams1.xyz);
    vec3 camPos = CameraPosAndTime.xyz;
    float rainLvl = clamp(WeatherColorB.x, 0.0, 1.0);
    float thunderLvl = clamp(WeatherColorB.y, 0.0, 1.0);
    float weatherDim = clamp(WeatherColorB.z, 0.50, 1.0);
    float dayFactor = clamp(WeatherColorB.w, 0.0, 1.0);
    float overcast = clamp(max(rainLvl, thunderLvl), 0.0, 1.0);
    float sunClear = (1.0 - rainLvl * 0.72) * (1.0 - thunderLvl * 0.85);

    if (modeId < 0.5 || intensity <= 0.002 || depth <= 0.000015) {
        fragColor = vec4(sceneCol, 1.0);
        return;
    }

    vec2 texel = 1.0 / max(vec2(textureSize(Sampler1, 0)), vec2(1.0));
    vec3 relPos = reconstructRelPos(uv, depth);
    float dist = length(relPos);
    vec3 viewDir = normalize(-relPos);
    vec3 worldPos = relPos + camPos;
    vec3 normal = reconstructNormal(uv, depth, relPos, texel);

    float distFade = 1.0 - smoothstep(80.0, 195.0, dist);
    float nearFade = smoothstep(0.35, 1.25, dist);

    float upMask = smoothstep(0.56, 0.84, normal.y);
    float flatUpMask = smoothstep(0.80, 0.94, normal.y);
    float sideMask = 1.0 - smoothstep(0.35, 0.72, abs(normal.y));

    // Sample 96x96 heightmap for sky exposure, tree canopies, and ground types
    float underCanopy = 0.0;
    float hmWaterHint = 0.0;
    float hmTopY = worldPos.y;
    float hmBlendVal = 0.0;
    if (WindAndRain.w > 0.5) {
        vec2 hmSize = vec2(HeightmapOrigin.w);
        vec2 hmUv = (worldPos.xz - HeightmapOrigin.xy) / hmSize;
        if (hmUv.x >= 0.02 && hmUv.x <= 0.98 && hmUv.y >= 0.02 && hmUv.y <= 0.98) {
            float edgeFade = min(min(hmUv.x, 1.0 - hmUv.x), min(hmUv.y, 1.0 - hmUv.y));
            float hmBlend = smoothstep(0.02, 0.14, edgeFade);
            hmBlendVal = hmBlend;
            vec4 hm = texture(Sampler2, hmUv);
            float topY = (hm.r * 255.0 - 128.0) + HeightmapOrigin.z;
            float solidY = (hm.g * 255.0 - 128.0) + HeightmapOrigin.z;
            float cls = hm.b;
            hmTopY = topY;

            float hasCanopy = smoothstep(0.6, 1.8, topY - solidY);
            float isUnderTree = hasCanopy * (1.0 - smoothstep(solidY + 0.25, solidY + 1.15, worldPos.y));
            underCanopy = isUnderTree * hmBlend;
            hmWaterHint = smoothstep(0.88, 0.96, cls) * hmBlend;
        }
    }

    float lum = luminance(sceneCol);
    float maxC = max(sceneCol.r, max(sceneCol.g, sceneCol.b));
    float minC = min(sceneCol.r, min(sceneCol.g, sceneCol.b));
    float sat = (maxC - minC) / max(maxC, 0.001);

    float greenDom = smoothstep(0.015, 0.125, sceneCol.g - max(sceneCol.r * 0.90, sceneCol.b * 1.04));
    float warmGreen = smoothstep(0.015, 0.11, (sceneCol.g * 0.85 + sceneCol.r * 0.35) - sceneCol.b * 1.15)
            * smoothstep(0.0, 0.06, sceneCol.g - sceneCol.r * 0.72);
    float foliageMask = clamp(max(greenDom, warmGreen * 0.75) * smoothstep(0.08, 0.26, sat) * smoothstep(0.02, 0.10, lum), 0.0, 1.0);

    float blueDom = smoothstep(0.04, 0.18, sceneCol.b - max(sceneCol.r * 1.18, sceneCol.g * 0.94))
            * smoothstep(0.10, 0.32, sat);
    float waterMask = clamp(max(blueDom * flatUpMask, hmWaterHint * flatUpMask * smoothstep(0.0, 0.15, sceneCol.b - sceneCol.r * 0.75)), 0.0, 1.0);

    vec3 outCol = sceneCol;

    // ==================== WINTER (DEEP PILLOWY ROUNDED SNOW, OVERHANG DRIFT, FOOTPRINTS & NIGHT DARKENING) ====================
    vec2 windDir = normalize(WindAndRain.xy + vec2(0.0001));
    float trackSpan = max(WeatherColorA.x, 8.0);
    float hasTracks = WeatherColorA.y;
    float trackTexel = max(WeatherColorA.z, 1.0 / 512.0);
    float trackDist = length(worldPos.xz - camPos.xz);
    float trackDistFade = hasTracks * (1.0 - smoothstep(14.5, 22.0, trackDist));

    // --- A. PARTIAL WIND-BLOWN SNOW UNDER BLOCKS / OVERHANGS / TREES ---
    float belowRoof = max(0.0, hmTopY - worldPos.y);
    float blownPatch = fbm2(worldPos.xz * 0.44 + windDir * 1.15);
    float blownDetail = noise2(worldPos.xz * 2.1 - windDir * 0.75);
    float partialDrift = smoothstep(0.26, 0.76, blownPatch * 0.74 + blownDetail * 0.26);
    float openCover = 1.0 - smoothstep(0.45, 1.65, belowRoof);
    float underBlockFade = 1.0 - smoothstep(2.2, 8.5, belowRoof);
    float underBlockCover = underBlockFade * mix(0.22, 0.78, partialDrift);
    float rawWinterExposure = max(openCover, max(underBlockCover, underCanopy * (0.44 + 0.42 * partialDrift)));
    float winterExposure = mix(1.0, rawWinterExposure, hmBlendVal);

    // --- B. BASE HEIGHT, DRIFT THICKNESS & ROUNDED EDGE / OVERHANG DETECTION ---
    float drift = fbm2(worldPos.xz * 0.22 + vec2(5.7, -2.3));
    float billowNoise = fbm2(worldPos.xz * 0.85 - vec2(2.1, 4.9));
    float microSnow = noise3(worldPos * 9.5);
    float edgeBreak = fbm2(worldPos.xz * 2.3 + worldPos.y * 0.9);

    float edgeRadPx = clamp(28.0 / max(dist, 2.0), 1.5, 6.5);
    vec2 eStepX = vec2(texel.x * edgeRadPx, 0.0);
    vec2 eStepY = vec2(0.0, texel.y * edgeRadPx);
    float dEL = texture(Sampler1, clamp(uv - eStepX, vec2(0.001), vec2(0.999))).r;
    float dER = texture(Sampler1, clamp(uv + eStepX, vec2(0.001), vec2(0.999))).r;
    float dED = texture(Sampler1, clamp(uv - eStepY, vec2(0.001), vec2(0.999))).r;
    float dEU = texture(Sampler1, clamp(uv + eStepY, vec2(0.001), vec2(0.999))).r;

    float topEdgeLip = 0.0;
    vec3 lipCurveXZ = vec3(0.0);
    if (upMask > 0.35 && dist < 52.0) {
        vec3 pEL = reconstructRelPos(clamp(uv - eStepX, vec2(0.001), vec2(0.999)), dEL);
        vec3 pER = reconstructRelPos(clamp(uv + eStepX, vec2(0.001), vec2(0.999)), dER);
        vec3 pED = reconstructRelPos(clamp(uv - eStepY, vec2(0.001), vec2(0.999)), dED);
        vec3 pEU = reconstructRelPos(clamp(uv + eStepY, vec2(0.001), vec2(0.999)), dEU);

        float dropL = (dEL <= 0.000015 || pEL.y < relPos.y - 0.22 || length(pEL) > dist + 0.55) ? 1.0 : 0.0;
        float dropR = (dER <= 0.000015 || pER.y < relPos.y - 0.22 || length(pER) > dist + 0.55) ? 1.0 : 0.0;
        float dropD = (dED <= 0.000015 || pED.y < relPos.y - 0.22 || length(pED) > dist + 0.55) ? 1.0 : 0.0;
        float dropU = (dEU <= 0.000015 || pEU.y < relPos.y - 0.22 || length(pEU) > dist + 0.55) ? 1.0 : 0.0;

        topEdgeLip = clamp((dropL + dropR + dropD + dropU) * 0.5, 0.0, 1.0);
        vec3 dirL = dropL * normalize(vec3(pEL.x - relPos.x, 0.0, pEL.z - relPos.z) + vec3(0.0001, 0.0, 0.0));
        vec3 dirR = dropR * normalize(vec3(pER.x - relPos.x, 0.0, pER.z - relPos.z) + vec3(0.0001, 0.0, 0.0));
        vec3 dirD = dropD * normalize(vec3(pED.x - relPos.x, 0.0, pED.z - relPos.z) + vec3(0.0001, 0.0, 0.0));
        vec3 dirU = dropU * normalize(vec3(pEU.x - relPos.x, 0.0, pEU.z - relPos.z) + vec3(0.0001, 0.0, 0.0));
        lipCurveXZ = dirL + dirR + dirD + dirU;
    }

    vec2 localXZ = fract(worldPos.xz);
    float blockEdgeDist = min(min(localXZ.x, 1.0 - localXZ.x), min(localXZ.y, 1.0 - localXZ.y));
    float softPillowMask = smoothstep(0.0, 0.28, blockEdgeDist);

    float snowSlope = smoothstep(0.36, 0.72, normal.y + (edgeBreak - 0.5) * 0.22);
    float snowThickness = snowSlope * winterExposure * (1.0 - waterMask * 0.88);
    snowThickness *= smoothstep(0.04, 0.42, drift + 0.48) * distFade * nearFade;

    // --- C. THICK ROUNDED DRAPING SNOW CAP ON VERTICAL BLOCK SIDES ---
    float sideDrapeMask = 0.0;
    float sideDrapeLipAO = 0.0;
    float sideDrapeCurve = 0.0;
    if (sideMask > 0.22 && winterExposure > 0.14 && dist < 54.0) {
        float yInBlock = fract(worldPos.y + 0.004);
        float upCheckPx = clamp(24.0 / max(dist, 2.0), 2.0, 14.0);
        vec2 uvA1 = clamp(uv + vec2(0.0, texel.y * upCheckPx * 0.55), vec2(0.001), vec2(0.999));
        vec2 uvA2 = clamp(uv + vec2(0.0, texel.y * upCheckPx * 1.15), vec2(0.001), vec2(0.999));
        float dAbove1 = texture(Sampler1, uvA1).r;
        float dAbove2 = texture(Sampler1, uvA2).r;
        vec3 pAb1 = reconstructRelPos(uvA1, dAbove1);
        vec3 pAb2 = reconstructRelPos(uvA2, dAbove2);
        float aboveIsOpen = (dAbove1 <= 0.000015 || dAbove2 <= 0.000015
                || length(pAb1) > dist + 0.25 || length(pAb2) > dist + 0.35
                || pAb1.y > relPos.y + 0.12) ? 1.0 : 0.0;
        float nearVoxelTop = smoothstep(0.42, 0.96, yInBlock);
        float topCapHint = max(aboveIsOpen, smoothstep(hmTopY - 1.25, hmTopY - 0.15, worldPos.y) * hmBlendVal);

        float scallop = fbm2(worldPos.xz * 2.55 + vec2(1.7, -3.2));
        float drapeHeight = 0.22 + 0.26 * scallop;
        float yFromTop = 1.0 - yInBlock;
        float drapeRaw = 1.0 - smoothstep(drapeHeight * 0.62, drapeHeight, yFromTop);
        sideDrapeMask = drapeRaw * nearVoxelTop * topCapHint * sideMask * smoothstep(0.18, 0.72, winterExposure) * (1.0 - waterMask) * distFade * nearFade;
        sideDrapeCurve = clamp(1.0 - yFromTop / max(drapeHeight, 0.05), 0.0, 1.0);
        float underBand = smoothstep(drapeHeight * 0.85, drapeHeight + 0.02, yFromTop)
                * (1.0 - smoothstep(drapeHeight + 0.03, drapeHeight + 0.18, yFromTop));
        sideDrapeLipAO = underBand * topCapHint * sideMask * smoothstep(0.22, 0.75, winterExposure) * distFade * nearFade;
    }

    // --- D. 4-STEP PARALLAX HEIGHT RELIEF (TALL MOUNDS + DEEP FOOTPRINTS) ---
    vec2 snowXZ = worldPos.xz;
    vec3 trackC = vec3(0.0);
    float duneC = evalSnowDunes(snowXZ, windDir);
    if (snowThickness > 0.04 && upMask > 0.2) {
        vec2 viewSlope = viewDir.xz / max(abs(viewDir.y), 0.40);
        for (int ps = 0; ps < 4; ps++) {
            vec3 ts = (trackDistFade > 0.005) ? sampleSnowTrack(snowXZ, trackSpan, trackDistFade) : vec3(0.0);
            float ds = evalSnowDunes(snowXZ, windDir);
            float virtH = (ds * 0.22 + ts.g * 0.22 - ts.r * 0.42) * snowThickness;
            snowXZ = worldPos.xz + viewSlope * virtH * 0.65;
        }
        duneC = evalSnowDunes(snowXZ, windDir);
        if (trackDistFade > 0.005) {
            trackC = sampleSnowTrack(snowXZ, trackSpan, trackDistFade);
        }
    }

    float trackDepth = clamp(trackC.r, 0.0, 1.0);
    float trackRim = clamp(trackC.g, 0.0, 1.0);
    float trackPack = clamp(trackC.b, 0.0, 1.0);

    // --- E. TRUE ROUNDED 3D SNOW NORMALS (PILLOW DUNES + BLOCK EDGES + FOOTPRINTS + DRAPE) ---
    vec3 snowNormal = normal;
    if (snowThickness > 0.04 && upMask > 0.2) {
        float epsDune = 0.14;
        float dX = evalSnowDunes(snowXZ + vec2(epsDune, 0.0), windDir);
        float dZ = evalSnowDunes(snowXZ + vec2(0.0, epsDune), windDir);
        vec2 grad = vec2((dX - duneC) / epsDune, (dZ - duneC) / epsDune) * 0.72;

        float bevelEdge = (1.0 - softPillowMask) * topEdgeLip;
        if (bevelEdge > 0.01) {
            vec2 toCenter = localXZ - 0.5;
            grad -= toCenter * bevelEdge * 1.15;
        }

        if (trackDistFade > 0.005) {
            float stepWorld = trackSpan * trackTexel;
            vec3 tL = sampleSnowTrack(snowXZ - vec2(stepWorld, 0.0), trackSpan, trackDistFade);
            vec3 tR = sampleSnowTrack(snowXZ + vec2(stepWorld, 0.0), trackSpan, trackDistFade);
            vec3 tD = sampleSnowTrack(snowXZ - vec2(0.0, stepWorld), trackSpan, trackDistFade);
            vec3 tU = sampleSnowTrack(snowXZ + vec2(0.0, stepWorld), trackSpan, trackDistFade);

            float hL = tL.g * 0.78 - tL.r * 1.48;
            float hR = tR.g * 0.78 - tR.r * 1.48;
            float hD = tD.g * 0.78 - tD.r * 1.48;
            float hU = tU.g * 0.78 - tU.r * 1.48;
            float inv2h = 0.5 / max(stepWorld, 0.05);
            grad += vec2((hR - hL) * inv2h, (hU - hD) * inv2h) * 0.92;
        }

        snowNormal = normalize(vec3(-grad.x, 1.0, -grad.y));
        if (topEdgeLip > 0.01) {
            float ll = length(lipCurveXZ);
            if (ll > 0.001) {
                snowNormal = normalize(mix(snowNormal, normalize(vec3(0.0, 0.72, 0.0) + (lipCurveXZ / ll) * 0.68), topEdgeLip * 0.62));
            }
        }
    }

    vec3 drapeNormal = normal;
    if (sideDrapeMask > 0.01) {
        float curlY = mix(-0.48, 0.88, smoothstep(0.0, 0.95, sideDrapeCurve));
        drapeNormal = normalize(vec3(normal.x * 0.68, curlY, normal.z * 0.68));
    }

    float snowMixTotal = clamp(max(snowThickness, sideDrapeMask), 0.0, 0.96);
    vec3 effNormal = normalize(mix(snowNormal, drapeNormal, clamp(sideDrapeMask / max(snowMixTotal, 0.001), 0.0, 1.0)));

    // --- F. PLUSH POWDERY SHADING (NEUTRAL SNOW GRAY, TIME-OF-DAY + LIVE WEATHER BRIGHTNESS) ---
    float rawSun = dot(effNormal, sunDir);
    float wrapSun = clamp((rawSun + 0.48) / 1.48, 0.0, 1.0);
    float skyDome = 0.5 + 0.5 * effNormal.y;
    vec3 snowShadowCol = mix(vec3(0.18), vec3(0.68), dayFactor);
    vec3 snowLitCol = mix(vec3(0.36), vec3(0.985), dayFactor);
    // Overcast rain/storm flattens direct sunlight contrast and keeps snow neutral gray
    float overcastMix = mix(0.28 * skyDome + 0.78 * wrapSun, 0.55 * skyDome + 0.45 * wrapSun, overcast);
    vec3 snowAlbedo = mix(snowShadowCol, snowLitCol, clamp(overcastMix, 0.0, 1.0));
    vec3 overcastTint = mix(vec3(1.0), vec3(0.88), rainLvl * 0.65 + thunderLvl * 0.35);
    snowAlbedo *= overcastTint;

    float crestLift = mix(0.90, 1.07, smoothstep(0.22, 0.82, duneC + billowNoise * 0.16));
    snowAlbedo *= crestLift;

    float sss = pow(max(dot(-viewDir, sunDir), 0.0001), 2.8) * dayFactor * sunClear * (0.4 + 0.6 * (1.0 - trackDepth));
    float rimSSS = (topEdgeLip * 0.55 + sideDrapeCurve * sideDrapeMask * 0.65 + trackRim * 0.45);
    snowAlbedo += vec3(0.22) * (sss * 0.36 + rimSSS * 0.14 * dayFactor * sunClear);

    // Matches weather_snow_volume.fsh nightShade * weatherDim while warming up around torches/lanterns
    float baseFloor = mix(0.76, 0.60, dayFactor) * weatherDim;
    float lumGain = mix(1.25, 0.96, dayFactor) * mix(1.0, 0.72, overcast);
    float snowShade = clamp(baseFloor + lum * lumGain, mix(0.38, 0.24, dayFactor) * weatherDim, mix(1.18, 0.94, overcast * 0.45));
    // Preserve bright torchlight/lantern glow even during dark storms/nights (without lifting dull daylight blocks)
    float torchLift = smoothstep(0.50, 0.88, lum) * (1.0 - dayFactor * (1.0 - overcast)) * 0.45;
    snowShade = clamp(snowShade + torchLift, 0.24, 1.24);
    snowAlbedo *= (snowShade + (microSnow - 0.5) * 0.055 * weatherDim);
    snowAlbedo += vec3(mix(0.05, 0.11, dayFactor)) * trackRim * weatherDim;

    float trackAO = 1.0 - trackDepth * 0.52;
    vec3 packedCol = mix(vec3(0.13), vec3(0.52), dayFactor) * overcastTint * snowShade;
    snowAlbedo = mix(snowAlbedo * trackAO, packedCol, clamp(trackDepth * 0.80 + trackPack * 0.24, 0.0, 0.78));

    vec3 halfV = normalize(sunDir + viewDir);
    float packedSpec = pow(max(dot(effNormal, halfV), 0.0001), 34.0) * trackPack * dayFactor * sunClear;
    snowAlbedo += vec3(0.95) * packedSpec * 0.58;

    float drapeAO = 1.0 - (1.0 - smoothstep(0.0, 0.35, sideDrapeCurve)) * sideDrapeMask * 0.28;
    snowAlbedo *= drapeAO;

    vec3 sparkCell = floor(vec3(snowXZ, worldPos.y) * 18.0);
    float sHash = hash31(sparkCell);
    float sparkDir = pow(max(dot(normalize(effNormal + (hash22(sparkCell.xz).x - 0.5) * 0.30), halfV), 0.0001), 44.0);
    float sparkle = step(0.955, sHash) * sparkDir * (0.45 + 0.55 * sin(timeSec * 3.8 + sHash * 120.0))
            * (1.0 - trackDepth * 0.88) * dayFactor * sunClear;
    snowAlbedo += vec3(0.98) * sparkle * 0.98;

    float peekGround = smoothstep(0.56, 0.95, trackDepth) * 0.58;
    vec3 snowComposite = mix(snowAlbedo, sceneCol * 0.54 * mix(1.0, weatherDim, 0.55), peekGround);

    // Gently dim exposed non-snow world surfaces during overcast rain/thunder so snow matches surroundings
    outCol *= mix(1.0, weatherDim, 0.52);

    // Smoothly yield ONLY where the real 3D elevated snow mesh actually rendered
    float hasSnowMesh = WeatherColorA.w;
    float meshVertFade = 1.0 - smoothstep(34.0, 46.0, abs(worldPos.y - camPos.y));
    float meshHorizFade = 1.0 - smoothstep(14.0, 20.2, trackDist);
    float farSnowBlend = 1.0 - (hasSnowMesh * meshHorizFade * meshVertFade);
    outCol *= (1.0 - sideDrapeLipAO * farSnowBlend * 0.26);
    outCol = mix(outCol, snowComposite, clamp(snowMixTotal * farSnowBlend * (0.96 - peekGround * 0.22), 0.0, 0.96));

    // Frost & snow-dusting on tree leaves & vertical foliage sides (neutral gray-white frost)
    float frostAmt = clamp(foliageMask * (0.58 + 0.42 * smoothstep(0.32, 0.72, edgeBreak)) * (0.42 + 0.58 * winterExposure), 0.0, 1.0) * distFade;
    float fLum = luminance(outCol);
    vec3 frostedLeaf = mix(vec3(fLum) * 0.88, snowLitCol * overcastTint * mix(0.76, 1.0, dayFactor) * weatherDim, 0.42 + 0.32 * upMask);
    outCol = mix(outCol, frostedLeaf, frostAmt * 0.72);

    // Semi-frozen frosty ice glaze on water surfaces (neutral pale frost gray)
    if (waterMask > 0.05) {
        float iceNoise = fbm2(worldPos.xz * 0.75);
        float frostEdge = smoothstep(0.30, 0.76, iceNoise);
        vec3 iceCol = mix(vec3(0.48), vec3(0.86), frostEdge * 0.65) * mix(0.30, 1.0, dayFactor) * weatherDim;
        float fresnel = 0.04 + 0.96 * pow(max(1.0 - max(dot(normal, viewDir), 0.0), 0.0001), 5.0);
        iceCol += vec3(0.90) * fresnel * 0.35 * dayFactor * weatherDim;
        outCol = mix(outCol, iceCol, waterMask * 0.66 * distFade);
    }

    // Neutral winter grading & gray mist (no blue shift, scales with both time-of-day and weather)
    outCol *= mix(vec3(0.92), vec3(0.97), dayFactor);
    vec3 winterMist = mix(vec3(0.14), vec3(0.84), dayFactor) * weatherDim * overcastTint;
    float mistAmt = smoothstep(14.0 - rainLvl * 4.0, 105.0 - rainLvl * 24.0 - thunderLvl * 16.0, dist) * (0.36 + rainLvl * 0.14 + thunderLvl * 0.10);
    outCol = mix(outCol, winterMist, clamp(mistAmt, 0.0, 0.62));

    outCol = clamp(outCol, vec3(0.0), vec3(1.8));
    fragColor = vec4(mix(sceneCol, outCol, intensity), 1.0);
}
