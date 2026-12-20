package com.ion.redux.client.modules.display;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface HudPreviewable {
    default float previewHeight() {
        return 46.0F;
    }

    void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt);

    static float fitScale(float availW, float availH, float contentW, float contentH, float maxScale) {
        float sx = contentW > 0.01F ? (availW / contentW) : 1.0F;
        float sy = contentH > 0.01F ? (availH / contentH) : 1.0F;
        return Math.min(maxScale, Math.min(sx, sy));
    }

    static void withCenteredScale(GuiGraphicsExtractor graphics, float boxX, float boxY, float boxW, float boxH,
                                  float contentW, float contentH, float pad, float maxScale,
                                  Runnable drawAtOrigin) {
        float availW = Math.max(8.0F, boxW - pad * 2.0F);
        float availH = Math.max(8.0F, boxH - pad * 2.0F);
        float scale = Math.max(0.25F, fitScale(availW, availH, contentW, contentH, maxScale));
        float ox = boxX + (boxW - contentW * scale) * 0.5F;
        float oy = boxY + (boxH - contentH * scale) * 0.5F;

        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(ox, oy);
            graphics.pose().scale(scale, scale);
            drawAtOrigin.run();
        } finally {
            graphics.pose().popMatrix();
        }
    }
}
