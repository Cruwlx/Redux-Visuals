package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleKeystrokes extends Module {
    private static final long CPS_WINDOW_NANOS = 1_000_000_000L;
    private static final Deque<Long> LEFT_CLICKS = new ArrayDeque<>();
    private static final Deque<Long> RIGHT_CLICKS = new ArrayDeque<>();

    private final BooleanSetting showMouse = addSetting(new BooleanSetting("ЛКМ / ПКМ и CPS", true));
    private final BooleanSetting showSpace = addSetting(new BooleanSetting("Пробел", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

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
        boolean spaceRow = showSpace.get();

        float totalH = keySize * 2.0F + gap + (mouseRow ? gap + mouseH : 0.0F) + (spaceRow ? gap + spaceH : 0.0F);

        float[] pos = HudDragManager.begin(graphics, "keystrokes", "Keystrokes",
                8.0F, DisplayUtil.height() - totalH - 8.0F, totalW, totalH, AppleGlass.RADIUS_SMALL);
        try {
            float x = pos[0];
            float y = pos[1];
            Color sync = AppleGlass.iconColor();
            boolean frost = strongFrost.get();
            float r = AppleGlass.RADIUS_SMALL;

            drawKey(graphics, x + keySize + gap, y, keySize, keySize, r, "W", null, pressW, sync, frost);
            float y2 = y + keySize + gap;
            drawKey(graphics, x, y2, keySize, keySize, r, "A", null, pressA, sync, frost);
            drawKey(graphics, x + keySize + gap, y2, keySize, keySize, r, "S", null, pressS, sync, frost);
            drawKey(graphics, x + (keySize + gap) * 2.0F, y2, keySize, keySize, r, "D", null, pressD, sync, frost);

            float cursorY = y2 + keySize + gap;
            if (mouseRow) {
                float mw = (totalW - gap) * 0.5F;
                drawKey(graphics, x, cursorY, mw, mouseH, r, "LMB", getCps(LEFT_CLICKS) + " cps", pressLmb, sync, frost);
                drawKey(graphics, x + mw + gap, cursorY, mw, mouseH, r, "RMB", getCps(RIGHT_CLICKS) + " cps", pressRmb, sync, frost);
                cursorY += mouseH + gap;
            }
            if (spaceRow) {
                drawSpaceKey(graphics, x, cursorY, totalW, spaceH, r, pressSpace, sync, frost);
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void drawKey(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                         String label, String sub, float press, Color sync, boolean frost) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, 1.0F, frost);
        if (press > 0.01F) {
            AppleGlass.drawAccentGlass(graphics, x, y, w, h, radius, press * 0.9F);
        }
        Color textCol = AppleGlass.TEXT_SECONDARY.lerp(AppleGlass.TEXT_PRIMARY, press);
        float cx = x + w * 0.5F;
        if (sub == null) {
            AppleGlass.drawTextCentered(graphics, label, cx, y + h * 0.5F, AppleGlass.TEXT_TITLE, textCol);
        } else {
            AppleGlass.drawTextCentered(graphics, label, cx, y + h * 0.34F, AppleGlass.TEXT_LABEL, textCol);
            AppleGlass.drawTextCentered(graphics, sub, cx, y + h * 0.72F, AppleGlass.TEXT_MICRO,
                    AppleGlass.TEXT_MUTED.lerp(sync, press * 0.7F));
        }
    }

    private void drawSpaceKey(GuiGraphicsExtractor graphics, float x, float y, float w, float h, float radius,
                              float press, Color sync, boolean frost) {
        AppleGlass.drawCard(graphics, x, y, w, h, radius, 1.0F, frost);
        if (press > 0.01F) {
            AppleGlass.drawAccentGlass(graphics, x, y, w, h, radius, press * 0.9F);
        }
        float barW = 24.0F;
        float barH = 1.6F;
        Render2DUtils.drawRoundedRect(graphics, x + (w - barW) * 0.5F, y + (h - barH) * 0.5F, barW, barH, 0.8F,
                AppleGlass.TEXT_MUTED.lerp(sync, press));
    }
}
