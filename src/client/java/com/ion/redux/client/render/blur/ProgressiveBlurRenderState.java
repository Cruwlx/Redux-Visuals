package com.ion.redux.client.render.blur;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

public final class ProgressiveBlurRenderState implements GuiElementRenderState {
    private final Matrix3x2f pose;
    private final float x;
    private final float y;
    private final float width;
    private final float height;
    private final int color;
    private final @Nullable ScreenRectangle scissor;
    private final ScreenRectangle bounds;
    private @Nullable TextureSetup textureSetup;

    ProgressiveBlurRenderState(Matrix3x2f pose, float x, float y, float width, float height,
                               int color, @Nullable ScreenRectangle scissor) {
        this.pose = pose;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.color = color;
        this.scissor = scissor;
        float pad = BlurPipelines.PADDING;
        ScreenRectangle raw = new ScreenRectangle((int) Math.floor(x - pad), (int) Math.floor(y - pad),
                (int) Math.ceil(width + pad * 2.0F) + 1, (int) Math.ceil(height + pad * 2.0F) + 1).transformAxisAligned(pose);
        ScreenRectangle clipped = scissor != null ? raw.intersection(scissor) : raw;
        this.bounds = clipped != null ? clipped : ScreenRectangle.empty();
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        float pad = BlurPipelines.PADDING;
        float hw = width * 0.5F + pad;
        float hh = height * 0.5F + pad;
        float x0 = x - pad;
        float y0 = y - pad;
        float x1 = x + width + pad;
        float y1 = y + height + pad;
        vertex(consumer, x0, y0, -hw, -hh);
        vertex(consumer, x0, y1, -hw, hh);
        vertex(consumer, x1, y1, hw, hh);
        vertex(consumer, x1, y0, hw, -hh);
    }

    private void vertex(VertexConsumer consumer, float px, float py, float u, float v) {
        consumer.addVertexWith2DPose(pose, px, py).setUv(u, v).setUv2(0, 0).setColor(color);
    }

    @Override
    public RenderPipeline pipeline() {
        return BlurPipelines.PROGRESSIVE;
    }

    @Override
    public TextureSetup textureSetup() {
        if (textureSetup == null) {
            BlurManager.requestLiveBlur();
            textureSetup = TextureSetup.singleTexture(
                    BlurManager.liveSnapshotView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
            );
        }
        return textureSetup;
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
