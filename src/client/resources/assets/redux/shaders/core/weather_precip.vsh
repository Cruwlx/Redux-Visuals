#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

uniform sampler2D Sampler0; // 96x96 heightmap

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = unused, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 TrackParams;        // x = trackSpan, y = hasTracks, z = trackTexel, w = snowMeshActive
    vec4 WeatherColorB;      // unused
    vec4 WindAndRain;        // xy = windDirXZ, z = windAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = 0, z = 0, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec3 Position;  // normalized [0..1]^3 seed position
layout(location = 1) in vec2 UV0;       // quad corner [0..1]^2
layout(location = 2) in vec4 Color;     // 4 random seeds [0..1]

layout(location = 0) out vec2 vUv;
layout(location = 1) out float vAlpha;
layout(location = 2) out vec4 vSeed;

void main() {
    float intensity = clamp(WeatherParams0.y, 0.0, 1.0);
    float timeSec = CameraPosAndTime.w;
    vec3 camPos = CameraPosAndTime.xyz;
    vec2 windDir = normalize(WindAndRain.xy + vec2(0.0001));

    vUv = UV0;
    vSeed = Color;

    if (intensity <= 0.002 || Color.w > 0.90) {
        vAlpha = 0.0;
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    vec3 camRight = vec3(ModelViewMat[0][0], ModelViewMat[1][0], ModelViewMat[2][0]);
    vec3 camUp = vec3(ModelViewMat[0][1], ModelViewMat[1][1], ModelViewMat[2][1]);
    vec2 corner = (UV0 - 0.5) * 2.0; // [-1, 1]

    // WINTER: volumetric wind-blown snowfall
    vec3 boxSize = vec3(44.0, 28.0, 44.0);
    vec3 vel = vec3(windDir.x * 2.2, -2.1 - Color.x * 1.85, windDir.y * 2.2);
    float swayAmp = 1.25;
    float s = 0.054 + Color.y * 0.090;

    vec3 drift = vel * timeSec;
    float phase = timeSec * (0.9 + Color.z * 0.9) + Color.x * 40.0 + Color.y * 23.0;
    drift.x += sin(phase) * swayAmp + cos(phase * 0.43 + Color.w * 11.0) * swayAmp * 0.45;
    drift.z += cos(phase * 0.87 + Color.y * 19.0) * swayAmp + sin(phase * 0.37) * swayAmp * 0.45;

    vec3 baseWorld = Position * boxSize + drift;
    vec3 relCenter = mod(baseWorld - camPos + boxSize * 0.5, boxSize) - boxSize * 0.5;
    vec3 worldCenter = relCenter + camPos;

    // Sub-block roof/slab/water/leaf occlusion
    float skyMask = 1.0;
    if (WindAndRain.w > 0.5) {
        vec2 hmUv = (worldCenter.xz - HeightmapOrigin.xy) / HeightmapOrigin.w;
        if (hmUv.x >= 0.01 && hmUv.x <= 0.99 && hmUv.y >= 0.01 && hmUv.y <= 0.99) {
            vec4 hm = texture(Sampler0, hmUv);
            float exactTopY = ((hm.r * 255.0 - 128.0) + HeightmapOrigin.z) - 1.0 + hm.a;
            skyMask = smoothstep(exactTopY - 0.12, exactTopY + 0.18, worldCenter.y);
        }
    }

    if (skyMask <= 0.01) {
        vAlpha = 0.0;
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    float dist = length(relCenter);
    float nearFade = smoothstep(0.9, 2.6, dist);
    float farFade = 1.0 - smoothstep(boxSize.x * 0.30, boxSize.x * 0.50, dist);
    float vertFade = 1.0 - smoothstep(boxSize.y * 0.36, boxSize.y * 0.50, abs(relCenter.y));

    vAlpha = intensity * skyMask * nearFade * farFade * vertFade;
    if (vAlpha <= 0.004) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }

    float spin = 0.95 * timeSec * (Color.z - 0.5) * 2.0 + Color.x * 6.28318;
    float cs = cos(spin);
    float sn = sin(spin);
    vec2 rotC = vec2(corner.x * cs - corner.y * sn, corner.x * sn + corner.y * cs);
    vec3 offset = camRight * (rotC.x * s) + camUp * (rotC.y * s);

    vec3 viewPos = (ModelViewMat * vec4(relCenter + offset, 1.0)).xyz;
    gl_Position = ProjMat * vec4(viewPos, 1.0);
}
