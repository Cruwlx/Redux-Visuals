package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleKeystrokes extends Module implements HudPreviewable {
    private static final long CPS_WINDOW_NANOS = 1_000_000_000L;
    private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final Deque<Long> RIGHT_CLICKS = new ArrayDeque<>();

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showMouse = addSetting(new BooleanSetting("ЛКМ / ПКМ", true));
    private final BooleanSetting showCps = addSetting(new BooleanSetting("Показывать CPS", true));
    private final BooleanSetting showSpace = addSetting(new BooleanSetting("Пробел", true));

    private float pressW;
    private float pressA;
    private float pressS;
    private float pressD;
    private float pressLmb;
    private float pressRmb;
    private float pressSpace;

    public AppleKeystrokes() {
        super("Keystrokes", "Клавиши и CPS в стиле Apple Liquid Glass", Category.DISPLAY);
        setEnabled(true);
    }

    public static void recordMouseClick(int button) {
        long now = System.nanoTime();
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            synchronized (LEFT_CLICKS) {
                LEFT_CLICKS.addLast(now);
            }
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            synchronized (RIGHT_CLICKS) {
                RIGHT_CLICKS.addLast(now);
            }
        }
    }

    private static int getCps(Deque<Long> queue) {
        long cutoff = System.nanoTime() - CPS_WINDOW_NANOS;
        synchronized (queue) {
            while (!queue.isEmpty() && queue.peekFirst() < cutoff) {
                queue.removeFirst();
            }
            return queue.size();
        }
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        boolean inChat = HudDragManager.isChatOpen();
        boolean w = !inChat && mc.options.keyUp.isDown();
        boolean a = !inChat && mc.options.keyLeft.isDown();
        boolean s = !inChat && mc.options.keyDown.isDown();
        boolean d = !inChat && mc.options.keyRight.isDown();
        boolean lmb = !inChat && mc.options.keyAttack.isDown();
        boolean rmb = !inChat && mc.options.keyUse.isDown();
        boolean space = !inChat && mc.options.keyJump.isDown();

        pressW = AppleGlass.lerp(pressW, w ? 1.0F : 0.0F, 22.0F, dt);
        pressA = AppleGlass.lerp(pressA, a ? 1.0F : 0.0F, 22.0F, dt);
        pressS = AppleGlass.lerp(pressS, s ? 1.0F : 0.0F, 22.0F, dt);
        pressD = AppleGlass.lerp(pressD, d ? 1.0F : 0.0F, 22.0F, dt);
        pressLmb = AppleGlass.lerp(pressLmb, lmb ? 1.0F : 0.0F, 22.0F, dt);
        pressRmb = AppleGlass.lerp(pressRmb, rmb ? 1.0F : 0.0F, 22.0F, dt);
        pressSpace = AppleGlass.lerp(pressSpace, space ? 1.0F : 0.0F, 22.0F, dt);

        float keySize = 20.0F;
        float gap = 2.0F;
        float totalW = keySize * 3.0F + gap * 2.0F;
        float mouseH = 18.0F;
        float spaceH = 12.0F;
        boolean mouseRow = showMouse.get();
        boolean cps = showCps.get();
        boolean spaceRow = showSpace.get();

        float totalH = keySize * 2.0F + gap + (mouseRow ? gap + mouseH : 0.0F) + (spaceRow ? gap + spaceH : 0.0F);
        float scale = scaleSetting.floatValue();
        float scaledW = totalW * scale;
        float scaledH = totalH * scale;

        float[] pos = HudDragManager.begin(graphics, "keystrokes", "Keystrokes",
                8.0F, DisplayUtil.height() - scaledH - 8.0F, scaledW, scaledH, AppleGlass.RADIUS_SMALL * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                Color sync = AppleGlass.iconColor();
                float r = AppleGlass.RADIUS_SMALL;

                drawKey(graphics, keySize + gap, 0.0F, keySize, keySize, r, "W", null, pressW, sync, 1.0F);
                float y2 = keySize + gap;
                drawKey(graphics, 0.0F, y2, keySize, keySize, r, "A", null, pressA, sync, 1.0F);
                drawKey(graphics, keySize + gap, y2, keySize, keySize, r, "S", null, pressS, sync, 1.0F);
                drawKey(graphics, (keySize + gap) * 2.0F, y2, keySize, keySize, r, "D", null, pressD, sync, 1.0F);

                float cursorY = y2 + keySize + gap;
                if (mouseRow) {
                    float mw = (totalW - gap) * 0.5F;
                    drawKey(graphics, 0.0F, cursorY, mw, mouseH, r, "LMB", cps ? (getCps(LEFT_CLICKS) + " cps") : null, pressLmb, sync, 1.0F);
                    drawKey(graphics, mw + gap, cursorY, mw, mouseH, r, "RMB", cps ? (getCps(RIGHT_CLICKS) + " cps") : null, pressRmb, sync, 1.0F);
                    cursorY += mouseH + gap;
                }
                if (spaceRow) {
                    drawSpaceKey(graphics, 0.0F, cursorY, totalW, spaceH, r, pressSpace, sync, 1.0F);
                }
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void drawKey(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                         String label, String sub, float press, Color sync, float alpha) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, alpha, false);
        if (press > 0.01F) {
            AppleGlass.drawAccentGlass(graphics, x, y, w, h, radius, press * 0.9F * alpha);
        }
        Color textCol = AppleGlass.TEXT_SECONDARY.lerp(AppleGlass.TEXT_PRIMARY, press).multiplyAlpha(alpha);
        float cx = x + w * 0.5F;
        if (sub == null) {
            AppleGlass.drawTextCentered(graphics, label, cx, y + h * 0.5F, AppleGlass.TEXT_TITLE, textCol);
        } else {
            AppleGlass.drawTextCentered(graphics, label, cx, y + h * 0.34F, AppleGlass.TEXT_LABEL, textCol);
            AppleGlass.drawTextCentered(graphics, sub, cx, y + h * 0.72F, AppleGlass.TEXT_MICRO,
                    AppleGlass.TEXT_MUTED.lerp(sync, press * 0.7F).multiplyAlpha(alpha));
        }
    }

    private void drawSpaceKey(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                              float press, Color sync, float alpha) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, alpha, false);
        if (press > 0.01F) {
            AppleGlass.drawAccentGlass(graphics, x, y, w, h, radius, press * 0.9F * alpha);
        }
        float barW = 24.0F;
        float barH = 1.6F;
        Render2DUtils.drawRoundedRect(graphics, x + (w - barW) * 0.5F, y + (h - barH) * 0.5F, barW, barH, 0.8F,
                AppleGlass.TEXT_MUTED.lerp(sync, press).multiplyAlpha(alpha));
    }

    @Override
    public float previewHeight() {
        return 64.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        float keySize = 20.0F;
        float gap = 2.0F;
        float totalW = keySize * 3.0F + gap * 2.0F;
        float mouseH = 18.0F;
        float spaceH = 12.0F;
        boolean mouseRow = showMouse.get();
        boolean cps = showCps.get();
        boolean spaceRow = showSpace.get();
        float totalH = keySize * 2.0F + gap + (mouseRow ? gap + mouseH : 0.0F) + (spaceRow ? gap + spaceH : 0.0F);
        float r = AppleGlass.RADIUS_SMALL;

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, totalW, totalH, 5.0F, 0.92F, () -> {
            Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
            drawKey(graphics, keySize + gap, 0.0F, keySize, keySize, r, "W", null, 0.85F, sync, alpha);
            float y2 = keySize + gap;
            drawKey(graphics, 0.0F, y2, keySize, keySize, r, "A", null, 0.0F, sync, alpha);
            drawKey(graphics, keySize + gap, y2, keySize, keySize, r, "S", null, 0.0F, sync, alpha);
            drawKey(graphics, (keySize + gap) * 2.0F, y2, keySize, keySize, r, "D", null, 0.0F, sync, alpha);

            float cursorY = y2 + keySize + gap;
            if (mouseRow) {
                float mw = (totalW - gap) * 0.5F;
                drawKey(graphics, 0.0F, cursorY, mw, mouseH, r, "LMB", cps ? "7 cps" : null, 0.0F, sync, alpha);
                drawKey(graphics, mw + gap, cursorY, mw, mouseH, r, "RMB", cps ? "0 cps" : null, 0.0F, sync, alpha);
                cursorY += mouseH + gap;
            }
            if (spaceRow) {
                drawSpaceKey(graphics, 0.0F, cursorY, totalW, spaceH, r, 0.0F, sync, alpha);
            }
        });
    }
}
