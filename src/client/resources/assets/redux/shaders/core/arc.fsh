#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in float ringRadius;
layout(location = 3) flat in ivec2 params;

layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265359;

float evalArcSdf(vec2 p, float radius, float rb, bool fullRing, bool roundCap, vec2 sc) {
    if (fullRing) {
        return abs(length(p) - radius) - rb;
    }
    vec2 q = vec2(abs(p.x), -p.y);
    bool outsideWedge = sc.y * q.x > sc.x * q.y;
    if (roundCap) {
        return (outsideWedge ? length(q - sc * radius) : abs(length(q) - radius)) - rb;
    }
    float radial = abs(length(q) - radius) - rb;
    if (outsideWedge) {
        float capPlane = dot(q, vec2(sc.y, -sc.x));
        return max(radial, capPlane);
    }
    return radial;
}

void main() {
    float progress = float(params.x) / 65535.0;
    if (progress <= 0.0005) {
        discard;
    }

    vec2 dx = dFdx(localPos);
    vec2 dy = dFdy(localPos);
    float px = max(0.5 * (length(dx) + length(dy)), 1e-4);

    float thickness = float(params.y & 255) * 0.0625;
    bool roundCap = ((params.y >> 8) & 1) != 0;
    float softness = float((params.y >> 9) & 127) * 0.25;

    float rb = thickness * 0.5;
    bool fullRing = progress >= 0.9995;
    float ap = progress * PI;
    vec2 sc = vec2(sin(ap), cos(ap));

    float a;
    if (softness > 0.01) {
        float d = evalArcSdf(localPos, ringRadius, rb, fullRing, roundCap, sc);
        float falloff = 1.0 - smoothstep(-max(rb, 0.25), softness, d);
        if (falloff <= 0.001) {
            discard;
        }
        float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
        a = clamp(vertexColor.a * falloff + dither / 255.0, 0.0, 1.0);
    } else {
        float aa = px * 1.15;
        float c = 0.0;
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * (-0.375) + dy * (-0.125), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * (-0.125) + dy * (-0.375), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * ( 0.125) + dy * (-0.4375), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * ( 0.375) + dy * (-0.1875), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * ( 0.4375) + dy * ( 0.125), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * ( 0.1875) + dy * ( 0.375), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * (-0.125) + dy * ( 0.4375), ringRadius, rb, fullRing, roundCap, sc));
        c += 1.0 - smoothstep(-aa, aa, evalArcSdf(localPos + dx * (-0.375) + dy * ( 0.1875), ringRadius, rb, fullRing, roundCap, sc));
        float coverage = c * 0.125;
        a = vertexColor.a * coverage;
        if (a > 0.002 && a < 0.998) {
            float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
            a = clamp(a + dither / 255.0, 0.0, 1.0);
        }
    }

    if (a <= 0.0) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, a);
}
