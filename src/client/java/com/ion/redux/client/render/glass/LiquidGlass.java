package com.ion.redux.client.render.glass;

import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.blur.BlurKey;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class LiquidGlass {
    public static final float MAX_RADIUS = 31.5F;
    private static final float OPACITY_STEPS = 31.0F;

    public enum Style {
        PILL(0),
        CARD(1),
        ACCENT(2),
        ISLAND(3);

        final int id;

        Style(int id) {
            this.id = id;
        }
    }

    private float x;
    private float y;
    private float width;
    private float height;
    private float radiusTopLeft;
    private float radiusTopRight;
    private float radiusBottomRight;
    private float radiusBottomLeft;
    private Style style = Style.CARD;
    private boolean strongFrost;
    private int blurStrength = 2;
    private int tintTopLeft = 0x5512141A;
    private int tintTopRight = 0x5512141A;
    private int tintBottomRight = 0x5512141A;
    private int tintBottomLeft = 0x5512141A;
    private float alpha = 1.0F;

    private LiquidGlass() {
    }

    public static LiquidGlass of(float x, float y, float width, float height) {
        return new LiquidGlass().bounds(x, y, width, height);
    }

    public LiquidGlass position(float x, float y) {
        this.x = x;
        this.y = y;
        return this;
    }

    public LiquidGlass size(float width, float height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public LiquidGlass bounds(float x, float y, float width, float height) {
        return position(x, y).size(width, height);
    }

    public LiquidGlass radius(float radius) {
        return radius(radius, radius, radius, radius);
    }

    public LiquidGlass radius(float topLeft, float topRight, float bottomRight, float bottomLeft) {
        this.radiusTopLeft = topLeft;
        this.radiusTopRight = topRight;
        this.radiusBottomRight = bottomRight;
        this.radiusBottomLeft = bottomLeft;
        return this;
    }

    public LiquidGlass pill() {
        return radius(Math.min(width, height) * 0.5F);
    }

    public LiquidGlass style(Style style) {
        this.style = style;
        return this;
    }

    public LiquidGlass strongFrost(boolean strongFrost) {
        this.strongFrost = strongFrost;
        return this;
    }

    public LiquidGlass blurStrength(int strength) {
        this.blurStrength = Math.clamp(strength, 0, 5);
        return this;
    }

    public LiquidGlass tint(int argb) {
        return corners(argb, argb, argb, argb);
    }

    public LiquidGlass tint(Color color) {
        return tint(color.argb());
    }

    public LiquidGlass gradient(Color topLeft, Color bottomRight) {
        Color mid = topLeft.lerp(bottomRight, 0.5F);
        return corners(topLeft.argb(), mid.argb(), bottomRight.argb(), mid.argb());
    }

    public LiquidGlass horizontalGradient(Color left, Color right) {
        return corners(left.argb(), right.argb(), right.argb(), left.argb());
    }

    public LiquidGlass verticalGradient(Color top, Color bottom) {
        return corners(top.argb(), top.argb(), bottom.argb(), bottom.argb());
    }

    public LiquidGlass corners(int topLeft, int topRight, int bottomRight, int bottomLeft) {
        this.tintTopLeft = topLeft;
        this.tintTopRight = topRight;
        this.tintBottomRight = bottomRight;
        this.tintBottomLeft = bottomLeft;
        return this;
    }

    public LiquidGlass alpha(float alpha) {
        this.alpha = Math.clamp(alpha, 0.0F, 1.0F);
        return this;
    }

    public LiquidGlassRenderState build(GuiGraphicsExtractor graphics) {
        float maxRadius = Math.min(Math.min(width, height) * 0.5F, MAX_RADIUS);
        int topLeft = packRadius(radiusTopLeft, maxRadius);
        int topRight = packRadius(radiusTopRight, maxRadius);
        int bottomRight = packRadius(radiusBottomRight, maxRadius);
        int bottomLeft = packRadius(radiusBottomLeft, maxRadius);
        int opacity = Math.round(alpha * OPACITY_STEPS);
        int frostBit = strongFrost ? 1 : 0;
        int packedTop = topLeft | (topRight << 6) | (style.id << 12) | (frostBit << 14) | ((opacity & 1) << 15);
        int packedBottom = bottomLeft | (bottomRight << 6) | ((opacity >> 1) << 12);
        BlurKey blurKey = blurStrength == 0 ? null : new BlurKey(BlurType.KAWASE, blurStrength);
        return new LiquidGlassRenderState(
                blurKey,
                DisplayBatcher.pose(graphics),
                x, y, width, height,
                packedTop, packedBottom,
                tintTopLeft, tintTopRight, tintBottomRight, tintBottomLeft,
                graphics.scissorStack.peek()
        );
    }

    public void render(GuiGraphicsExtractor graphics) {
        if (width <= 0.0F || height <= 0.0F || alpha <= 0.01F) {
            return;
        }
        DisplayBatcher.submit(graphics, build(graphics));
    }

    private static int packRadius(float radius, float max) {
        return Math.clamp(Math.round(Math.clamp(radius, 0.0F, max) * 2.0F), 0, 63);
    }
}
