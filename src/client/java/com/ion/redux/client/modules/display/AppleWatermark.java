package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.gui.DesignIcon;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.MultiModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;

public class AppleWatermark extends Module implements HudPreviewable {
    public static final String STYLE_CLASSIC = "Классик";
    public static final String STYLE_SINGLE_LINE = "Одна строка";
    public static final String STYLE_MONO = "Моно";
    public static final String STYLE_BLOCK = "Блок";
    public static final String STYLE_GRAPHITE = "Графит";
    public static final String STYLE_STRIP = "Лента";
    public static final String STYLE_ISLAND = "Остров";

    private static final String ALIGN_FREE = "Свободно";
    private static final String ALIGN_LEFT = "Слева";
    private static final String ALIGN_CENTER = "По центру";
    private static final String ALIGN_RIGHT = "Справа";

    private static final String OPT_USER = "Игрок";
    private static final String OPT_FPS = "FPS";
    private static final String OPT_PING = "Пинг";
    private static final String OPT_TIME = "Время";
    private static final String OPT_COORDS = "Координаты";
    private static final String OPT_SERVER = "Сервер";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    static final float ROW1_H = 19.0F;
    static final float SINGLE_LINE_PADDING = MenuTheme.SPACE_2;
    private static final float ROW2_H = 19.0F;
    private static final float ROW_GAP = 2.0F;

    private static volatile AppleWatermark instance;
    private static long lastTick, lastTime;
    private static int tps = -1;
    private static int connection;
    private final BooleanSetting showTps = addSetting(new BooleanSetting("TPS", true));

    public static void trackTime(long tick) {
        int current = System.identityHashCode(Minecraft.getInstance().getConnection());
        long now = System.nanoTime();
        long elapsed = now - lastTime;
        if (current != connection || tick <= lastTick) tps = -1;
        else if (elapsed > 0) tps = Math.min(20, Math.round((tick - lastTick) * 1e9f / elapsed));
        lastTick = tick;
        lastTime = now;
        connection = current;
    }

    private static String tpsText() {
        return tps < 0 || System.nanoTime() - lastTime > 5000000000L
                || connection != System.identityHashCode(Minecraft.getInstance().getConnection()) ? "–" : Integer.toString(tps);
    }

    private final ModeSetting watermarkStyle = addSetting(new ModeSetting("Стиль", STYLE_CLASSIC,
            List.of(STYLE_CLASSIC, STYLE_SINGLE_LINE)));
    private final ModeSetting alignment = addSetting(new ModeSetting("Выравнивание", ALIGN_FREE,
            List.of(ALIGN_FREE, ALIGN_LEFT, ALIGN_CENTER, ALIGN_RIGHT)));
    private final MultiModeSetting elements = addSetting(new MultiModeSetting(
            "Элементы",
            List.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME, OPT_COORDS, OPT_SERVER),
            Set.of(OPT_USER, OPT_FPS, OPT_PING, OPT_TIME, OPT_SERVER)
    ));
    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting showBrand = addSetting(new BooleanSetting("Логотип", true));
    private final BooleanSetting showIcons = addSetting(new BooleanSetting("Иконки", true));
    private final BooleanSetting showDividers = addSetting(new BooleanSetting("Разделители", true));

    private float smoothW = -1.0F;
    private float smoothH = -1.0F;
    private float smoothRow1W = -1.0F;
    private float smoothRow2W = -1.0F;
    private float smoothFps = 60.0F;
    private float bottomEdgeY = 8.0F + ROW1_H + ROW_GAP + ROW2_H;

    private record WatermarkData(
            String user, int fps, int ping, String timeStr, String coordStr, String serverStr,
            boolean brand, boolean icons, boolean dividers,
            boolean showUser, boolean showFps, boolean showPing, boolean showTime,
            boolean showCoords, boolean showServer, boolean showTps
    ) {
        boolean hasIdentity() {
            return brand || showUser || showTime || showServer;
        }

        boolean hasStats() {
            return showCoords || showFps || showPing || showTps;
        }

        boolean hasRow1() { return brand || showUser || showFps || showPing || showTime; }
        boolean hasRow2() { return showCoords || showServer; }

        boolean isEmpty() {
            return !hasIdentity() && !hasStats();
        }
    }

    private record MetricTile(MsdfFont font, String icon, String label, String value) {}

    public AppleWatermark() {
        super("Watermark", "Вотермарка в стиле Apple Liquid Glass", Category.INTERFACE);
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
        String user = DiscordWatermarkProfile.displayName(mc, elements.isEnabled(OPT_USER));
        String timeStr = LocalTime.now().format(TIME_FMT);
        String coordStr = mc.player != null
                ? String.format(Locale.ROOT, "%d, %d, %d",
                        mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ())
                : "0, 64, 0";
        String serverStr = resolveServerName(mc);

        WatermarkData data = new WatermarkData(
                user, fps, ping, timeStr, coordStr, serverStr,
                showBrand.get(), showIcons.get(), showDividers.get(),
                elements.isEnabled(OPT_USER), elements.isEnabled(OPT_FPS), elements.isEnabled(OPT_PING),
                elements.isEnabled(OPT_TIME), elements.isEnabled(OPT_COORDS), elements.isEnabled(OPT_SERVER), showTps.get()
        );
        if (data.isEmpty()) {
            bottomEdgeY = 8.0F;
            return;
        }

        String style = watermarkStyle.get();
        float[] targetSize = computeBounds(style, data);
        if (style.equals(STYLE_CLASSIC)) {
            float targetR1 = data.hasIdentity() ? computeRow1Width(data) : 0.0F;
            float targetR2 = data.hasStats() ? computeRow2Width(data) : 0.0F;
            smoothRow1W = smoothRow1W < 0.0F ? targetR1 : AppleGlass.lerp(smoothRow1W, targetR1, 12.0F, dt);
            smoothRow2W = smoothRow2W < 0.0F ? targetR2 : AppleGlass.lerp(smoothRow2W, targetR2, 12.0F, dt);
            if (alignment.is(ALIGN_FREE)) {
                targetSize[0] = Math.max(data.hasIdentity() ? smoothRow1W : 0.0F, data.hasStats() ? smoothRow2W : 0.0F);
            }
        }

        smoothW = smoothW < 0.0F ? targetSize[0] : AppleGlass.lerp(smoothW, targetSize[0], 14.0F, dt);
        smoothH = smoothH < 0.0F ? targetSize[1] : AppleGlass.lerp(smoothH, targetSize[1], 14.0F, dt);

        float scale = scaleSetting.floatValue() * AppleGlass.hudScale();
        float boundW = style.equals(STYLE_CLASSIC) || style.equals(STYLE_SINGLE_LINE) ? targetSize[0] : smoothW;
        float boundH = style.equals(STYLE_CLASSIC) || style.equals(STYLE_SINGLE_LINE) ? targetSize[1] : smoothH;
        float scaledW = boundW * scale;
        float scaledH = boundH * scale;
        float dragRadius = switch (style) {
            case STYLE_GRAPHITE, STYLE_BLOCK -> AppleGlass.RADIUS_CONTROL;
            case STYLE_CLASSIC, STYLE_STRIP -> AppleGlass.RADIUS_SMALL;
            case STYLE_SINGLE_LINE -> MenuTheme.RADIUS_SMALL;
            default -> 10.0F;
        };

        float screenWidth = DisplayUtil.width();
        float margin = MenuTheme.SPACE_2 * AppleGlass.hudScale();
        float alignedX = switch (alignment.get()) {
            case ALIGN_LEFT -> margin;
            case ALIGN_CENTER -> Math.max(0.0F, (screenWidth - scaledW) * 0.5F);
            case ALIGN_RIGHT -> Math.max(margin, screenWidth - scaledW - margin);
            default -> Float.NaN;
        };
        float[] pos = HudDragManager.begin(graphics, "watermark", "Watermark",
                screenWidth / 2 - 468 * AppleGlass.hudScale(),
                DisplayUtil.height() / 2 - 258 * AppleGlass.hudScale(), scaledW, scaledH, dragRadius * scale, alignedX);
        try {
            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0], pos[1]);
            graphics.pose().scale(scale, scale);
            try {
                renderStyle(graphics, style, data, boundW, boundH, 1.0F);
            } finally {
                graphics.pose().popMatrix();
            }
            bottomEdgeY = pos[1] + scaledH;
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private float[] computeBounds(String style, WatermarkData d) {
        return switch (style) {
            case STYLE_SINGLE_LINE -> new float[]{singleLine(null, d, 0), ROW1_H};
            case STYLE_MONO -> new float[]{computeMonoWidth(d), ROW1_H};
            case STYLE_BLOCK -> computeBlockBounds(d);
            case STYLE_GRAPHITE -> computeGraphiteBounds(d);
            case STYLE_STRIP -> computeStripBounds(d);
            case STYLE_ISLAND -> computeIslandBounds(d);
            default -> {
                float r1 = d.hasIdentity() ? computeRow1Width(d) : 0.0F;
                float r2 = d.hasStats() ? computeRow2Width(d) : 0.0F;
                float h = (d.hasIdentity() ? ROW1_H : 0.0F) + (d.hasIdentity() && d.hasStats() ? ROW_GAP : 0.0F) + (d.hasStats() ? ROW2_H : 0.0F);
                yield new float[]{Math.max(r1, r2), h};
            }
        };
    }

    private void renderStyle(GuiGraphicsExtractor graphics, String style, WatermarkData d,
                             float boundW, float boundH, float alpha) {
        switch (style) {
            case STYLE_SINGLE_LINE -> {
                AppleGlass.drawCard(graphics, 0, 0, boundW, boundH, MenuTheme.RADIUS_SMALL, alpha, false);
                singleLine(graphics, d, alpha);
            }
            case STYLE_MONO -> renderMono(graphics, boundW, alpha, d);
            case STYLE_BLOCK -> renderBlock(graphics, alpha, d);
            case STYLE_GRAPHITE -> renderGraphite(graphics, boundW, boundH, alpha, d);
            case STYLE_STRIP -> renderStrip(graphics, boundW, alpha, d);
            case STYLE_ISLAND -> renderIsland(graphics, boundW, alpha, d);
            default -> renderClassicRows(graphics, boundW, alpha, d);
        }
    }


    private static float singleLine(GuiGraphicsExtractor graphics, WatermarkData d, float alpha) {
        List<MetricTile> items = new ArrayList<>();
        if (d.brand()) items.add(new MetricTile(Fonts.ICONS2, "", "Brand", "Redux"));
        if (d.showUser()) items.add(new MetricTile(Fonts.ICONS2, "", "User", d.user()));
        if (d.showFps()) items.add(new MetricTile(Fonts.ICONS2, "", "FPS", d.fps() + " fps"));
        if (d.showPing()) items.add(new MetricTile(Fonts.ICONS2, "", "Ping", d.ping() + " ms"));
        if (d.showTps()) items.add(new MetricTile(Fonts.ICONS2, "", "TPS", tpsText() + " tps"));
        if (d.showTime()) items.add(new MetricTile(Fonts.ICONS2, "", "Time", d.timeStr()));
        if (d.showCoords()) items.add(new MetricTile(Fonts.ICONS2, "", "XYZ", d.coordStr()));
        if (d.showServer()) items.add(new MetricTile(Fonts.ICONS2, "", "Server", d.serverStr()));

        float x = SINGLE_LINE_PADDING;
        float cy = ROW1_H / 2;
        for (int i = 0; i < items.size(); i++) {
            MetricTile item = items.get(i);
            if (i > 0) {
                if (graphics != null && d.dividers()) {
                    Render2DUtils.drawCircle(graphics, x + MenuTheme.SPACE_1, cy, 1.0F,
                            AppleGlass.textMuted().multiplyAlpha(alpha));
                }
                x += MenuTheme.SPACE_2;
            }
            if (d.icons()) {
                if (graphics != null) {
                    drawMetricIcon(graphics, item, x + MenuTheme.SPACE_1, cy, alpha);
                }
                x += MenuTheme.SPACE_3;
            }
            if (graphics != null) {
                AppleGlass.drawText(graphics, item.value(), x, cy, 6.5F,
                        AppleGlass.textPrimary().multiplyAlpha(alpha));
            }
            x += AppleGlass.textWidth(item.value(), 6.5F);
        }
        return x + SINGLE_LINE_PADDING;
    }

    // --- Shared helpers ---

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

    private static List<MetricTile> buildMetricItems(WatermarkData d, boolean includeRow2) {
        List<MetricTile> list = new ArrayList<>(6);
        if (d.showUser()) {
            list.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_USER, "User", d.user()));
        }
        if (d.showFps()) {
            list.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_MONITOR, "FPS", d.fps() + " fps"));
        }
        if (d.showPing()) {
            list.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_WIFI, "Ping", d.ping() + " ms"));
        }
        if (d.showTime()) {
            list.add(new MetricTile(Fonts.ICONS3, AppleGlass.ICON_CLOCK, "Time", d.timeStr()));
        }
        if (includeRow2) {
            if (d.showCoords()) {
                list.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_PIN, "XYZ", d.coordStr()));
            }
            if (d.showServer()) {
                list.add(new MetricTile(Fonts.ICONS3, AppleGlass.ICON_GLOBE, "Server", d.serverStr()));
            }
        }
        return list;
    }

    private static float metricRow(GuiGraphicsExtractor g, WatermarkData d, boolean first,
                                   float x, float y, float alpha) {
        List<MetricTile> tiles = new ArrayList<>();
        if (first) {
            if (d.brand()) tiles.add(new MetricTile(Fonts.ICONS2, "", "Brand", "Redux"));
            if (d.showUser()) tiles.add(new MetricTile(Fonts.ICONS2, "", "User", d.user()));
            if (d.showTime()) tiles.add(new MetricTile(Fonts.ICONS2, "", "Time", d.timeStr()));
            if (d.showServer()) tiles.add(new MetricTile(Fonts.ICONS2, "", "Server", d.serverStr()));
        } else {
            if (d.showFps()) tiles.add(new MetricTile(Fonts.ICONS2, "fps", "FPS", Integer.toString(d.fps())));
            if (d.showPing()) tiles.add(new MetricTile(Fonts.ICONS2, "ping", "Ping", Integer.toString(d.ping())));
            if (d.showTps()) tiles.add(new MetricTile(Fonts.ICONS2, "tps", "TPS", tpsText()));
            if (d.showCoords()) tiles.add(new MetricTile(Fonts.ICONS2, "", "XYZ", d.coordStr()));
        }
        float cursor = x;
        float h = first ? ROW1_H : ROW2_H;
        float gap = d.dividers() ? 2 : 0;
        for (MetricTile tile : tiles) {
            float valueW = AppleGlass.textWidth(tile.value(), 6.5f);
            float w = 14 + (d.icons() ? 10 : 0) + valueW
                    + (tile.icon().isEmpty() ? 0 : .5f + AppleGlass.textWidth(tile.icon(), 6.5f));
            if (g != null) {
                AppleGlass.drawCard(g, cursor, y, w, h, AppleGlass.RADIUS_SMALL, alpha, false);
                if (d.icons()) {
                    drawMetricIcon(g, tile, cursor + 10.5f, y + h / 2, alpha);
                }
                float tx = cursor + (d.icons() ? 17 : 7);
                AppleGlass.drawText(g, tile.value(), tx, y + h / 2, 6.5f, AppleGlass.textPrimary().multiplyAlpha(alpha));
                if (!tile.icon().isEmpty()) AppleGlass.drawText(g, tile.icon(), tx + valueW + .5f, y + h / 2,
                        6.5f, AppleGlass.textMuted().multiplyAlpha(alpha));
            }
            cursor += w + gap;
        }
        return Math.max(0, cursor - x - gap);
    }

    private static void drawMetricIcon(GuiGraphicsExtractor graphics, MetricTile tile,
                                       float x, float y, float alpha) {
        if (tile.label().equals("User") && DiscordWatermarkProfile.drawAvatar(graphics, x, y, alpha)) {
            return;
        }
        DesignIcon icon = switch (tile.label()) {
            case "Brand" -> DesignIcon.WING;
            case "User" -> DesignIcon.USER;
            case "Time" -> DesignIcon.CLOCK;
            case "Server" -> DesignIcon.SERVER;
            case "FPS" -> DesignIcon.SCREEN;
            case "Ping" -> DesignIcon.SIGNAL;
            default -> DesignIcon.STACK;
        };
        icon.draw(graphics, x, y, 7, AppleGlass.iconColor().multiplyAlpha(alpha));
    }

    private float computeRow1Width(WatermarkData d) { return metricRow(null, d, true, 0, 0, 0); }
    private float computeRow2Width(WatermarkData d) { return metricRow(null, d, false, 0, 0, 0); }

    private void renderClassicRows(GuiGraphicsExtractor graphics, float width, float alpha, WatermarkData data) {
        float rowFactor = switch (alignment.get()) {
            case ALIGN_CENTER -> 0.5F;
            case ALIGN_RIGHT -> 1.0F;
            default -> 0.0F;
        };
        if (data.hasIdentity()) {
            float x = rowFactor == 0 ? 0 : (width - computeRow1Width(data)) * rowFactor;
            metricRow(graphics, data, true, x, 0, alpha);
        }
        if (data.hasStats()) {
            float x = rowFactor == 0 ? 0 : (width - computeRow2Width(data)) * rowFactor;
            float y = data.hasIdentity() ? ROW1_H + ROW_GAP : 0;
            metricRow(graphics, data, false, x, y, alpha);
        }
    }

    private float computeMonoWidth(WatermarkData d) {
        float w = AppleGlass.PAD_CARD * 2.0F;
        boolean hasPrev = false;
        if (d.brand()) {
            w += itemWidth("Redux", AppleGlass.TEXT_TITLE, d.icons()) + 8.0F;
            hasPrev = true;
        }
        List<MetricTile> items = buildMetricItems(d, true);
        for (MetricTile item : items) {
            if (hasPrev) {
                w += sepWidth(d.dividers());
            }
            w += itemWidth(item.value(), AppleGlass.TEXT_BODY, d.icons());
            hasPrev = true;
        }
        return w;
    }

    private void renderMono(GuiGraphicsExtractor graphics, float width, float alpha, WatermarkData d) {
        AppleGlass.drawPill(graphics, 0.0F, 0.0F, width, ROW1_H, ROW1_H * 0.5F, alpha, false);
        float cy = ROW1_H * 0.5F;
        float cx = AppleGlass.PAD_CARD;
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
        boolean hasPrev = false;

        if (d.brand()) {
            if (d.icons()) {
                GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                        cx + AppleGlass.ICON_BOX * 0.5F, cy, 8.0F, sync);
                cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            }
            AppleGlass.drawText(graphics, "Redux", cx, cy, AppleGlass.TEXT_TITLE,
                    AppleGlass.textPrimary().multiplyAlpha(alpha));
            cx += AppleGlass.textWidth("Redux", AppleGlass.TEXT_TITLE) + 4.0F;
            Render2DUtils.drawCircle(graphics, cx + 1.5F, cy, 1.5F, sync);
            cx += 4.0F;
            hasPrev = true;
        }

        List<MetricTile> items = buildMetricItems(d, true);
        for (MetricTile item : items) {
            cx = drawItem(graphics, cx, cy, hasPrev, d.dividers(), d.icons(), item.font(), item.icon(), item.value(), sync, alpha);
            hasPrev = true;
        }
    }

    // --- 2. Block (split modular instrument tiles on 4px grid) ---

    private float[] computeBlockBounds(WatermarkData d) {
        float gap = AppleGlass.GAP_INNER;
        float r1w = 0.0F;
        int r1Count = 0;
        if (d.brand()) {
            r1w += AppleGlass.PAD_CARD * 2.0F + itemWidth("Redux", AppleGlass.TEXT_TITLE, d.icons());
            r1Count++;
        }
        List<MetricTile> row1 = buildMetricItems(d, false);
        for (MetricTile item : row1) {
            if (r1Count > 0) r1w += gap;
            r1w += 12.0F + itemWidth(item.value(), AppleGlass.TEXT_BODY, d.icons());
            r1Count++;
        }

        float r2w = 0.0F;
        int r2Count = 0;
        if (d.showCoords()) {
            r2w += 12.0F + itemWidth(d.coordStr(), AppleGlass.TEXT_BODY, d.icons());
            r2Count++;
        }
        if (d.showServer()) {
            if (r2Count > 0) r2w += gap;
            r2w += 12.0F + itemWidth(d.serverStr(), AppleGlass.TEXT_BODY, d.icons());
            r2Count++;
        }

        float h = (r1Count > 0 ? ROW1_H : 0.0F) + (r1Count > 0 && r2Count > 0 ? ROW_GAP : 0.0F) + (r2Count > 0 ? ROW2_H : 0.0F);
        return new float[]{Math.max(r1w, r2w), h};
    }

    private void renderBlock(GuiGraphicsExtractor graphics, float alpha, WatermarkData d) {
        float gap = AppleGlass.GAP_INNER;
        float tileR = AppleGlass.RADIUS_CONTROL;
        float smallR = AppleGlass.RADIUS_SMALL;
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);

        float cx = 0.0F;
        float cyY = 0.0F;
        boolean hasRow1 = false;

        if (d.brand()) {
            float tw = AppleGlass.PAD_CARD * 2.0F + itemWidth("Redux", AppleGlass.TEXT_TITLE, d.icons());
            AppleGlass.drawCard(graphics, cx, cyY, tw, ROW1_H, tileR, alpha, true);
            float midY = cyY + ROW1_H * 0.5F;
            float tx = cx + AppleGlass.PAD_CARD;
            if (d.icons()) {
                GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                        tx + AppleGlass.ICON_BOX * 0.5F, midY, 7.6F, sync);
                tx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            }
            AppleGlass.drawText(graphics, "Redux", tx, midY, AppleGlass.TEXT_TITLE,
                    AppleGlass.textPrimary().multiplyAlpha(alpha));
            cx += tw + gap;
            hasRow1 = true;
        }

        List<MetricTile> row1 = buildMetricItems(d, false);
        for (MetricTile item : row1) {
            float tw = 12.0F + itemWidth(item.value(), AppleGlass.TEXT_BODY, d.icons());
            AppleGlass.drawCard(graphics, cx, cyY, tw, ROW1_H, tileR, alpha, false);
            float midY = cyY + ROW1_H * 0.5F;
            float tx = cx + 6.0F;
            if (d.icons()) {
                AppleGlass.drawIcon(graphics, item.font(), item.icon(), tx, midY, sync);
                tx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
            }
            AppleGlass.drawText(graphics, item.value(), tx, midY, AppleGlass.TEXT_BODY,
                    AppleGlass.textSecondary().multiplyAlpha(alpha));
            cx += tw + gap;
            hasRow1 = true;
        }

        if (d.hasRow2()) {
            float rx = 0.0F;
            float ry = hasRow1 ? ROW1_H + ROW_GAP : 0.0F;
            float midY = ry + ROW2_H * 0.5F;
            if (d.showCoords()) {
                float tw = 12.0F + itemWidth(d.coordStr(), AppleGlass.TEXT_BODY, d.icons());
                AppleGlass.drawCard(graphics, rx, ry, tw, ROW2_H, smallR, alpha, false);
                float tx = rx + 6.0F;
                if (d.icons()) {
                    AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_PIN, tx, midY, sync);
                    tx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
                }
                AppleGlass.drawText(graphics, d.coordStr(), tx, midY, AppleGlass.TEXT_BODY,
                        AppleGlass.textSecondary().multiplyAlpha(alpha));
                rx += tw + gap;
            }
            if (d.showServer()) {
                float tw = 12.0F + itemWidth(d.serverStr(), AppleGlass.TEXT_BODY, d.icons());
                AppleGlass.drawCard(graphics, rx, ry, tw, ROW2_H, smallR, alpha, false);
                float tx = rx + 6.0F;
                if (d.icons()) {
                    AppleGlass.drawIcon(graphics, Fonts.ICONS3, AppleGlass.ICON_GLOBE, tx, midY, sync);
                    tx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
                }
                AppleGlass.drawText(graphics, d.serverStr(), tx, midY, AppleGlass.TEXT_BODY,
                        AppleGlass.textSecondary().multiplyAlpha(alpha));
            }
        }
    }

    // --- 3. Graphite (structured telemetry card with header + hairline + labeled columns) ---

    private float[] computeGraphiteBounds(WatermarkData d) {
        boolean hasHeader = d.brand() || d.showServer() || d.showTime();
        List<MetricTile> stats = buildGraphiteStats(d);
        boolean hasStats = !stats.isEmpty();

        float headerW = 0.0F;
        if (d.brand()) {
            headerW += itemWidth("Redux", AppleGlass.TEXT_TITLE, d.icons());
        }
        String rightMeta = graphiteRightMeta(d);
        if (!rightMeta.isEmpty()) {
            if (headerW > 0.0F) headerW += 16.0F;
            headerW += AppleGlass.textWidth(rightMeta, AppleGlass.TEXT_LABEL);
        }

        float statsW = 0.0F;
        for (int i = 0; i < stats.size(); i++) {
            MetricTile s = stats.get(i);
            float colW = Math.max(
                    AppleGlass.textWidth(s.label(), AppleGlass.TEXT_MICRO),
                    AppleGlass.textWidth(s.value(), AppleGlass.TEXT_BODY)
            );
            if (i > 0) statsW += 12.0F;
            statsW += colW;
        }

        float w = Math.max(headerW, statsW) + AppleGlass.PAD_CARD * 2.0F;
        float h = (hasHeader ? 16.0F : 0.0F)
                + (hasHeader && hasStats ? 1.0F : 0.0F)
                + (hasStats ? 24.0F : 0.0F)
                + 4.0F;
        return new float[]{Math.max(88.0F, w), Math.max(20.0F, h)};
    }

    private static List<MetricTile> buildGraphiteStats(WatermarkData d) {
        List<MetricTile> stats = new ArrayList<>(4);
        if (d.showUser()) stats.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_USER, "Игрок", d.user()));
        if (d.showFps()) stats.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_MONITOR, "FPS", String.valueOf(d.fps())));
        if (d.showPing()) stats.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_WIFI, "Пинг", d.ping() + " ms"));
        if (d.showCoords()) stats.add(new MetricTile(Fonts.ICONS2, AppleGlass.ICON_PIN, "XYZ", d.coordStr()));
        return stats;
    }

    private static String graphiteRightMeta(WatermarkData d) {
        if (d.showServer() && d.showTime()) {
            return d.serverStr() + "  " + d.timeStr();
        }
        if (d.showServer()) {
            return d.serverStr();
        }
        if (d.showTime()) {
            return d.timeStr();
        }
        return "";
    }

    private void renderGraphite(GuiGraphicsExtractor graphics, float width, float height, float alpha, WatermarkData d) {
        float padX = AppleGlass.PAD_CARD;
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
        AppleGlass.drawCard(graphics, 0.0F, 0.0F, width, height, AppleGlass.RADIUS_CONTROL, alpha, true);

        boolean hasHeader = d.brand() || d.showServer() || d.showTime();
        List<MetricTile> stats = buildGraphiteStats(d);
        boolean hasStats = !stats.isEmpty();

        float cursorY = 2.0F;
        if (hasHeader) {
            float headerCy = cursorY + 8.0F;
            float lx = padX;
            if (d.brand()) {
                if (d.icons()) {
                    GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                            lx + AppleGlass.ICON_BOX * 0.5F, headerCy, 7.6F, sync);
                    lx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
                }
                AppleGlass.drawText(graphics, "Redux", lx, headerCy, AppleGlass.TEXT_TITLE,
                        AppleGlass.textPrimary().multiplyAlpha(alpha));
            }
            String rightMeta = graphiteRightMeta(d);
            if (!rightMeta.isEmpty()) {
                AppleGlass.drawTextRight(graphics, rightMeta, width - padX, headerCy,
                        AppleGlass.TEXT_LABEL, AppleGlass.textMuted().multiplyAlpha(alpha));
            }
            cursorY += 16.0F;
        }

        if (hasHeader && hasStats) {
            AppleGlass.drawDividerH(graphics, padX, cursorY, width - padX * 2.0F, alpha);
            cursorY += 1.0F;
        }

        if (hasStats) {
            float colX = padX;
            float labelY = cursorY + 7.0F;
            float valY = cursorY + 16.0F;
            for (int i = 0; i < stats.size(); i++) {
                MetricTile s = stats.get(i);
                float colW = Math.max(
                        AppleGlass.textWidth(s.label(), AppleGlass.TEXT_MICRO),
                        AppleGlass.textWidth(s.value(), AppleGlass.TEXT_BODY)
                );
                if (i > 0 && d.dividers()) {
                    AppleGlass.drawDividerV(graphics, colX - 6.0F, cursorY + 12.0F, 14.0F, alpha);
                }
                AppleGlass.drawText(graphics, s.label(), colX, labelY, AppleGlass.TEXT_MICRO,
                        AppleGlass.textMuted().multiplyAlpha(alpha));
                AppleGlass.drawText(graphics, s.value(), colX, valY, AppleGlass.TEXT_BODY,
                        AppleGlass.textPrimary().multiplyAlpha(alpha));
                colX += colW + 12.0F;
            }
        }
    }

    // --- 4. Strip (minimal edge-keyed horizontal ribbon with geometric dot separators) ---

    private float[] computeStripBounds(WatermarkData d) {
        float w1 = computeStripLineWidth(d, true);
        float w2 = d.hasRow2() ? computeStripLineWidth(d, false) : 0.0F;
        float h = (d.hasRow1() ? 18.0F : 0.0F) + (d.hasRow1() && d.hasRow2() ? 4.0F : 0.0F) + (d.hasRow2() ? 16.0F : 0.0F);
        return new float[]{Math.max(w1, w2), h};
    }

    private float computeStripLineWidth(WatermarkData d, boolean firstRow) {
        float w = 10.0F + AppleGlass.PAD_CARD;
        boolean hasPrev = false;
        if (firstRow) {
            if (d.brand()) {
                w += AppleGlass.textWidth("Redux", AppleGlass.TEXT_TITLE);
                hasPrev = true;
            }
            List<MetricTile> items = buildMetricItems(d, false);
            for (MetricTile item : items) {
                if (hasPrev) w += d.dividers() ? 10.0F : 8.0F;
                w += AppleGlass.textWidth(item.value(), AppleGlass.TEXT_BODY);
                hasPrev = true;
            }
        } else {
            if (d.showCoords()) {
                w += AppleGlass.textWidth(d.coordStr(), AppleGlass.TEXT_LABEL);
                hasPrev = true;
            }
            if (d.showServer()) {
                if (hasPrev) w += d.dividers() ? 10.0F : 8.0F;
                w += AppleGlass.textWidth(d.serverStr(), AppleGlass.TEXT_LABEL);
            }
        }
        return hasPrev ? w : 0.0F;
    }

    private void renderStrip(GuiGraphicsExtractor graphics, float boundW, float alpha, WatermarkData d) {
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
        float y = 0.0F;
        if (d.hasRow1()) {
            float w = computeStripLineWidth(d, true);
            float h = 18.0F;
            AppleGlass.drawCard(graphics, 0.0F, y, w, h, AppleGlass.RADIUS_SMALL, alpha, false);
            Render2DUtils.drawRoundedRect(graphics, 4.0F, y + 4.0F, 1.5F, h - 8.0F, 0.75F, sync.multiplyAlpha(0.9F));
            float cy = y + h * 0.5F;
            float cx = 10.0F;
            boolean hasPrev = false;
            if (d.brand()) {
                AppleGlass.drawText(graphics, "Redux", cx, cy, AppleGlass.TEXT_TITLE,
                        AppleGlass.textPrimary().multiplyAlpha(alpha));
                cx += AppleGlass.textWidth("Redux", AppleGlass.TEXT_TITLE);
                hasPrev = true;
            }
            for (MetricTile item : buildMetricItems(d, false)) {
                cx = drawDotItem(graphics, cx, cy, hasPrev, d.dividers(), item.value(), AppleGlass.TEXT_BODY,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
                hasPrev = true;
            }
            y += h + 4.0F;
        }
        if (d.hasRow2()) {
            float w = computeStripLineWidth(d, false);
            float h = 16.0F;
            AppleGlass.drawCard(graphics, 0.0F, y, w, h, AppleGlass.RADIUS_SMALL, alpha, false);
            Render2DUtils.drawRoundedRect(graphics, 4.0F, y + 4.0F, 1.5F, h - 8.0F, 0.75F, sync.multiplyAlpha(0.9F));
            float cy = y + h * 0.5F;
            float cx = 10.0F;
            boolean hasPrev = false;
            if (d.showCoords()) {
                cx = drawDotItem(graphics, cx, cy, false, d.dividers(), d.coordStr(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
                hasPrev = true;
            }
            if (d.showServer()) {
                drawDotItem(graphics, cx, cy, hasPrev, d.dividers(), d.serverStr(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
            }
        }
    }

    // --- 5. Island (stacked header capsule + smaller centered subtitle pill) ---

    private float[] computeIslandBounds(WatermarkData d) {
        float topW = computeIslandTopWidth(d);
        float subW = computeIslandSubWidth(d);
        boolean hasTop = topW > 0.0F;
        boolean hasSub = subW > 0.0F;
        float h = (hasTop ? 20.0F : 0.0F) + (hasTop && hasSub ? 4.0F : 0.0F) + (hasSub ? 16.0F : 0.0F);
        return new float[]{Math.max(topW, subW), h};
    }

    private float computeIslandTopWidth(WatermarkData d) {
        float w = 0.0F;
        boolean hasPrev = false;
        if (d.brand()) {
            w += itemWidth("Redux", AppleGlass.TEXT_TITLE, d.icons());
            hasPrev = true;
        }
        if (d.showFps()) {
            if (hasPrev) w += sepWidth(d.dividers());
            w += itemWidth(d.fps() + " fps", AppleGlass.TEXT_BODY, d.icons());
            hasPrev = true;
        }
        if (d.showPing()) {
            if (hasPrev) w += sepWidth(d.dividers());
            w += itemWidth(d.ping() + " ms", AppleGlass.TEXT_BODY, d.icons());
            hasPrev = true;
        }
        return hasPrev ? w + AppleGlass.PAD_CARD * 2.0F : 0.0F;
    }

    private float computeIslandSubWidth(WatermarkData d) {
        float w = 0.0F;
        boolean hasPrev = false;
        if (d.showUser()) {
            w += AppleGlass.textWidth(d.user(), AppleGlass.TEXT_LABEL);
            hasPrev = true;
        }
        if (d.showTime()) {
            if (hasPrev) w += d.dividers() ? 10.0F : 8.0F;
            w += AppleGlass.textWidth(d.timeStr(), AppleGlass.TEXT_LABEL);
            hasPrev = true;
        }
        if (d.showCoords()) {
            if (hasPrev) w += d.dividers() ? 10.0F : 8.0F;
            w += AppleGlass.textWidth(d.coordStr(), AppleGlass.TEXT_LABEL);
            hasPrev = true;
        }
        if (d.showServer()) {
            if (hasPrev) w += d.dividers() ? 10.0F : 8.0F;
            w += AppleGlass.textWidth(d.serverStr(), AppleGlass.TEXT_LABEL);
            hasPrev = true;
        }
        return hasPrev ? w + 12.0F : 0.0F;
    }

    private void renderIsland(GuiGraphicsExtractor graphics, float boundW, float alpha, WatermarkData d) {
        Color sync = AppleGlass.iconColor().multiplyAlpha(alpha);
        float topW = computeIslandTopWidth(d);
        float subW = computeIslandSubWidth(d);
        float y = 0.0F;

        if (topW > 0.0F) {
            float tx = (boundW - topW) * 0.5F;
            AppleGlass.drawIsland(graphics, tx, y, topW, 20.0F, 10.0F, alpha, true);
            float cy = y + 10.0F;
            float cx = tx + AppleGlass.PAD_CARD;
            boolean hasPrev = false;
            if (d.brand()) {
                if (d.icons()) {
                    GuiIcons.drawIcon(graphics, Fonts.REDUX_ICON, AppleGlass.ICON_BRAND,
                            cx + AppleGlass.ICON_BOX * 0.5F, cy, 8.0F, sync);
                    cx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER;
                }
                AppleGlass.drawText(graphics, "Redux", cx, cy, AppleGlass.TEXT_TITLE,
                        AppleGlass.textPrimary().multiplyAlpha(alpha));
                cx += AppleGlass.textWidth("Redux", AppleGlass.TEXT_TITLE);
                hasPrev = true;
            }
            if (d.showFps()) {
                cx = drawItem(graphics, cx, cy, hasPrev, d.dividers(), d.icons(), Fonts.ICONS2, AppleGlass.ICON_MONITOR, d.fps() + " fps", sync, alpha);
                hasPrev = true;
            }
            if (d.showPing()) {
                drawItem(graphics, cx, cy, hasPrev, d.dividers(), d.icons(), Fonts.ICONS2, AppleGlass.ICON_WIFI, d.ping() + " ms", sync, alpha);
            }
            y += 24.0F;
        }

        if (subW > 0.0F) {
            float sx = (boundW - subW) * 0.5F;
            AppleGlass.drawPill(graphics, sx, y, subW, 16.0F, 8.0F, alpha, false);
            float cy = y + 8.0F;
            float cx = sx + 6.0F;
            boolean hasPrev = false;
            if (d.showUser()) {
                cx = drawDotItem(graphics, cx, cy, false, d.dividers(), d.user(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
                hasPrev = true;
            }
            if (d.showTime()) {
                cx = drawDotItem(graphics, cx, cy, hasPrev, d.dividers(), d.timeStr(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
                hasPrev = true;
            }
            if (d.showCoords()) {
                cx = drawDotItem(graphics, cx, cy, hasPrev, d.dividers(), d.coordStr(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
                hasPrev = true;
            }
            if (d.showServer()) {
                drawDotItem(graphics, cx, cy, hasPrev, d.dividers(), d.serverStr(), AppleGlass.TEXT_LABEL,
                        AppleGlass.textSecondary().multiplyAlpha(alpha), alpha);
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
        AppleGlass.drawText(graphics, text, x, cy, AppleGlass.TEXT_BODY, AppleGlass.textSecondary().multiplyAlpha(alpha));
        return x + AppleGlass.textWidth(text, AppleGlass.TEXT_BODY);
    }

    private float drawDotItem(GuiGraphicsExtractor graphics, float x, float cy, boolean withSep, boolean dividers,
                              String text, float size, Color color, float alpha) {
        if (withSep) {
            if (dividers) {
                Render2DUtils.drawCircle(graphics, x + 5.0F, cy, 1.0F,
                        AppleGlass.textMuted().multiplyAlpha(0.55F * alpha));
                x += 10.0F;
            } else {
                x += 8.0F;
            }
        }
        AppleGlass.drawText(graphics, text, x, cy, size, color);
        return x + AppleGlass.textWidth(text, size);
    }

    @Override
    public float previewHeight() {
        return 52.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        Minecraft mc = Minecraft.getInstance();
        String user = DiscordWatermarkProfile.displayName(mc, elements.isEnabled(OPT_USER));
        int ping = mc.player != null ? AppleGlass.getPing(mc) : 24;
        int fps = Math.max(0, mc.getFps() > 0 ? mc.getFps() : 144);
        String timeStr = LocalTime.now().format(TIME_FMT);
        String coordStr = mc.player != null
                ? String.format(Locale.ROOT, "%d, %d, %d",
                        mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ())
                : "128, 64, -42";
        String serverStr = mc.getCurrentServer() != null ? resolveServerName(mc) : "play.redux.gg";

        WatermarkData data = new WatermarkData(
                user, fps, ping, timeStr, coordStr, serverStr,
                showBrand.get(), showIcons.get(), showDividers.get(),
                elements.isEnabled(OPT_USER), elements.isEnabled(OPT_FPS), elements.isEnabled(OPT_PING),
                elements.isEnabled(OPT_TIME), elements.isEnabled(OPT_COORDS), elements.isEnabled(OPT_SERVER), showTps.get()
        );
        if (data.isEmpty()) {
            return;
        }

        String style = watermarkStyle.get();
        float[] bounds = computeBounds(style, data);

        HudPreviewable.withCenteredScale(graphics, x, y, width, height, bounds[0], bounds[1], 6.0F, 0.92F, () ->
                renderStyle(graphics, style, data, bounds[0], bounds[1], alpha));
    }
}
