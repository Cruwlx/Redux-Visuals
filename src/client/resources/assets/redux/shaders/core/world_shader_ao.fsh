#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0; // Scene depth (Reverse-Z)

layout(std140) uniform WorldShaderUniforms {
    mat4 InvViewProj;
    mat4 ViewProj;
    vec4 CameraPosAndTime;
    vec4 LightDirAndDay;
    vec4 SunScreenAndVis;
    vec4 SunColorAndRain;
    vec4 FogColorAndDim;
    vec4 ResolutionAndQuality;
    vec4 EffectFlags0;       // x = sunRays, y = bloom, z = ssao, w = contactShadows
    vec4 EffectFlags1;
    vec4 EffectFlags2;       // z = underwaterFlag, w = depthFar
    vec4 TuneBloom;
    vec4 TuneRaysAO;         // x = rayStrength, y = rayDensity, z = ssaoStrength, w = contactStrength
    vec4 TuneAtmosphere;
    vec4 TuneGrade0;
    vec4 TuneGrade1;
    vec4 TuneColor;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;
const float GOLDEN_ANGLE = 2.39996323;

float ign(vec2 px) {
    return fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));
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

    float dL = texture(Sampler0, uvL).r;
    float dR = texture(Sampler0, uvR).r;
    float dD = texture(Sampler0, uvD).r;
    float dU = texture(Sampler0, uvU).r;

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

void main() {
    vec2 uv = clamp(texCoord, vec2(0.0005), vec2(0.9995));
    float depth = texture(Sampler0, uv).r;

    // Sky early-out
    if (depth <= 0.000015) {
        fragColor = vec4(1.0, 1.0, 1.0, 1.0);
        return;
    }

    vec3 relPos = reconstructRelPos(uv, depth);
    float dist = length(relPos);
    float packedDist = clamp(dist / 128.0, 0.0, 1.0);

    // Distance early-out: beyond 84 blocks no AO/contact cost needed
    if (dist > 84.0) {
        fragColor = vec4(1.0, 1.0, packedDist, 1.0);
        return;
    }

    vec2 fullTexel = 1.0 / max(ResolutionAndQuality.xy, vec2(1.0));
    // Step slightly wider for cleaner stable half-res normals
    vec3 normal = reconstructNormal(uv, depth, relPos, fullTexel * 1.25);

    float quality = ResolutionAndQuality.z;
    float jitter = ign(gl_FragCoord.xy);
    float ao = 1.0;

    // ==================== HALF-RES HEMISPHERE SSAO ====================
    if (EffectFlags0.z > 0.5 && dist < 76.0) {
        float aoFade = (1.0 - smoothstep(42.0, 76.0, dist)) * smoothstep(0.18, 0.55, dist);
        if (aoFade > 0.01) {
            vec3 helper = abs(normal.y) > 0.9 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0);
            vec3 tangent = normalize(cross(helper, normal));
            vec3 bitangent = cross(normal, tangent);

            int taps = quality >= 1.5 ? 12 : (quality >= 0.5 ? 8 : 6);
            float baseRadius = clamp(0.42 + dist * 0.032, 0.42, 1.85);
            float bias = 0.035 + dist * 0.0055;
            float invTaps = 1.0 / float(taps);
            float occSum = 0.0;

            for (int i = 0; i < 12; i++) {
                if (i >= taps) break;
                float fi = (float(i) + 0.5) * invTaps;
                float angle = float(i) * GOLDEN_ANGLE + jitter * (PI * 2.0);
                // Mix tight crevice samples and wider overhang samples
                float rScale = mix(0.28, 1.0, fi * fi);
                float cosTheta = sqrt(max(1.0 - fi * 0.88, 0.05));
                float sinTheta = sqrt(max(1.0 - cosTheta * cosTheta, 0.0));
                vec3 localDir = vec3(cos(angle) * sinTheta, sin(angle) * sinTheta, cosTheta);
                vec3 sampleDir = normalize(tangent * localDir.x + bitangent * localDir.y + normal * localDir.z);

                vec3 samplePos = relPos + sampleDir * (baseRadius * rScale);
                vec2 sUv = projectRelPos(samplePos);
                if (sUv.x < 0.001 || sUv.x > 0.999 || sUv.y < 0.001 || sUv.y > 0.999) {
                    continue;
                }
                float sDepth = texture(Sampler0, sUv).r;
                if (sDepth <= 0.000015) {
                    continue;
                }
                vec3 occPos = reconstructRelPos(sUv, sDepth);
                vec3 delta = occPos - relPos;
                float deltaLen = length(delta);
                if (deltaLen < 1e-4) {
                    continue;
                }
                float rangeW = 1.0 - smoothstep(baseRadius * 0.72, baseRadius * 2.05, deltaLen);
                float nDot = dot(normal, delta / deltaLen);
                float occ = smoothstep(bias, bias + 0.42, nDot) * rangeW;
                // Slightly emphasize close contact creases (pillar bases, stairs, overhangs)
                float closeBoost = mix(1.25, 0.80, fi);
                occSum += occ * closeBoost;
            }

            float rawAO = 1.0 - clamp((occSum * invTaps) * (1.55 + TuneRaysAO.z * 0.85), 0.0, 0.92);
            ao = mix(1.0, rawAO, aoFade * clamp(TuneRaysAO.z, 0.0, 1.5));
        }
    }

    // ==================== SCREEN-SPACE DIRECTIONAL CONTACT SHADOWS ====================
    float contactShadow = 1.0;
    float rainClear = SunColorAndRain.w;
    if (EffectFlags0.w > 0.5 && quality >= 0.5 && FogColorAndDim.w < 0.5 && rainClear > 0.08 && dist < 44.0) {
        vec3 lightDir = normalize(LightDirAndDay.xyz);
        float nDotL = dot(normal, lightDir);
        float distFade = (1.0 - smoothstep(26.0, 44.0, dist)) * smoothstep(0.22, 0.60, dist);
        if (nDotL > 0.04 && distFade > 0.01 && lightDir.y > -0.05) {
            int steps = quality >= 1.5 ? 8 : 5;
            float maxMarch = mix(2.8, 4.4, step(1.5, quality));
            float stepBase = maxMarch / float(steps);
            float biasOff = 0.065 + dist * 0.008;
            vec3 rayStart = relPos + normal * biasOff + lightDir * (0.04 + jitter * stepBase * 0.65);

            float hit = 0.0;
            for (int s = 0; s < 8; s++) {
                if (s >= steps) break;
                float tNorm = (float(s) + 0.5) / float(steps);
                // Slightly denser steps near surface for crisp block/grass contact shadows
                float marchDist = maxMarch * (tNorm * tNorm * 0.65 + tNorm * 0.35);
                vec3 samplePos = rayStart + lightDir * marchDist;
                vec2 sUv = projectRelPos(samplePos);
                if (sUv.x < 0.002 || sUv.x > 0.998 || sUv.y < 0.002 || sUv.y > 0.998) {
                    break;
                }
                float sDepth = texture(Sampler0, sUv).r;
                if (sDepth <= 0.000015) {
                    continue;
                }
                vec3 hitPos = reconstructRelPos(sUv, sDepth);
                float hitDist = length(hitPos);
                float sampleDist = length(samplePos);
                float depthDiff = sampleDist - hitDist;
                float thickness = 0.32 + marchDist * 0.24;
                if (depthDiff > 0.045 + dist * 0.006 && depthDiff < thickness) {
                    float softEdge = 1.0 - smoothstep(thickness * 0.45, thickness, depthDiff);
                    float farFade = 1.0 - smoothstep(0.65, 1.0, tNorm);
                    hit = max(hit, softEdge * mix(1.0, 0.55, 1.0 - farFade));
                }
            }

            float sunGate = smoothstep(0.04, 0.22, nDotL) * smoothstep(-0.04, 0.16, lightDir.y);
            float shadowAmt = hit * distFade * sunGate * smoothstep(0.08, 0.65, rainClear)
                    * clamp(TuneRaysAO.w, 0.0, 1.5);
            contactShadow = 1.0 - clamp(shadowAmt * 0.72, 0.0, 0.74);
        }
    }

    fragColor = vec4(ao, contactShadow, packedDist, 1.0);
}
