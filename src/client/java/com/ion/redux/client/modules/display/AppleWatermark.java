package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;

public class AppleWatermark extends Module implements HudPreviewable {
    private static final String OPT_USER = "Игрок";
    private static final String OPT_FPS = "FPS";
    private static final String OPT_PING = "Пинг";
    private static final String OPT_TIME = "Время";
    private static final String OPT_COORDS = "Координаты";
    private static final String OPT_SERVER = "Сервер";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private static final float ROW1_H = 20.0F;
    private static final float ROW2_H = 18.0F;
    private static final float ROW_GAP = 3.0F;

    private static volatile AppleWatermark instance;

    private final MultiModeSetting elements = addSetting(new MultiModeSetting(
            "Элементы",
            List.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME, OPT_COORDS, OPT_SERVER),
            Set.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME, OPT_COORDS, OPT_SERVER)
    ));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showBrand = addSetting(new BooleanSetting("Логотип", true));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting showDividers = addSetting(new BooleanSetting("Разделители", true));

    private float smoothRow1W = -1.0F;
    private float smoothRow2W = -1.0F;
    private float smoothFps = 60.0F;
    private float bottomEdgeY = 8.0F + ROW1_H + ROW_GAP + ROW2_H;

    public AppleWatermark() {
        super("Watermark", "Вотермарка в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static float getBottomEdgeY() {
        AppleWatermark mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return 8.0F;
        }
        return mod.bottomEdgeY;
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
        String coordStr = mc.player != null
                ? String.format(Locale.ROOT, "%d, %d, %d",
                        mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ())
                : "0, 64, 0";
        String serverStr = resolveServerName(mc);

        boolean brand = showBrand.get();
        boolean icons = showIcons.get();
        boolean dividers = showDividers.get();
        boolean showUser = elements.isEnabled(OPT_USER);
        boolean showFps = elements.isEnabled(OPT_FPS);
        boolean showPing = elements.isEnabled(OPT_PING);
        boolean showTime = elements.isEnabled(OPT_TIME);
        boolean showCoords = elements.isEnabled(OPT_COORDS);
        boolean showServer = elements.isEnabled(OPT_SERVER);
        boolean hasFirstRow = brand || showUser || showFps || showPing || showTime;
        boolean hasSecondRow = showCoords || showServer;
        if (!hasFirstRow && !hasSecondRow) {
            bottomEdgeY = 8.0F;
            return;
        }

        float scale = scaleSetting.floatValue();
        float targetRow1W = hasFirstRow ? computeRow1Width(user, fps, ping, timeStr, brand, icons, dividers, showUser, showFps, showPing, showTime) : 0.0F;
        float targetRow2W = hasSecondRow ? computeRow2Width(coordStr, serverStr, icons, dividers, showCoords, showServer) : 0.0F;

        smoothRow1W = smoothRow1W < 0.0F ? targetRow1W : AppleGlass.lerp(smoothRow1W, targetRow1W, 12.0F, dt);
        smoothRow2W = smoothRow2W < 0.0F ? targetRow2W : AppleGlass.lerp(smoothRow2W, targetRow2W, 12.0F, dt);

        float boundW = Math.max(hasFirstRow ? smoothRow1W : 0.0F, hasSecondRow ? smoothRow2W : 0.0F);
        float boundH = (hasFirstRow ? ROW1_H : 0.0F) + (hasFirstRow && hasSecondRow ? ROW_GAP : 0.0F) + (hasSecondRow ? ROW2_H : 0.0F);
        float scaledW = boundW * scale;
        float scaledH = boundH * scale;

        float[] pos = HudDragManager.begin(graphics, "watermark", "Watermark", 8.0F, 8.0F, scaledW, scaledH, 10.0F * scale);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                renderRows(graphics, 0.0F, 0.0F, hasFirstRow ? smoothRow1W : 0.0F, hasSecondRow ? smoothRow2W : 0.0F, 1.0F,
                        user, fps, ping, timeStr, coordStr, serverStr,
                        brand, icons, dividers, showUser, showFps, showPing, showTime, showCoords, showServer);
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static String resolveServerName(Minecraft mc) {
        ServerData serverData = mc.getCurrentServer();
        if (serverData != null) {
            if (serverData.ip != null && !serverData.ip.isBlank()) {
                return serverData.ip;
            }
            if (serverData.name != null && !serverData.name.isBlank()) {
                return serverData.name;
            }
        }
        if (mc.isLocalServer() || mc.hasSingleplayerServer()) {
            return "Singleplayer";
        }
        return mc.level != null ? "Multiplayer" : "Menu";
    }

    private static float sepWidth(boolean dividers) {
        return dividers ? 12.0F : 8.0F;
    }

    private static float itemWidth(String text, float size, boolean icons) {
        return (icons ? AppleGlass.ICON_BOX + AppleGlass.GAP_INNER : 0.0F) + AppleGlass.textWidth(text, size);
    }

    private float computeRow1Width(String user, int fps, int ping, String timeStr,
                                   boolean brand, boolean icons, boolean dividers,
                                   boolean showUser, boolean showFps, boolean showPing, boolean showTime) {
        float w = 0.0F;
        boolean hasPrev = false;
        if (brand) {
            w += itemWidth("Redux", AppleGlass.TEXT_TITLE, icons);
            hasPrev = true;
        }
        if (showUser) {
            if (hasPrev) w += sepWidth(dividers);
            w += itemWidth(user, AppleGlass.TEXT_BODY, icons);
            hasPrev = true;
        }
        if (showFps) {
            if (hasPrev) w += sepWidth(dividers);
            w += itemWidth(fps + " fps", AppleGlass.TEXT_BODY, icons);
            hasPrev = true;
        }
        if (showPing) {
            if (hasPrev) w += sepWidth(dividers);
            w += itemWidth(ping + " ms", AppleGlass.TEXT_BODY, icons);
            hasPrev = true;
        }
        if (showTime) {
            if (hasPrev) w += sepWidth(dividers);
            w += itemWidth(timeStr, AppleGlass.TEXT_BODY, icons);
        }
        return w + AppleGlass.PAD_CARD * 2.0F;
    }

    private float computeRow2Width(String coordStr, String serverStr,
                                   boolean icons, boolean dividers,
                                   boolean showCoords, boolean showServer) {
        float w = 0.0F;
        boolean hasPrev = false;
        if (showCoords) {
            w += itemWidth(coordStr, AppleGlass.TEXT_BODY, icons);
            hasPrev = true;
        }
        if (showServer) {
            if (hasPrev) w += sepWidth(dividers);
            w += itemWidth(serverStr, AppleGlass.TEXT_BODY, icons);
        }
        return w + AppleGlass.PAD_CARD * 2.0F;
    }

    private void renderRows(GuiGraphicsExtractor graphics, float x, float y, float row1W, float row2W, float alpha,
                            String user, int fps, int ping, String timeStr, String coordStr, String serverStr,
                            boolean brand, boolean icons, boolean dividers,
                            boolean showUser, boolean showFps, boolean showPing, boolean showTime,
                            boolean showCoords, boolean showServer) {
        float padX = AppleGlass.PAD_CARD;
        float iconGap = AppleGlass.GAP_INNER;
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
        float cursorY = y;

        if (row1W > 1.0F) {
            AppleGlass.drawPill(graphics, x, cursorY, row1W, ROW1_H, ROW1_H * 0.5F, alpha, false);
            float cy = cursorY + ROW1_H * 0.5F;
            float cx = x + padX;
            boolean hasPrev = false;
            if (brand) {
                if (icons) {
                    GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                            cx + AppleGlass.ICON_BOX * 0.5F, cy, 8.0F, sync);
                    cx += AppleGlass.ICON_BOX + iconGap;
                }
                AppleGlass.drawText(graphics, "Redux", cx, cy, AppleGlass.TEXT_TITLE,
                        AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));
                cx += AppleGlass.textWidth("Redux", AppleGlass.TEXT_TITLE);
                hasPrev = true;
            }
            if (showUser) {
                cx = drawItem(graphics, cx, cy, hasPrev, dividers, icons, Fonts.ICONS2, AppleGlass.ICON_USER, user, sync, alpha);
                hasPrev = true;
            }
            if (showFps) {
                cx = drawItem(graphics, cx, cy, hasPrev, dividers, icons, Fonts.ICONS2, AppleGlass.ICON_MONITOR, fps + " fps", sync, alpha);
                hasPrev = true;
            }
            if (showPing) {
                cx = drawItem(graphics, cx, cy, hasPrev, dividers, icons, Fonts.ICONS2, AppleGlass.ICON_WIFI, ping + " ms", sync, alpha);
                hasPrev = true;
            }
            if (showTime) {
                drawItem(graphics, cx, cy, hasPrev, dividers, icons, Fonts.ICONS3, AppleGlass.ICON_CLOCK, timeStr, sync, alpha);
            }
            cursorY += ROW1_H + ROW_GAP;
        }

        if (row2W > 1.0F) {
            AppleGlass.drawPill(graphics, x, cursorY, row2W, ROW2_H, ROW2_H * 0.5F, alpha, false);
            float cy = cursorY + ROW2_H * 0.5F;
            float rx = x + padX;
            boolean hasPrev = false;
            if (showCoords) {
                rx = drawItem(graphics, rx, cy, false, dividers, icons, Fonts.ICONS2, AppleGlass.ICON_PIN, coordStr, sync, alpha);
                hasPrev = true;
            }
            if (showServer) {
                drawItem(graphics, rx, cy, hasPrev, dividers, icons, Fonts.ICONS3, AppleGlass.ICON_GLOBE, serverStr, sync, alpha);
            }
        }
    }

    private float drawItem(GuiGraphicsExtractor graphics, float x, float cy, boolean withSep, boolean dividers,
                           boolean icons, MsdfFont font, String icon, String text, Color sync, float alpha) {
        if (withSep) {
            if (dividers) {
                x += 6.0F;
                AppleGlass.drawDividerV(graphics, x, cy, 8.0F, alpha);
                x += 6.0F;
            } else {
                x += 8.0F;
            }
        }
        if (icons) {
            AppleGlass.drawIcon(graphics, font, icon, x, cy, sync);
            x += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
        }
        AppleGlass.drawText(graphics, text, x, cy, AppleGlass.TEXT_BODY, AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));
        return x + AppleGlass.textWidth(text, AppleGlass.TEXT_BODY);
    }

    @Override
    public float previewHeight() {
        return 50.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        Minecraft mc = Minecraft.getInstance();
        String user = mc.player != null ? mc.player.getScoreboardName() : "Player";
        int ping = mc.player != null ? AppleGlass.getPing(mc) : 24;
        int fps = Math.max(0, mc.getFps() > 0 ? mc.getFps() : 144);
        String timeStr = LocalTime.now().format(TIME_FMT);
        String coordStr = mc.player != null
                ? String.format(Locale.ROOT, "%d, %d, %d",
                        mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ())
                : "128, 64, -42";
        String serverStr = mc.getCurrentServer() != null ? resolveServerName(mc) : "play.redux.gg";

        boolean brand = showBrand.get();
        boolean icons = showIcons.get();
        boolean dividers = showDividers.get();
        boolean showUser = elements.isEnabled(OPT_USER);
        boolean showFps = elements.isEnabled(OPT_FPS);
        boolean showPing = elements.isEnabled(OPT_PING);
        boolean showTime = elements.isEnabled(OPT_TIME);
        boolean showCoords = elements.isEnabled(OPT_COORDS);
        boolean showServer = elements.isEnabled(OPT_SERVER);
        boolean hasFirstRow = brand || showUser || showFps || showPing || showTime;
        boolean hasSecondRow = showCoords || showServer;
        if (!hasFirstRow && !hasSecondRow) {
            return;
        }

        float r1w = hasFirstRow ? computeRow1Width(user, fps, ping, timeStr, brand, icons, dividers, showUser, showFps, showPing, showTime) : 0.0F;
        float r2w = hasSecondRow ? computeRow2Width(coordStr, serverStr, icons, dividers, showCoords, showServer) : 0.0F;
        float boundW = Math.max(r1w, r2w);
        float boundH = (hasFirstRow ? ROW1_H : 0.0F) + (hasFirstRow && hasSecondRow ? ROW_GAP : 0.0F) + (hasSecondRow ? ROW2_H : 0.0F);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, boundW, boundH, 6.0F, 0.92F, () ->
                renderRows(graphics, 0.0F, 0.0F, r1w, r2w, alpha,
                        user, fps, ping, timeStr, coordStr, serverStr,
                        brand, icons, dividers, showUser, showFps, showPing, showTime, showCoords, showServer));
    }
}
