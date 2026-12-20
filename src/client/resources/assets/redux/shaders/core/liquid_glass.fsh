#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec2 halfSize;
layout(location = 3) flat in ivec2 packedParams;

layout(location = 0) out vec4 fragColor;

float cornerRadius() {
    int bits = localPos.y < 0.0 ? packedParams.x : packedParams.y;
    int shift = localPos.x < 0.0 ? 0 : 6;
    return float((bits >> shift) & 63) * 0.5;
}

int glassStyle() {
    return (packedParams.x >> 12) & 3;
}

bool strongFrost() {
    return ((packedParams.x >> 14) & 1) != 0;
}

float glassOpacity() {
    int steps = ((packedParams.x >> 15) & 1) | (((packedParams.y >> 12) & 15) << 1);
    return float(steps) / 31.0;
}

float roundedBoxSDF(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

vec2 roundedBoxNormal(vec2 p, vec2 b, float r) {
    float e = 0.4;
    float gx = roundedBoxSDF(p + vec2(e, 0.0), b, r) - roundedBoxSDF(p - vec2(e, 0.0), b, r);
    float gy = roundedBoxSDF(p + vec2(0.0, e), b, r) - roundedBoxSDF(p - vec2(0.0, e), b, r);
    vec2 g = vec2(gx, gy);
    float len = length(g);
    return len > 1e-5 ? g / len : vec2(0.0, -1.0);
}

vec3 boostVibrancy(vec3 col, float sat, float lift) {
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    vec3 boosted = mix(vec3(luma), col, sat);
    return clamp(boosted + vec3(lift), 0.0, 1.0);
}

void main() {
    float minDim = max(min(halfSize.x, halfSize.y), 1.0);
    float r = min(cornerRadius(), minDim);
    float d = roundedBoxSDF(localPos, halfSize, r);
    float aa = max(fwidth(d), 0.001);

    float fillCoverage = clamp(0.5 - d / aa, 0.0, 1.0);
    float outerRimCoverage = clamp(1.0 - abs(d - 0.15) / max(aa * 1.15, 0.45), 0.0, 1.0);
    float a = max(fillCoverage, outerRimCoverage * 0.22) * glassOpacity();
    if (a <= 0.002) {
        discard;
    }

    int style = glassStyle();
    bool frosted = strongFrost();
    vec2 n = roundedBoxNormal(localPos, halfSize, r);
    vec2 uvNormal = vec2(n.x, -n.y);

    float edgeDist = max(-d, 0.0);

    float meniscusWidth;
    float refractPx;
    float dispPx;
    float satBoost;
    float bgLift;
    float specularPower;
    float sheenStrength;
    float rimIntensity;
    float innerGlowWidth;

    if (style == 0) {
        meniscusWidth = min(max(r * 0.90, 6.0), minDim * 0.95);
        refractPx = frosted ? 12.0 : 16.0;
        dispPx = frosted ? 1.5 : 2.3;
        satBoost = 1.14;
        bgLift = 0.025;
        specularPower = 3.4;
        sheenStrength = 0.11;
        rimIntensity = 0.62;
        innerGlowWidth = 5.0;
    } else if (style == 1) {
        meniscusWidth = min(max(r * 0.85, 8.0), min(minDim * 0.62, 15.0));
        refractPx = frosted ? 13.0 : 18.0;
        dispPx = frosted ? 1.4 : 2.0;
        satBoost = 1.12;
        bgLift = 0.015;
        specularPower = 3.0;
        sheenStrength = 0.09;
        rimIntensity = 0.56;
        innerGlowWidth = 6.5;
    } else if (style == 2) {
        meniscusWidth = min(max(r * 0.92, 5.0), minDim);
        refractPx = 11.0;
        dispPx = 1.6;
        satBoost = 1.18;
        bgLift = 0.05;
        specularPower = 3.2;
        sheenStrength = 0.15;
        rimIntensity = 0.70;
        innerGlowWidth = 5.5;
    } else {
        meniscusWidth = min(max(r * 0.92, 6.5), minDim * 0.95);
        refractPx = frosted ? 13.0 : 17.5;
        dispPx = frosted ? 1.6 : 2.4;
        satBoost = 1.15;
        bgLift = 0.02;
        specularPower = 3.5;
        sheenStrength = 0.11;
        rimIntensity = 0.64;
        innerGlowWidth = 5.5;
    }

    float u = clamp(edgeDist / max(meniscusWidth, 1.0), 0.0, 1.0);
    float meniscus = pow(max(1.0 - u, 0.0001), 2.15);
    vec2 centerPull = (localPos / max(halfSize, vec2(1.0))) * vec2(1.0, -1.0);
    float domeFactor = (1.0 - u) * 0.12 + meniscus * 0.88;

    vec2 texSize = vec2(textureSize(Sampler0, 0));
    vec2 screenSize = texSize * 2.0;
    vec2 baseUv = gl_FragCoord.xy / screenSize;

    vec2 bendOffset = (-uvNormal * (meniscus * refractPx) + centerPull * (1.4 * domeFactor)) / screenSize;
    vec2 dispVec = uvNormal * (meniscus * dispPx) / screenSize;

    vec2 uvR = clamp(baseUv + bendOffset + dispVec, vec2(0.002), vec2(0.998));
    vec2 uvG = clamp(baseUv + bendOffset, vec2(0.002), vec2(0.998));
    vec2 uvB = clamp(baseUv + bendOffset - dispVec, vec2(0.002), vec2(0.998));

    vec3 refracted = vec3(
        texture(Sampler0, uvR).r,
        texture(Sampler0, uvG).g,
        texture(Sampler0, uvB).b
    );

    vec2 micro = 1.15 / screenSize;
    vec3 tap = (
        texture(Sampler0, clamp(uvG + vec2(micro.x, micro.y), vec2(0.002), vec2(0.998))).rgb +
        texture(Sampler0, clamp(uvG + vec2(-micro.x, micro.y), vec2(0.002), vec2(0.998))).rgb +
        texture(Sampler0, clamp(uvG + vec2(micro.x, -micro.y), vec2(0.002), vec2(0.998))).rgb +
        texture(Sampler0, clamp(uvG + vec2(-micro.x, -micro.y), vec2(0.002), vec2(0.998))).rgb
    ) * 0.25;
    refracted = mix(refracted, tap, frosted ? 0.56 : 0.30);

    vec3 bg = boostVibrancy(refracted, satBoost, bgLift);
    float bgLuma = dot(bg, vec3(0.2126, 0.7152, 0.0722));
    float adaptiveDarken = smoothstep(0.42, 0.90, bgLuma) * 0.30;
    bg *= (1.0 - adaptiveDarken);

    vec3 col = mix(bg, vertexColor.rgb, vertexColor.a);
    if (style == 2) {
        col += vec3(1.0) * (0.045 * (1.0 - u) + 0.02);
    }

    vec2 lightDir = normalize(vec2(-0.52, -0.85));
    float ndl = dot(n, lightDir);
    float primaryDir = pow(clamp(ndl * 0.5 + 0.5, 0.0001, 1.0), specularPower);
    float secondaryDir = pow(clamp((-ndl) * 0.5 + 0.5, 0.0001, 1.0), specularPower + 0.5);

    float yNorm = clamp((localPos.y + halfSize.y) / max(halfSize.y * 2.0, 1.0), 0.0, 1.0);
    float topDome = pow(max(1.0 - yNorm, 0.0001), 2.9) * (0.5 + 0.5 * fillCoverage);
    col += vec3(1.0) * (topDome * sheenStrength);

    float innerGlow = pow(max(1.0 - clamp(edgeDist / innerGlowWidth, 0.0, 1.0), 0.0001), 2.5) * fillCoverage;
    col += vec3(1.0) * innerGlow * 0.10 * (0.35 + 0.65 * (primaryDir + secondaryDir * 0.5));

    float bevelMask = (1.0 - smoothstep(0.0, 1.0, edgeDist)) * fillCoverage;
    float subBevelMask = (1.0 - smoothstep(0.4, 1.9, edgeDist)) * fillCoverage;
    float rimSpec = (0.14 + 0.86 * primaryDir + 0.38 * secondaryDir) * rimIntensity;
    col += vec3(0.96, 0.97, 1.0) * bevelMask * rimSpec * 0.58;
    col += vec3(1.0) * subBevelMask * (primaryDir * 0.12 + secondaryDir * 0.06);

    float outerAlpha = outerRimCoverage * 0.14 * (0.45 + 0.55 * primaryDir);
    col = mix(col, vec3(0.95, 0.96, 0.99), clamp(outerAlpha * (1.0 - fillCoverage * 0.6), 0.0, 1.0));

    float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    col = clamp(col + dither / 255.0, 0.0, 1.0);

    fragColor = vec4(col, a);
}
