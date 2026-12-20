package com.ion.redux.client.render.arc;

import com.ion.redux.client.render.batch.DisplayBatcher;
import com.ion.redux.client.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Arc {
    private static final float THICKNESS_SCALE = 16.0F;
    private static final float MAX_THICKNESS = 255.0F / THICKNESS_SCALE;
    private static final float SOFTNESS_SCALE = 4.0F;
    private static final float MAX_SOFTNESS = 127.0F / SOFTNESS_SCALE;

    private float centerX;
    private float centerY;
    private float radius = 8.0F;
    private float thickness = 1.5F;
    private float progress = 1.0F;
    private float startAngleRadians;
    private boolean anchoredStart = true;
    private boolean roundCap = true;
    private boolean additive;
    private float softness;
    private int colorTopLeft = -1;
    private int colorTopRight = -1;
    private int colorBottomRight = -1;
    private int colorBottomLeft = -1;
    private float alpha = 1.0F;

    private Arc() {
    }

    public static Arc create() {
        return new Arc();
    }

    public static Arc of(float centerX, float centerY, float radius) {
        return new Arc().center(centerX, centerY).radius(radius);
    }

    public Arc center(float centerX, float centerY) {
        this.centerX = centerX;
        this.centerY = centerY;
        return this;
    }

    public Arc radius(float radius) {
        this.radius = Math.max(0.0F, radius);
        return this;
    }

    public Arc thickness(float thickness) {
        this.thickness = Math.clamp(thickness, 0.0F, MAX_THICKNESS);
        return this;
    }

    public Arc progress(float progress) {
        this.progress = Math.clamp(progress, 0.0F, 1.0F);
        return this;
    }

    public Arc startAngle(float degrees) {
        this.startAngleRadians = (float) Math.toRadians(degrees);
        return this;
    }

    public Arc anchoredStart(boolean anchoredStart) {
        this.anchoredStart = anchoredStart;
        return this;
    }

    public Arc roundCap(boolean roundCap) {
        this.roundCap = roundCap;
        return this;
    }

    public Arc additive() {
        return additive(true);
    }

    public Arc additive(boolean additive) {
        this.additive = additive;
        return this;
    }

    public Arc softness(float softness) {
        this.softness = Math.clamp(softness, 0.0F, MAX_SOFTNESS);
        return this;
    }

    public Arc color(int argb) {
        return corners(argb, argb, argb, argb);
    }

    public Arc color(Color color) {
        return color(color.argb());
    }

    public Arc verticalGradient(int top, int bottom) {
        return corners(top, top, bottom, bottom);
    }

    public Arc verticalGradient(Color top, Color bottom) {
        return verticalGradient(top.argb(), bottom.argb());
    }

    public Arc horizontalGradient(int left, int right) {
        return corners(left, right, right, left);
    }

    public Arc horizontalGradient(Color left, Color right) {
        return horizontalGradient(left.argb(), right.argb());
    }

    public Arc corners(int topLeft, int topRight, int bottomRight, int bottomLeft) {
        this.colorTopLeft = topLeft;
        this.colorTopRight = topRight;
        this.colorBottomRight = bottomRight;
        this.colorBottomLeft = bottomLeft;
        return this;
    }

    public Arc corners(Color topLeft, Color topRight, Color bottomRight, Color bottomLeft) {
        return corners(topLeft.argb(), topRight.argb(), bottomRight.argb(), bottomLeft.argb());
    }

    public Arc alpha(float alpha) {
        this.alpha = Math.clamp(alpha, 0.0F, 1.0F);
        return this;
    }

    public ArcRenderState build(GuiGraphicsExtractor graphics) {
        int packedProgress = Math.clamp(Math.round(progress * 65535.0F), 0, 65535);
        int packedThickness = Math.clamp(Math.round(thickness * THICKNESS_SCALE), 0, 255);
        int packedSoftness = Math.clamp(Math.round(softness * SOFTNESS_SCALE), 0, 127);
        int packedStyle = packedThickness | (roundCap ? (1 << 8) : 0) | (packedSoftness << 9);

        float qThickness = packedThickness / THICKNESS_SCALE;
        float qSoftness = packedSoftness / SOFTNESS_SCALE;
        float halfSize = radius + qThickness * 0.5F + qSoftness + ArcPipeline.PADDING;
        float rotation = (progress >= 0.9995F)
                ? 0.0F
                : (anchoredStart ? startAngleRadians + progress * (float) Math.PI : startAngleRadians);

        return new ArcRenderState(
                additive ? ArcPipeline.ADDITIVE : ArcPipeline.INSTANCE,
                DisplayBatcher.pose(graphics),
                centerX, centerY, halfSize, rotation,
                packedProgress, packedStyle,
                applyAlpha(colorTopLeft), applyAlpha(colorTopRight),
                applyAlpha(colorBottomRight), applyAlpha(colorBottomLeft),
                graphics.scissorStack.peek()
        );
    }

    public void render(GuiGraphicsExtractor graphics) {
        if (radius <= 0.0F || thickness <= 0.0F || progress <= 0.0005F || alpha <= 0.0F) {
            return;
        }
        DisplayBatcher.submit(graphics, build(graphics));
    }

    private int applyAlpha(int color) {
        int a = Math.round((color >>> 24) * alpha);
        return a << 24 | color & 0xFFFFFF;
    }
}
