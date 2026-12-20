package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class AppleWatermark extends Module {
    private static final String OPT_USER = "Игрок";
    private static final String OPT_FPS = "FPS";
    private static final String OPT_PING = "Пинг";
    private static final String OPT_TIME = "Время";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final MultiModeSetting elements = addSetting(new MultiModeSetting(
            "Элементы",
            List.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME),
            Set.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME)
    ));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

    private float smoothWidth = -1.0F;
    private float smoothFps = 60.0F;

    public AppleWatermark() {
        super("Watermark", "Вотермарка в стиле Apple Liquid Glass", Category.DISPLAY);
        setEnabled(true);
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc)) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        GuiGraphicsExtractor graphics = event.graphics();

        smoothFps = AppleGlass.lerp(smoothFps, mc.getFps(), 5.0F, dt);
        int fps = Math.max(0, Math.round(smoothFps));
        int ping = AppleGlass.getPing(mc);
        String user = mc.player != null ? mc.player.getScoreboardName() : "Player";
        String timeStr = LocalTime.now().format(TIME_FMT);

        boolean showUser = elements.isEnabled(OPT_USER);
        boolean showFps = elements.isEnabled(OPT_FPS);
        boolean showPing = elements.isEnabled(OPT_PING);
        boolean showTime = elements.isEnabled(OPT_TIME);

        String brand = "Redux";
        float pillH = 20.0F;
        float radius = 10.0F;
        float padX = AppleGlass.PAD_CARD;
        float divGap = 6.0F;
        float iconGap = AppleGlass.GAP_INNER;

        float targetW = padX + AppleGlass.ICON_BOX + iconGap + AppleGlass.textWidth(brand, AppleGlass.TEXT_TITLE);
        if (showUser) {
            targetW += divGap * 2.0F + AppleGlass.ICON_BOX + iconGap + AppleGlass.textWidth(user, AppleGlass.TEXT_BODY);
        }
        if (showFps) {
            targetW += divGap * 2.0F + AppleGlass.ICON_BOX + iconGap + AppleGlass.textWidth(fps + " fps", AppleGlass.TEXT_BODY);
        }
        if (showPing) {
            targetW += divGap * 2.0F + AppleGlass.ICON_BOX + iconGap + AppleGlass.textWidth(ping + " ms", AppleGlass.TEXT_BODY);
        }
        if (showTime) {
            targetW += divGap * 2.0F + AppleGlass.ICON_BOX + iconGap + AppleGlass.textWidth(timeStr, AppleGlass.TEXT_BODY);
        }
        targetW += padX;

        smoothWidth = smoothWidth < 0.0F ? targetW : AppleGlass.lerp(smoothWidth, targetW, 12.0F, dt);

        float[] pos = HudDragManager.begin(graphics, "watermark", "Watermark", 8.0F, 8.0F, smoothWidth, pillH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            float cy = y + pillH * 0.5F;
            Color sync = AppleGlass.iconColor();

            AppleGlass.drawPill(graphics, x, y, smoothWidth, pillH, radius, 1.0F, strongFrost.get());

            float cx = x + padX;
            GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                    cx + AppleGlass.ICON_BOX * 0.5F, cy, 8.0F, sync);
            cx += AppleGlass.ICON_BOX + iconGap;
            AppleGlass.drawText(graphics, brand, cx, cy, AppleGlass.TEXT_TITLE, AppleGlass.TEXT_PRIMARY);
            cx += AppleGlass.textWidth(brand, AppleGlass.TEXT_TITLE);

            if (showUser) {
                cx = drawItem(graphics, cx, cy, divGap, iconGap, Fonts.ICONS2, AppleGlass.ICON_USER, user, sync);
            }
            if (showFps) {
                cx = drawItem(graphics, cx, cy, divGap, iconGap, Fonts.ICONS2, AppleGlass.ICON_MONITOR, fps + " fps", sync);
            }
            if (showPing) {
                cx = drawItem(graphics, cx, cy, divGap, iconGap, Fonts.ICONS2, AppleGlass.ICON_WIFI, ping + " ms", sync);
            }
            if (showTime) {
                drawItem(graphics, cx, cy, divGap, iconGap, Fonts.ICONS3, AppleGlass.ICON_CLOCK, timeStr, sync);
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private float drawItem(GuiGraphicsExtractor graphics, float x, float cy, float divGap, float iconGap,
                           MsdfFont font, String icon, String text, Color sync) {
        x += divGap;
        AppleGlass.drawDividerV(graphics, x, cy, 8.0F, 1.0F);
        x += divGap;
        AppleGlass.drawIcon(graphics, font, icon, x, cy, sync);
        x += AppleGlass.ICON_BOX + iconGap;
        AppleGlass.drawText(graphics, text, x, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_SECONDARY);
        return x + AppleGlass.textWidth(text, AppleGlass.TEXT_BODY);
    }
}
