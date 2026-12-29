package com.ion.redux.client.modules.display;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import com.ion.redux.client.gui.MenuTheme;

import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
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
    public static final String ICON_GLOBE = "J";

    public static final Color TEXT_PRIMARY = Color.rgb(245, 246, 248);
    public static final Color TEXT_SECONDARY = Color.rgb(190, 194, 202);
    public static final Color TEXT_MUTED = Color.rgb(134, 139, 148);

    public static final Color HAIRLINE = Color.rgba(255, 255, 255, 18);
    public static final Color DIVIDER = Color.rgba(255, 255, 255, 22);
    public static final Color ROW_ALT = Color.rgba(255, 255, 255, 8);
    public static final Color SHADOW_SOFT = Color.rgba(0, 0, 0, 56);
    public static final Color SHADOW_CARD = Color.rgba(0, 0, 0, 72);
    public static final Color TRACK_BG = Color.rgba(255, 255, 255, 38);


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
        return GuiTheme.accentOnSurface();
    }

    public static Color accent() {
        return GuiTheme.accentOnSurface();
    }

    public static Color textPrimary() {
        return GuiTheme.textPrimary();
    }

    public static Color textSecondary() {
        return GuiTheme.textSecondary();
    }

    public static Color textMuted() {
        return GuiTheme.textMuted();
    }

    public static void drawPill(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                float radius, float alpha, boolean strongFrost) {
        drawHudPanel(graphics, x, y, w, h, radius, GuiTheme.panel(255), alpha);
    }

    static float hudScale() {
        return Math.min(com.ion.redux.client.render.DisplayUtil.width() / 960f,
                com.ion.redux.client.render.DisplayUtil.height() / 540f);
    }

    static void timerRing(GuiGraphicsExtractor g, float cx, float cy, float elapsed, Color color, float alpha) {
        Render2DUtils.drawArc(g, cx, cy, 2.5f, 1, 1, GuiTheme.trackBg().multiplyAlpha(alpha));
        Render2DUtils.drawArc(g, cx, cy, 2.5f, 1, Math.clamp(elapsed, 0f, 1f), color.multiplyAlpha(alpha));
    }

    static void drawItem(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, float x, float y, float size) {
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            g.pose().scale(size / 16);
            g.item(stack, 0, 0);
        } finally {
            g.pose().popMatrix();
        }
    }

    static final EquipmentSlot[] GEAR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    static void drawEquipment(GuiGraphicsExtractor g, LivingEntity entity, float x, float cy, float size) {
        if (size < 3) return;
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, cy - size / 2);
            g.pose().scale(size / 16);
            for (int i = 0; i < GEAR.length; i++) {
                var stack = entity.getItemBySlot(GEAR[i]);
                if (!stack.isEmpty()) g.item(stack, i * 22, 0);
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    public static void drawPanel(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                 float radius, Color tint, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) return;
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, radius, tint.withAlpha(255).multiplyAlpha(alpha));
    }

    static void drawHudPanel(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                             float radius, Color tint, float alpha) {
        float opacity = AppleStyle.hudOpacity();
        int strength = AppleStyle.hudBlur();
        Render2DUtils.blur(x, y, w, h).radius(radius)
                .type(BlurType.KAWASE).strength(strength)
                .tint(tint.withAlpha(204).multiplyAlpha(opacity))
                .alpha(alpha).render(graphics);
    }

    public static void drawCard(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                float radius, float alpha, boolean strongFrost) {
        drawHudPanel(graphics, x, y, w, h, radius, GuiTheme.panel(255), alpha);
    }

    public static void drawIsland(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                  float radius, float alpha, boolean strongFrost) {
        drawHudPanel(graphics, x, y, w, h, radius, GuiTheme.panel(255), alpha);
    }

    public static void drawAccentGlass(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                       float radius, float alpha) {
        Color fill = GuiTheme.panel(255).lerp(GuiTheme.accentColor(), 0.32F);
        drawPanel(graphics, x, y, w, h, radius, fill, alpha * AppleStyle.hudOpacity());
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
        Render2DUtils.drawRoundedRect(graphics, x, y, w, h, r, GuiTheme.trackBg().multiplyAlpha(alpha));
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
                GuiTheme.surfaceRow(false).multiplyAlpha(alpha));
        GuiIcons.drawIcon(graphics, iconFont, icon, x + size * 0.5F, y + size * 0.5F,
                size * 0.48F, iconColor().multiplyAlpha(alpha));
    }

    public static void drawDividerV(GuiGraphicsExtractor graphics, float x, float centerY, float height, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, centerY - height * 0.5F, 0.6F, height, 0.3F,
                GuiTheme.hairline().multiplyAlpha(alpha));
    }

    public static void drawDividerH(GuiGraphicsExtractor graphics, float x, float y, float width, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, x, y, width, 0.55F, 0.25F,
                GuiTheme.hairline().multiplyAlpha(alpha));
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
