#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = unused, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 WeatherColorA;      // track params
    vec4 WeatherColorB;      // x = rainLevel, y = thunderLevel, z = weatherDim, w = dayFactor
    vec4 WindAndRain;        // xy = windDirXZ, z = windAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = 0, z = 0, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec3 skyDir;
layout(location = 0) out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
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

const mat2 FBM_ROT = mat2(0.80, -0.60, 0.60, 0.80);

float fbm(vec2 p, int octaves) {
    float v = 0.0;
    float a = 0.52;
    for (int i = 0; i < octaves; i++) {
        v += a * noise2(p);
        p = FBM_ROT * p * 2.03 + vec2(17.1, 31.7);
        a *= 0.50;
    }
    return v;
}

float stars(vec3 rd) {
    vec3 p = rd * 180.0;
    vec3 id = floor(p);
    vec3 f = fract(p) - 0.5;
    float h = hash21(id.xy + id.z * 19.37);
    if (h < 0.992) {
        return 0.0;
    }
    float d = length(f);
    float twinkle = 0.72 + 0.28 * sin(CameraPosAndTime.w * (1.8 + h * 4.0) + h * 80.0);
    return smoothstep(0.32, 0.02, d) * twinkle;
}

vec3 evalWinterSky(vec3 rd, float timeSec, vec3 sunDir) {
    float up = max(rd.y, 0.0);
    float horizon = pow(max(1.0 - clamp(up, 0.0, 1.0), 0.0001), 3.4);
    float sunDot = max(dot(rd, sunDir), 0.0001);
    float rainLvl = clamp(WeatherColorB.x, 0.0, 1.0);
    float thunderLvl = clamp(WeatherColorB.y, 0.0, 1.0);
    float weatherDim = clamp(WeatherColorB.z, 0.50, 1.0);
    float dayFactor = clamp(WeatherColorB.w, 0.0, 1.0);
    float nightFactor = 1.0 - dayFactor;
    float sunClear = (1.0 - rainLvl * 0.80) * (1.0 - thunderLvl * 0.90);

    vec2 windDir = normalize(WindAndRain.xy + vec2(0.0001));
    float skyScale = 1.0 / (max(rd.y, 0.03) + 0.16);
    vec2 cloudUv = rd.xz * skyScale * 0.55;

    // WINTER: Neutral gray winter sky (no blue cast), darker at night & during rain/thunder
    vec3 zenithDay = vec3(0.56);
    vec3 horizDay = vec3(0.86);
    vec3 zenithNight = vec3(0.075);
    vec3 horizNight = vec3(0.165);
    vec3 overcastTint = mix(vec3(1.0), vec3(0.85), rainLvl * 0.65 + thunderLvl * 0.35);
    vec3 col = mix(mix(zenithNight, zenithDay, dayFactor), mix(horizNight, horizDay, dayFactor), pow(max(horizon, 0.0001), 0.85)) * weatherDim * overcastTint;

    // Subtle ice-halo / sun dog around pale sun (fades behind overcast clouds)
    float sunHalo = pow(sunDot, 16.0) * 0.25;
    float iDiff = (sunDot - 0.927) * 32.0;
    float iceRing = exp(-(iDiff * iDiff)) * 0.12;
    col += vec3(0.96) * (sunHalo + iceRing) * dayFactor * sunClear * smoothstep(0.0, 0.12, rd.y);

    if (nightFactor > 0.05 && rd.y > 0.02) {
        col += vec3(0.94) * stars(rd) * nightFactor * (1.0 - rainLvl * 0.85) * 0.55 * smoothstep(0.04, 0.25, rd.y);
    }

    // Soft diffused snow-laden stratus deck (neutral gray, thickens & darkens during rain/thunder)
    vec2 uv = cloudUv * 1.45 + windDir * timeSec * (0.036 + rainLvl * 0.025 + thunderLvl * 0.035);
    float n = fbm(uv, 5);
    float n2 = fbm(uv * 2.1 - windDir * timeSec * 0.02, 4);
    float cloud = smoothstep(0.28 - rainLvl * 0.16, 0.78, n * 0.7 + n2 * 0.3) * smoothstep(-0.02, 0.14, rd.y);
    vec3 cDark = mix(vec3(0.105), vec3(0.72), dayFactor) * weatherDim * overcastTint;
    vec3 cLight = mix(vec3(0.215), vec3(0.94), dayFactor) * weatherDim * overcastTint;
    vec3 cCol = mix(cDark, cLight, smoothstep(0.32, 0.78, n2) * 0.65 + 0.25);
    col = mix(col, cCol, cloud * min(0.95, 0.78 + rainLvl * 0.12 + thunderLvl * 0.05));

    if (rd.y < 0.0) {
        col = mix(col, mix(vec3(0.12), vec3(0.80), dayFactor) * weatherDim * overcastTint, smoothstep(0.0, -0.25, rd.y));
    }
    return col;
}

void main() {
    vec3 rd = normalize(skyDir);
    float intensity = clamp(WeatherParams0.y, 0.0, 1.0);
    float timeSec = CameraPosAndTime.w;
    vec3 sunDir = normalize(WeatherParams1.xyz);

    vec3 skyCol = evalWinterSky(rd, timeSec, sunDir);

    // Subtle horizon melt into active fog color for seamless world-to-sky transition
    float horizonMelt = pow(max(1.0 - clamp(abs(rd.y), 0.0, 1.0), 0.0001), 6.0);
    vec3 fogRgb = FogColor.rgb;
    skyCol = mix(skyCol, fogRgb, horizonMelt * FogColor.a * 0.38);

    fragColor = vec4(skyCol, intensity);
}
