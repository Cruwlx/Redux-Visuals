#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform WeatherUniforms {
    mat4 InvViewProj;
    vec4 CameraPosAndTime;   // xyz = camPos, w = timeSec
    vec4 WeatherParams0;     // x = modeId, y = intensity, z = unused, w = windStrength
    vec4 WeatherParams1;     // xyz = sunDir, w = depthIsZeroToOne
    vec4 HeightmapOrigin;    // x = hmOriginX, y = hmOriginZ, z = hmBaseY, w = hmSize
    vec4 TrackParams;        // x = trackSpan, y = hasTracks, z = trackTexel, w = snowMeshActive
    vec4 WeatherColorB;      // x = rainLevel, y = thunderLevel, z = weatherDim, w = dayFactor
    vec4 WindAndRain;        // xy = windDirXZ, z = windAngle, w = hasHeightmap
    vec4 DepthParams;        // x = depthFar, y = 0, z = 0, w = starBrightness
    mat4 ViewProj;
};

layout(location = 0) in vec2 vUv;
layout(location = 1) in float vAlpha;
layout(location = 2) in vec4 vSeed;

layout(location = 0) out vec4 fragColor;

void main() {
    if (vAlpha <= 0.004) {
        discard;
    }

    vec2 p = vUv * 2.0 - 1.0; // [-1, 1]
    float d = length(p);
    if (d > 1.0) {
        discard;
    }

    float weatherDim = clamp(WeatherColorB.z, 0.50, 1.0);
    float dayFactor = clamp(WeatherColorB.w, 0.0, 1.0);

    float softDisc = smoothstep(1.0, 0.15, d);
    float alpha;
    if (vSeed.z > 0.45) {
        float a = atan(p.y, p.x);
        float arm = pow(abs(cos(a * 3.0)), 6.0);
        float crystal = smoothstep(0.88, 0.18, d - arm * 0.24) * (0.45 + 0.55 * arm);
        alpha = mix(softDisc * 0.55, crystal, 0.82);
    } else {
        alpha = softDisc * softDisc * 0.78;
    }
    if (alpha <= 0.01) {
        discard;
    }

    // Neutral gray snow color scaled by time-of-day and weather (no blue tint)
    vec3 snowCol = mix(vec3(0.46), vec3(0.97), dayFactor) * mix(0.55, 1.0, weatherDim);
    fragColor = vec4(snowCol, alpha * vAlpha * mix(0.68, 0.88, dayFactor));
}
