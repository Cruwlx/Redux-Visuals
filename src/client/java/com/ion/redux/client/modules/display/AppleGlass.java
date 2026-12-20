package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.visuals.Ambience;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.glass.LiquidGlass;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

public final class AppleGlass {
    public static final MsdfFont FONT = Fonts.MANROPE_MEDIUM;

    public static final float PAD_CARD = 8.0F;
    public static final float PAD_COMPACT = 4.0F;
    public static final float GAP_INNER = 4.0F;
    public static final float GAP_OUTER = 8.0F;
    public static final float RADIUS_CARD = 12.0F;
    public static final float RADIUS_CONTROL = 8.0F;
    public static final float RADIUS_SMALL = 6.0F;
    public static final float BAR_HEIGHT = 4.0F;
    public static final float ROW_HEIGHT = 12.0F;

    public static final float TEXT_TITLE = 6.8F;
    public static final float TEXT_BODY = 6.2F;
    public static final float TEXT_LABEL = 5.6F;
    public static final float TEXT_MICRO = 4.8F;

    public static final float ICON_SIZE = 6.0F;
    public static final float ICON_BOX = 8.0F;

    public static final String ICON_BRAND = "R";
    public static final String ICON_MONITOR = "f";
    public static final String ICON_WIFI = "I";
    public static final String ICON_USER = "e";
    public static final String ICON_CALENDAR = "q";
    public static final String ICON_PIN = "H";
    public static final String ICON_SWORD = "b";
    public static final String ICON_SHIELD = "r";
    public static final String ICON_TROPHY = "t";
    public static final String ICON_SPARKLES = "d";
    public static final String ICON_LAYERS = "G";
    public static final String ICON_CUBE = "w";
    public static final String ICON_HEART = "7";
    public static final String ICON_FLAME = "\ue00c";
    public static final String ICON_CROWN = "2";
    public static final String ICON_HEART_PULSE = "Q";
    public static final String ICON_CLOCK = "N";
    public static final String ICON_SUN = "T";
    public static final String ICON_MOON = "8";
    public static final String ICON_CLOUD = "H";

    public static final Color TEXT_PRIMARY = Color.rgb(245, 246, 248);
    public static final Color TEXT_SECONDARY = Color.rgb(190, 194, 202);
    public static final Color TEXT_MUTED = Color.rgb(134, 139, 148);

    public static final Color HAIRLINE = Color.rgba(255, 255, 255, 18);
    public static final Color DIVIDER = Color.rgba(255, 255, 255, 22);
    public static final Color ROW_ALT = Color.rgba(255, 255, 255, 8);
    public static final Color SHADOW_SOFT = Color.rgba(0, 0, 0, 56);
    public static final Color SHADOW_CARD = Color.rgba(0, 0, 0, 72);
    public static final Color TRACK_BG = Color.rgba(255, 255, 255, 24);

    private static final Color GLASS_PILL_TL = Color.rgba(26, 28, 34, 80);
    private static final Color GLASS_PILL_BR = Color.rgba(16, 18, 22, 96);
    private static final Color GLASS_CARD_TL = Color.rgba(22, 24, 30, 94);
    private static final Color GLASS_CARD_BR = Color.rgba(14, 15, 19, 110);
    private static final Color GLASS_ISLAND_TL = Color.rgba(24, 26, 32, 86);
    private static final Color GLASS_ISLAND_BR = Color.rgba(15, 16, 20, 102);

    private static long lastFrameNanos = System.nanoTime();
    private static long lastUpdateFrameId = -1L;
    private static float frameDt = 0.016F;
    private static float elapsedSeconds;
    private static long frameCounter;

    private AppleGlass() {
    }

    public static float beginFrame() {
        long now = System.nanoTime();
        long bucket = now / 4_000_000L;
        if (bucket != lastUpdateFrameId) {
            lastUpdateFrameId = bucket;
            frameDt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
            lastFrameNanos = now;
            elapsedSeconds += frameDt;
            frameCounter++;
            GuiTheme.update(frameDt);
            HudDragManager.updateFrame(frameDt);
        }
        return frameDt;
    }

    public static float dt() {
        return frameDt;
    }

    public static float time() {
        return elapsedSeconds;
    }

    public static long frame() {
        return frameCounter;
    }

    public static Color iconColor() {
        return Ambience.getSyncColor();
    }

    public static Color accent() {
        return Ambience.getSyncColor();
    }

    public static void drawPill(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        if (AppleStyle.isNormal()) {
            drawGuiBlurBox(graphics, x, y, w, h, radius, alpha, strongFrost);
            return;
        }
        Render2DUtils.shadow(x, y + 1.5F, w, h)
                .radius(radius)
                .blur(8.0F)
                .color(SHADOW_SOFT.multiplyAlpha(alpha))
                .render(graphics);

        Color tl = strongFrost ? GLASS_PILL_TL.withAlpha(114) : GLASS_PILL_TL;
        Color br = strongFrost ? GLASS_PILL_BR.withAlpha(128) : GLASS_PILL_BR;
        LiquidGlass.of(x, y, w, h)
                .radius(radius)
                .style(LiquidGlass.Style.PILL)
                .strongFrost(strongFrost)
                .blurStrength(strongFrost ? 3 : 2)
                .gradient(tl, br)
                .alpha(alpha)
                .render(graphics);
    }

    public static void drawCard(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        if (AppleStyle.isNormal()) {
            drawGuiBlurBox(graphics, x, y, w, h, radius, alpha, strongFrost);
            return;
        }
        Render2DUtils.shadow(x, y + 2.0F, w, h)
                .radius(radius)
                .blur(10.0F)
                .color(SHADOW_CARD.multiplyAlpha(alpha))
                .render(graphics);

        Color tl = strongFrost ? GLASS_CARD_TL.withAlpha(128) : GLASS_CARD_TL;
        Color br = strongFrost ? GLASS_CARD_BR.withAlpha(142) : GLASS_CARD_BR;
        LiquidGlass.of(x, y, w, h)
                .radius(radius)
                .style(LiquidGlass.Style.CARD)
                .strongFrost(strongFrost)
                .blurStrength(strongFrost ? 3 : 2)
                .gradient(tl, br)
                .alpha(alpha)
                .render(graphics);
    }

    public static void drawIsland(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                  float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        if (AppleStyle.isNormal()) {
            drawGuiBlurBox(graphics, x, y, w, h, radius, alpha, strongFrost);
            return;
        }
        Render2DUtils.shadow(x, y + 1.5F, w, h)
                .radius(radius)
                .blur(10.0F)
                .color(SHADOW_CARD.multiplyAlpha(alpha * 0.9F))
                .render(graphics);

        Color tl = strongFrost ? GLASS_ISLAND_TL.withAlpha(120) : GLASS_ISLAND_TL;
        Color br = strongFrost ? GLASS_ISLAND_BR.withAlpha(134) : GLASS_ISLAND_BR;
        LiquidGlass.of(x, y, w, h)
                .radius(radius)
                .style(LiquidGlass.Style.ISLAND)
                .strongFrost(strongFrost)
                .blurStrength(strongFrost ? 3 : 2)
                .gradient(tl, br)
                .alpha(alpha)
                .render(graphics);
    }

    private static void drawGuiBlurBox(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                       float radius, float alpha, boolean strongFrost) {
        Render2DUtils.shadow(x, y + 1.5F, w, h)
                .radius(radius)
                .blur(10.0F)
                .color(GuiTheme.SHADOW_COLOR.multiplyAlpha(alpha * 0.72F))
                .render(graphics);

        Render2DUtils.blur(x, y, w, h)
                .radius(radius)
                .type(BlurType.KAWASE)
                .strength(strongFrost ? 5 : 4)
                .tint(GuiTheme.WINDOW_COLOR)
                .alpha(alpha)
                .render(graphics);

        Render2DUtils.drawRoundedOutline(graphics, x, y, w, h, radius, 0.5F,
                HAIRLINE.multiplyAlpha(alpha));
    }

    public static void drawAccentGlass(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                       float radius, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        Color sync = iconColor();
        if (AppleStyle.isNormal()) {
            Render2DUtils.drawRoundedRect(graphics, x, y, w, h, radius,
                    Color.rgba(255, 255, 255, 18).lerp(sync.withAlpha(52), 0.32F).multiplyAlpha(alpha));
            Render2DUtils.drawRoundedOutline(graphics, x, y, w, h, radius, 0.5F,
                    Color.rgba(255, 255, 255, 32).lerp(sync.withAlpha(76), 0.32F).multiplyAlpha(alpha));
            return;
        }
        Color tl = Color.rgb(255, 255, 255).lerp(sync, 0.30F).withAlpha(58);
        Color br = sync.withAlpha(42);

        LiquidGlass.of(x, y, w, h)
                .radius(radius)
                .style(LiquidGlass.Style.ACCENT)
                .blurStrength(2)
                .gradient(tl, br)
                .alpha(alpha)
                .render(graphics);

        Render2DUtils.drawRoundedOutline(graphics, x, y, w, h, radius, 0.5F,
                Color.rgba(255, 255, 255, 38).lerp(sync.withAlpha(72), 0.32F).multiplyAlpha(alpha));
    }

    public static void drawProgressBar(GuiGraphicsExtractor graphics, float x, float y, float w,
                                       float progress, Color fillColor, float alpha) {
        drawProgressBar(graphics, x, y, w, BAR_HEIGHT, progress, fillColor, alpha);
    }

    public static void drawProgressBar(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                       float progress, Color fillColor, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        float r = h * 0.5F;
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, r, TRACK_BG.multiplyAlpha(alpha));
        float fill = Math.clamp(progress, 0.0F, 1.0F);
        float fw = w * fill;
        if (fw > 0.75F) {
            Render2DUtils.drawRoundedRect(graphics, x, y, fw, h, Math.min(r, fw * 0.5F), fillColor.multiplyAlpha(alpha));
        }
    }

    public static void drawIcon(GuiGraphicsExtractor graphics, MsdfFont font, String icon,
                                float boxLeftX, float centerY, Color color) {
        GuiIcons.drawIcon(graphics, font, icon, boxLeftX + ICON_BOX * 0.5F, centerY, ICON_SIZE, color);
    }

    public static void drawIconSlot(GuiGraphicsExtractor graphics, MsdfFont iconFont, String icon,
                                    float x, float y, float size, float radius, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, y, size, size, radius,
                Color.rgba(255, 255, 255, 14).multiplyAlpha(alpha));
        Render2DUtils.drawRoundedOutline(graphics, x, y, size, size, radius, 0.5F,
                HAIRLINE.multiplyAlpha(alpha));
        GuiIcons.drawIcon(graphics, iconFont, icon, x + size * 0.5F, y + size * 0.5F,
                size * 0.48F, iconColor().multiplyAlpha(alpha));
    }

    public static void drawDividerV(GuiGraphicsExtractor graphics, float x, float centerY, float height, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, centerY - height * 0.5F, 0.6F, height, 0.3F, DIVIDER.multiplyAlpha(alpha));
    }

    public static void drawDividerH(GuiGraphicsExtractor graphics, float x, float y, float width, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, y, width, 0.55F, 0.25F, DIVIDER.multiplyAlpha(alpha));
    }

    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y, float size, Color color) {
        Text.of(FONT, MenuTheme.sanitizeForMsdf(text), x, y, size)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color)
                .render(graphics);
    }

    public static void drawTextRight(GuiGraphicsExtractor graphics, String text, float rightX, float y, float size, Color color) {
        Text.of(FONT, MenuTheme.sanitizeForMsdf(text), rightX, y, size)
                .align(TextAlign.RIGHT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color)
                .render(graphics);
    }

    public static void drawTextCentered(GuiGraphicsExtractor graphics, String text, float cx, float cy, float size, Color color) {
        Text.of(FONT, MenuTheme.sanitizeForMsdf(text), cx, cy, size)
                .centered()
                .color(color)
                .render(graphics);
    }

    public static float textWidth(String text, float size) {
        return FONT.width(MenuTheme.sanitizeForMsdf(text), size);
    }

    public static String formatHp(float value) {
        float rounded = Math.round(value * 10.0F) / 10.0F;
        if (Math.abs(rounded - Math.round(rounded)) < 0.05F) {
            return String.valueOf(Math.round(rounded));
        }
        return String.format(Locale.ROOT, "%.1f", rounded);
    }

    public static float lerp(float current, float target, float speed, float dt) {
        float t = 1.0F - (float) Math.exp(-speed * Math.max(dt, 0.0F));
        return current + (target - current) * t;
    }

    public static float easeOutCubic(float t) {
        float c = Math.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - c;
        return 1.0F - inv * inv * inv;
    }

    public static int getPing(Minecraft mc) {
        ClientPacketListener conn = mc.getConnection();
        if (conn == null || mc.player == null) {
            return 0;
        }
        PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
        return info != null ? Math.max(0, info.getLatency()) : 0;
    }

    public static boolean isHudHidden(Minecraft mc) {
        return mc.player == null || mc.level == null || mc.gui.hud.isHidden();
    }
}
