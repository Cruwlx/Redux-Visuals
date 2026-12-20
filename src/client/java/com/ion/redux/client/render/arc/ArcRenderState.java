package com.ion.redux.client.render.arc;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix3x2f;

public final class ArcRenderState implements GuiElementRenderState {
    private final Matrix3x2f pose;
    private final float centerX;
    private final float centerY;
    private final float halfSize;
    private final float cosRot;
    private final float sinRot;
    private final int packedProgress;
    private final int packedStyle;
    private final int topLeft;
    private final int topRight;
    private final int bottomRight;
    private final int bottomLeft;
    private final @Nullable ScreenRectangle scissor;
    private final ScreenRectangle bounds;
    private final RenderPipeline pipeline;

    ArcRenderState(RenderPipeline pipeline, Matrix3x2f pose, float centerX, float centerY, float halfSize,
                   float rotationRadians, int packedProgress, int packedStyle,
                   int topLeft, int topRight, int bottomRight, int bottomLeft,
                   @Nullable ScreenRectangle scissor) {
        this.pipeline = pipeline;
        this.pose = pose;
        this.centerX = centerX;
        this.centerY = centerY;
        this.halfSize = halfSize;
        this.cosRot = (float) Math.cos(rotationRadians);
        this.sinRot = (float) Math.sin(rotationRadians);
        this.packedProgress = packedProgress;
        this.packedStyle = packedStyle;
        this.topLeft = topLeft;
        this.topRight = topRight;
        this.bottomRight = bottomRight;
        this.bottomLeft = bottomLeft;
        this.scissor = scissor;

        float extent = (Math.abs(cosRot) + Math.abs(sinRot)) * halfSize;
        int x0 = (int) Math.floor(centerX - extent);
        int y0 = (int) Math.floor(centerY - extent);
        int size = (int) Math.ceil(extent * 2.0F) + 1;
        ScreenRectangle raw = new ScreenRectangle(x0, y0, size, size).transformAxisAligned(pose);
        ScreenRectangle clipped = scissor != null ? raw.intersection(scissor) : raw;
        this.bounds = clipped != null ? clipped : ScreenRectangle.empty();
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        float h = halfSize;
        vertex(consumer, -h, -h, topLeft);
        vertex(consumer, -h, h, bottomLeft);
        vertex(consumer, h, h, bottomRight);
        vertex(consumer, h, -h, topRight);
    }

    private void vertex(VertexConsumer consumer, float lx, float ly, int color) {
        float px = centerX + (lx * cosRot - ly * sinRot);
        float py = centerY + (lx * sinRot + ly * cosRot);
        consumer.addVertexWith2DPose(pose, px, py)
                .setUv(lx, ly)
                .setUv2(packedProgress, packedStyle)
                .setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return pipeline;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    public @Nullable ScreenRectangle scissorArea() {
        return scissor;
    }

    @Override
    public @Nullable ScreenRectangle bounds() {
        return bounds;
    }
}
