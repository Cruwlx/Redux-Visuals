package com.ion.redux.client.render.blur;

import com.ion.redux.client.render.batch.DisplayBatcher;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ProgressiveBlur {
    private float x;
    private float y;
    private float width;
    private float height;
    private float alpha = 1.0F;

    private ProgressiveBlur() {
    }

    public static ProgressiveBlur of(float x, float y, float width, float height) {
        return new ProgressiveBlur().bounds(x, y, width, height);
    }

    public ProgressiveBlur bounds(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        return this;
    }

    public ProgressiveBlur alpha(float alpha) {
        this.alpha = Math.clamp(alpha, 0.0F, 1.0F);
        return this;
    }

    public void render(GuiGraphicsExtractor graphics) {
        if (width <= 0.0F || height <= 0.0F || alpha <= 0.005F) {
            return;
        }
        int color = (Math.round(alpha * 255.0F) << 24) | 0x00FFFFFF;
        ProgressiveBlurRenderState state = new ProgressiveBlurRenderState(
                DisplayBatcher.pose(graphics),
                x, y, width, height,
                color,
                graphics.scissorStack.peek()
        );
        DisplayBatcher.submit(graphics, state);
    }
}
