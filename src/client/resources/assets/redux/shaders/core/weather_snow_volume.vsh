#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

uniform sampler2D Sampler0; // 256x256 toroidal snow track field (R=depth, G=rim, B=pack)

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = lightningFlash, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 TrackParams;        // x = trackSpan, y = hasTracks, z = trackTexel, w = snowDepthScale
    vec4 WeatherColorB;      // rgb = zenith tint, a = puddleCoverage
    vec4 WindAndRain;        // xy = windDirXZ, z = rainAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = lightningDirX, z = lightningDirZ, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec3 Position; // Position relative to meshOrigin
layout(location = 1) in vec2 UV0;      // Exact XZ offset from meshOrigin.xz
layout(location = 2) in vec4 Color;    // r = edgeRound (0..1), g = coverage (0..1), b = isSkirt (0/1), a = baseShade/heightBias

layout(location = 0) out vec3 vWorldPos;
layout(location = 1) out float vEdgeRound;
layout(location = 2) out float vCoverage;
layout(location = 3) out float vSkirt;
layout(location = 4) out float vDistFade;
layout(location = 5) out vec3 vTrack;
layout(location = 6) out float vDune;
layout(location = 7) out vec3 vRelPos;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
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

float evalSnowDunes(vec2 worldXZ, vec2 windDir) {
    vec2 perp = vec2(-windDir.y, windDir.x);
    vec2 windCoord = vec2(dot(worldXZ, windDir), dot(worldXZ, perp));
    float n1 = noise2(worldXZ * 0.21 + vec2(5.7, -2.3));
    float n2 = noise2(FBM_ROT * worldXZ * 0.56 - vec2(3.1, 7.4));
    float sastrugi = smoothstep(0.08, 0.92, sin(windCoord.y * 1.45 + n1 * 4.1) * 0.5 + 0.5);
    return n1 * 0.48 + n2 * 0.30 + sastrugi * 0.22;
}

void main() {
    float intensity = clamp(WeatherParams0.y, 0.0, 1.0);
    vec3 camPos = CameraPosAndTime.xyz;
    vec3 relBase = Position + ModelOffset;
    vec3 worldBase = relBase + camPos;

    float horizDist = length(relBase.xz);
    float vertDist = abs(relBase.y);
    // Smoothly taper physical height down to block surface from 14.5->20.5 XZ or 34->46 Y so it hands off invisibly to weather_world.fsh
    float distFade = (1.0 - smoothstep(14.5, 20.5, horizDist)) * (1.0 - smoothstep(34.0, 46.0, vertDist));

    float edgeRound = Color.r; // 1.0 = full tall interior, 0.0 = skirt base tucked neatly onto block edge
    float coverage = Color.g;  // 1.0 = open sky, 0.45..0.85 = partial drift under overhangs/trees
    float isSkirt = Color.b;

    vec2 windDir = normalize(WindAndRain.xy + vec2(0.0001));
    float dune = evalSnowDunes(worldBase.xz, windDir);

    // Sample toroidal footprint field directly in the vertex shader so footprints physically CARVE the snow mesh!
    float trackSpan = max(TrackParams.x, 8.0);
    float hasTracks = TrackParams.y;
    float trackDistFade = hasTracks * (1.0 - smoothstep(14.5, 22.0, horizDist));
    vec3 track = vec3(0.0);
    if (trackDistFade > 0.005) {
        vec2 tUv = fract(worldBase.xz / trackSpan);
        track = texture(Sampler0, tUv).rgb * trackDistFade;
    }

    // Tall pillowy snow rising PHYSICALLY ABOVE the block top (0.20..0.46 blocks tall!)
    float baseTall = mix(0.20, 0.44, dune) * coverage * intensity * distFade;
    // Soft dome profile around exposed edges so snow caps look visibly thick & rounded!
    float domeShape = sqrt(clamp(edgeRound, 0.0, 1.0));
    float height = baseTall * domeShape;

    // Carve real 3D depression under boots + raise plump snow collar around every step!
    float deform = (track.g * 0.14 - track.r * 0.34) * domeShape * coverage * intensity * distFade;
    height = isSkirt > 0.90 ? -0.14 * distFade : max(0.008, height + deform);

    // Slightly pull top of skirt inward / bulge middle out for a plush rounded snow overhang silhouette
    vec3 displacedRel = relBase;
    displacedRel.y += height;

    vWorldPos = displacedRel + camPos;
    vRelPos = displacedRel;
    vEdgeRound = edgeRound;
    vCoverage = coverage;
    vSkirt = isSkirt;
    vDistFade = distFade;
    vTrack = track;
    vDune = dune;

    gl_Position = ProjMat * ModelViewMat * vec4(displacedRel, 1.0);
}
