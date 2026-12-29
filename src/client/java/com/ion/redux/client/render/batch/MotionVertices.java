package com.ion.redux.client.render.batch;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Sample already extracted UI vertices along the shutter path, without advancing widget state. */
final class MotionVertices implements VertexConsumer {
    private final VertexConsumer out;
    private final boolean packed;
    private final float offset;
    private final float opacity;

    MotionVertices(VertexConsumer out, boolean packed, float offset, float opacity) {
        this.out = out;
        this.packed = packed;
        this.offset = offset;
        this.opacity = opacity;
    }

    public VertexConsumer addVertex(float x, float y, float z) {
        out.addVertex(x, y + offset, z);
        return this;
    }

    public VertexConsumer setColor(int r, int g, int b, int a) {
        out.setColor(r, g, b, packed ? a : Math.round(a * opacity));
        return this;
    }

    public VertexConsumer setColor(int argb) {
        out.setColor(packed ? argb : (argb & 0xffffff) | Math.round((argb >>> 24) * opacity) << 24);
        return this;
    }

    public VertexConsumer setUv(float u, float v) { out.setUv(u, v); return this; }
    public VertexConsumer setUv1(int u, int v) { out.setUv1(u, v); return this; }
    public VertexConsumer setUv2(int u, int v) {
        // Blur and liquid glass pack five opacity bits beside their radii. Color alpha controls tint.
        if (packed) {
            int alpha = Math.round((((u >>> 15) & 1) | ((v >>> 12) & 15) << 1) * opacity);
            u = (u & 0x7fff) | (alpha & 1) << 15;
            v = (v & 0xfff) | (alpha >> 1) << 12;
        }
        out.setUv2(u, v);
        return this;
    }
    public VertexConsumer setUv3(float u, float v) { out.setUv3(u, v); return this; }
    public VertexConsumer setNormal(float x, float y, float z) { out.setNormal(x, y, z); return this; }
    public VertexConsumer setLineWidth(float width) { out.setLineWidth(width); return this; }
}
