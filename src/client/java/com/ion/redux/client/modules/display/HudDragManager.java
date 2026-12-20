package com.ion.redux.client.modules.display;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.jspecify.annotations.Nullable;

public final class HudDragManager {
    private static final float SNAP_THRESHOLD = 5.0F;
    private static final float EDGE_MARGIN = 4.0F;

    private static final class Entry {
        final String id;
        final String label;
        float x;
        float y;
        float width;
        float height;
        float defaultX;
        float defaultY;
        float radius;
        boolean hasCustomPos;
        boolean customLoaded;

        float smoothX;
        float smoothY;
        float velX;
        float velY;
        float liftProgress;
        float hoverProgress;
        float tiltRad;
        boolean posInitialized;
        long lastFrameSeen;

        Entry(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static @Nullable Entry dragging;
    private static boolean leftHeld;
    private static float grabOffsetX;
    private static float grabOffsetY;
    private static float lastMouseX;
    private static float lastMouseY;
    private static boolean snapCenterX;
    private static boolean snapCenterY;
    private static boolean pushedMatrix;
    private static @Nullable Entry activeDraw;
    private static long lastGuideFrame = -1L;

    private HudDragManager() {
    }

    public static boolean isChatOpen() {
        return Minecraft.getInstance().gui.screen() instanceof ChatScreen;
    }

    public static boolean isDragging() {
        return dragging != null;
    }

    public static boolean isDragging(String id) {
        return dragging != null && dragging.id.equals(id);
    }

    public static void setLeftHeld(boolean held) {
        leftHeld = held;
        if (!held && dragging != null) {
            release();
        }
    }

    public static void updateFrame(float dt) {
        Minecraft mc = Minecraft.getInstance();
        boolean inChat = mc.gui.screen() instanceof ChatScreen;
        float mx = logicalMouseX(mc);
        float my = logicalMouseY(mc);

        if (!inChat) {
            if (dragging != null) {
                release();
            }
            snapCenterX = false;
            snapCenterY = false;
        }

        if (dragging != null && !leftHeld) {
            release();
        }

        if (dragging != null && inChat) {
            float screenW = DisplayUtil.width();
            float screenH = DisplayUtil.height();
            float rawX = mx - grabOffsetX;
            float rawY = my - grabOffsetY;

            float centerX = rawX + dragging.width * 0.5F;
            float centerY = rawY + dragging.height * 0.5F;
            snapCenterX = Math.abs(centerX - screenW * 0.5F) <= SNAP_THRESHOLD;
            snapCenterY = Math.abs(centerY - screenH * 0.5F) <= SNAP_THRESHOLD;
            if (snapCenterX) {
                rawX = (screenW - dragging.width) * 0.5F;
            }
            if (snapCenterY) {
                rawY = (screenH - dragging.height) * 0.5F;
            }

            dragging.x = clampX(rawX, dragging.width, screenW);
            dragging.y = clampY(rawY, dragging.height, screenH);
            dragging.hasCustomPos = true;
        }

        for (Entry e : ENTRIES.values()) {
            boolean isDrag = e == dragging;
            boolean isHover = inChat && dragging == null && hitTest(e, mx, my);

            float targetX = e.hasCustomPos ? clampX(e.x, e.width, DisplayUtil.width()) : e.defaultX;
            float targetY = e.hasCustomPos ? clampY(e.y, e.height, DisplayUtil.height()) : e.defaultY;

            if (!e.posInitialized) {
                e.smoothX = targetX;
                e.smoothY = targetY;
                e.posInitialized = true;
            } else {
                float prevSX = e.smoothX;
                float prevSY = e.smoothY;
                float speed = isDrag ? 24.0F : 16.0F;
                e.smoothX = AppleGlass.lerp(e.smoothX, targetX, speed, dt);
                e.smoothY = AppleGlass.lerp(e.smoothY, targetY, speed, dt);
                float invDt = 1.0F / Math.max(dt, 0.004F);
                e.velX = (e.smoothX - prevSX) * invDt;
                e.velY = (e.smoothY - prevSY) * invDt;
            }

            e.liftProgress = AppleGlass.lerp(e.liftProgress, isDrag ? 1.0F : 0.0F, 14.0F, dt);
            e.hoverProgress = AppleGlass.lerp(e.hoverProgress, (isHover || isDrag) ? 1.0F : 0.0F, 14.0F, dt);

            float targetTilt = isDrag ? Math.clamp(e.velX * 0.00014F, -0.045F, 0.045F) : 0.0F;
            e.tiltRad = AppleGlass.lerp(e.tiltRad, targetTilt, 16.0F, dt);
        }

        lastMouseX = mx;
        lastMouseY = my;
    }

    public static boolean onMouseClicked(double guiX, double guiY, int button) {
        Minecraft mc = Minecraft.getInstance();
        float guiScale = (float) mc.getWindow().getGuiScale();
        float mx = (float) (guiX * guiScale / DisplayUtil.SCALE);
        float my = (float) (guiY * guiScale / DisplayUtil.SCALE);

        Entry picked = null;
        long latestFrame = AppleGlass.frame() - 3L;
        for (Entry e : ENTRIES.values()) {
            if (e.lastFrameSeen < latestFrame || e.width <= 0.0F || e.height <= 0.0F) {
                continue;
            }
            if (hitTest(e, mx, my)) {
                picked = e;
            }
        }
        if (picked == null) {
            return false;
        }

        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            picked.hasCustomPos = false;
            picked.x = picked.defaultX;
            picked.y = picked.defaultY;
            ConfigManager.markDirty();
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            leftHeld = true;
            dragging = picked;
            if (!picked.hasCustomPos) {
                picked.x = picked.defaultX;
                picked.y = picked.defaultY;
            }
            grabOffsetX = mx - picked.smoothX;
            grabOffsetY = my - picked.smoothY;
            lastMouseX = mx;
            lastMouseY = my;
            return true;
        }
        return false;
    }

    public static void release() {
        if (dragging != null) {
            dragging = null;
            snapCenterX = false;
            snapCenterY = false;
            ConfigManager.markDirty();
        }
    }

    public static float[] begin(GuiGraphicsExtractor graphics, String id, String label,
                                float defaultX, float defaultY, float width, float height, float radius) {
        Entry e = ENTRIES.computeIfAbsent(id, k -> new Entry(k, label));
        e.defaultX = defaultX;
        e.defaultY = defaultY;
        e.width = width;
        e.height = height;
        e.radius = radius;
        e.lastFrameSeen = AppleGlass.frame();

        if (!e.posInitialized) {
            float tx = e.hasCustomPos ? clampX(e.x, width, DisplayUtil.width()) : defaultX;
            float ty = e.hasCustomPos ? clampY(e.y, height, DisplayUtil.height()) : defaultY;
            e.smoothX = tx;
            e.smoothY = ty;
            e.posInitialized = true;
        }

        if (dragging != null && lastGuideFrame != AppleGlass.frame()) {
            lastGuideFrame = AppleGlass.frame();
            drawSnapGuides(graphics);
        }

        float drawX = e.smoothX;
        float drawY = e.smoothY;

        activeDraw = e;
        if (e.liftProgress > 0.004F || Math.abs(e.tiltRad) > 0.0005F) {
            float cx = drawX + width * 0.5F;
            float cy = drawY + height * 0.5F;
            float scale = 1.0F + e.liftProgress * 0.028F;
            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, cy);
            if (Math.abs(e.tiltRad) > 0.0005F) {
                graphics.pose().rotate(e.tiltRad);
            }
            graphics.pose().scale(scale, scale);
            graphics.pose().translate(-cx, -cy);
            pushedMatrix = true;

            if (e.liftProgress > 0.01F) {
                Render2DUtils.shadow(drawX, drawY + 4.0F * e.liftProgress, width, height)
                        .radius(radius)
                        .blur(14.0F)
                        .color(Color.rgba(0, 0, 0, Math.round(92.0F * e.liftProgress)))
                        .render(graphics);
            }
        } else {
            pushedMatrix = false;
        }

        return new float[]{drawX, drawY};
    }

    public static void end(GuiGraphicsExtractor graphics) {
        Entry e = activeDraw;
        activeDraw = null;
        if (e == null) {
            return;
        }

        if (e.hoverProgress > 0.01F && isChatOpen()) {
            Color sync = AppleGlass.iconColor();
            float borderAlpha = 0.22F * e.hoverProgress + 0.36F * e.liftProgress;
            Render2DUtils.drawRoundedOutline(
                    graphics, e.smoothX - 1.5F, e.smoothY - 1.5F,
                    e.width + 3.0F, e.height + 3.0F, e.radius + 1.5F,
                    0.75F, sync.multiplyAlpha(borderAlpha)
            );

            String caption = e == dragging ? e.label : (e.label + " | ПКМ сброс");
            float tagSize = AppleGlass.TEXT_LABEL;
            float tagW = AppleGlass.textWidth(caption, tagSize) + 8.0F;
            float tagH = 10.5F;
            float tagX = e.smoothX + (e.width - tagW) * 0.5F;
            float tagY = e.smoothY > 18.0F ? e.smoothY - tagH - 4.0F : e.smoothY + e.height + 4.0F;
            tagX = Math.clamp(tagX, 4.0F, Math.max(4.0F, DisplayUtil.width() - tagW - 4.0F));
            float tagAlpha = e.hoverProgress * 0.92F;
            Render2DUtils.drawRoundedRect(graphics, tagX, tagY, tagW, tagH, 4.0F,
                    Color.rgba(16, 17, 21, 188).multiplyAlpha(tagAlpha));
            Render2DUtils.drawRoundedOutline(graphics, tagX, tagY, tagW, tagH, 4.0F, 0.5F,
                    Color.rgba(255, 255, 255, 24).multiplyAlpha(tagAlpha));
            AppleGlass.drawTextCentered(graphics, caption, tagX + tagW * 0.5F, tagY + tagH * 0.5F,
                    tagSize, AppleGlass.TEXT_PRIMARY.multiplyAlpha(tagAlpha));
        }

        if (pushedMatrix) {
            pushedMatrix = false;
            graphics.pose().popMatrix();
        }
    }

    private static void drawSnapGuides(GuiGraphicsExtractor graphics) {
        if (!snapCenterX && !snapCenterY) {
            return;
        }
        float w = DisplayUtil.width();
        float h = DisplayUtil.height();
        Color guide = AppleGlass.iconColor().multiplyAlpha(0.32F);
        if (snapCenterX) {
            Render2DUtils.drawRect(graphics, w * 0.5F - 0.35F, 0.0F, 0.7F, h, guide);
        }
        if (snapCenterY) {
            Render2DUtils.drawRect(graphics, 0.0F, h * 0.5F - 0.35F, w, 0.7F, guide);
        }
    }

    private static boolean hitTest(Entry e, float mx, float my) {
        return mx >= e.smoothX - 2.0F && mx <= e.smoothX + e.width + 2.0F
                && my >= e.smoothY - 2.0F && my <= e.smoothY + e.height + 2.0F;
    }

    private static float clampX(float x, float w, float screenW) {
        return Math.clamp(x, EDGE_MARGIN, Math.max(EDGE_MARGIN, screenW - w - EDGE_MARGIN));
    }

    private static float clampY(float y, float h, float screenH) {
        return Math.clamp(y, EDGE_MARGIN, Math.max(EDGE_MARGIN, screenH - h - EDGE_MARGIN));
    }

    private static float logicalMouseX(Minecraft mc) {
        double guiX = mc.mouseHandler.getScaledXPos(mc.getWindow());
        return (float) (guiX * mc.getWindow().getGuiScale() / DisplayUtil.SCALE);
    }

    private static float logicalMouseY(Minecraft mc) {
        double guiY = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return (float) (guiY * mc.getWindow().getGuiScale() / DisplayUtil.SCALE);
    }

    public static JsonObject savePositions() {
        JsonObject root = new JsonObject();
        for (Entry e : ENTRIES.values()) {
            if (!e.hasCustomPos) {
                continue;
            }
            JsonObject pos = new JsonObject();
            pos.addProperty("x", e.x);
            pos.addProperty("y", e.y);
            root.add(e.id, pos);
        }
        return root;
    }

    public static void loadPositions(JsonObject root) {
        for (Entry e : ENTRIES.values()) {
            e.hasCustomPos = false;
            e.posInitialized = false;
        }
        if (root == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject pos = entry.getValue().getAsJsonObject();
            if (!pos.has("x") || !pos.has("y")) {
                continue;
            }
            String id = entry.getKey();
            Entry e = ENTRIES.computeIfAbsent(id, k -> new Entry(k, k));
            e.x = pos.get("x").getAsFloat();
            e.y = pos.get("y").getAsFloat();
            e.hasCustomPos = true;
            e.customLoaded = true;
            e.posInitialized = false;
        }
    }

    public static @Nullable float[] getBounds(String id) {
        Entry e = ENTRIES.get(id);
        if (e == null || e.lastFrameSeen < AppleGlass.frame() - 3L) {
            return null;
        }
        return new float[]{e.smoothX, e.smoothY, e.width, e.height};
    }

    public static boolean hasCustomPosition(String id) {
        Entry e = ENTRIES.get(id);
        return e != null && e.hasCustomPos;
    }
}
