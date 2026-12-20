package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
import com.ion.redux.client.modules.display.AppleStyle;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.blur.BlurType;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.Text;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.MsdfFont;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

public final class MenuTheme {
    public static final MsdfFont FONT = AppleGlass.FONT;

    public static final float SPACE_1 = 4.0F;
    public static final float SPACE_2 = 8.0F;
    public static final float SPACE_3 = 12.0F;
    public static final float SPACE_4 = 16.0F;
    public static final float SPACE_5 = 20.0F;
    public static final float SPACE_6 = 24.0F;
    public static final float SPACE_8 = 32.0F;

    public static final float RADIUS_WINDOW = 14.0F;
    public static final float RADIUS_CARD = 12.0F;
    public static final float RADIUS_BUTTON = 8.0F;
    public static final float RADIUS_SMALL = 6.0F;

    public static final Color SURFACE_CONTROL = Color.rgba(255, 255, 255, 11);
    public static final Color SURFACE_CONTROL_HOVER = Color.rgba(255, 255, 255, 22);
    public static final Color SURFACE_CONTROL_ACTIVE = Color.rgba(255, 255, 255, 30);
    public static final Color SURFACE_CONTROL_DISABLED = Color.rgba(16, 18, 22, 72);
    public static final Color SURFACE_INPUT = Color.rgba(10, 12, 16, 148);
    public static final Color SURFACE_LIST = Color.rgba(14, 16, 22, 112);

    public static final Color BORDER_SUBTLE = Color.rgba(255, 255, 255, 20);
    public static final Color BORDER_HOVER = Color.rgba(255, 255, 255, 42);
    public static final Color BORDER_DISABLED = Color.rgba(255, 255, 255, 10);

    public static final Color TEXT_PRIMARY = AppleGlass.TEXT_PRIMARY;
    public static final Color TEXT_SECONDARY = AppleGlass.TEXT_SECONDARY;
    public static final Color TEXT_MUTED = AppleGlass.TEXT_MUTED;
    public static final Color TEXT_DISABLED = Color.rgb(104, 109, 118);

    public static final Color DANGER = Color.rgb(232, 88, 96);
    public static final Color SUCCESS = Color.rgb(74, 200, 134);

    private MenuTheme() {
    }

    public static Color accent() {
        return AppleGlass.iconColor();
    }

    public static void drawGlassCard(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                     float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        if (AppleStyle.isNormal()) {
            drawBorderlessBlur(g, x, y, w, h, radius, alpha, strongFrost);
            return;
        }
        AppleGlass.drawCard(g, x, y, w, h, radius, alpha, strongFrost);
    }

    public static void drawGlassPill(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                     float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        if (AppleStyle.isNormal()) {
            drawBorderlessBlur(g, x, y, w, h, radius, alpha, strongFrost);
            return;
        }
        AppleGlass.drawPill(g, x, y, w, h, radius, alpha, strongFrost);
    }

    private static final Color MENU_BLUR_TINT = Color.rgba(14, 16, 24, 118);

    private static void drawBorderlessBlur(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                           float radius, float alpha, boolean strongFrost) {
        Render2DUtils.shadow(x, y + 2.0F, w, h)
                .radius(radius)
                .blur(12.0F)
                .color(GuiTheme.SHADOW_COLOR.multiplyAlpha(alpha * 0.62F))
                .render(g);

        Render2DUtils.blur(x, y, w, h)
                .radius(radius)
                .type(BlurType.KAWASE)
                .strength(strongFrost ? 4 : 3)
                .tint(MENU_BLUR_TINT)
                .alpha(alpha)
                .render(g);
    }

    public static void drawSurfacePanel(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                        float radius, Color fill, Color border) {
        if (w <= 0.0F || h <= 0.0F) {
            return;
        }
        Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill);
    }

    public static void drawButton(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                  String label, @Nullable MsdfFont iconFont, @Nullable String icon,
                                  float hover, boolean primary, boolean danger, boolean active, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        float hClamped = Math.clamp(hover, 0.0F, 1.0F);
        Color sync = accent();

        if (primary) {
            Color baseFill = sync.withAlpha(active ? 72 : 30).lerp(sync.withAlpha(118), hClamped);
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, baseFill.multiplyAlpha(alpha));
        } else if (danger) {
            Color fill = SURFACE_CONTROL.lerp(DANGER.withAlpha(56), hClamped);
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));
        } else {
            Color fill = active
                    ? SURFACE_CONTROL.lerp(SURFACE_CONTROL_HOVER, hClamped)
                    : SURFACE_CONTROL_DISABLED;
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));
        }

        float cy = y + h * 0.5F;
        float fontSize = Math.clamp(h * 0.34F, 6.2F, 7.6F);
        Color textColor;
        if (!active) {
            textColor = TEXT_DISABLED;
        } else if (primary) {
            textColor = TEXT_PRIMARY;
        } else if (danger) {
            textColor = TEXT_SECONDARY.lerp(Color.rgb(255, 198, 202), hClamped);
        } else {
            textColor = TEXT_SECONDARY.lerp(TEXT_PRIMARY, hClamped);
        }

        if (iconFont != null && icon != null && !icon.isEmpty()) {
            float iconSize = Math.clamp(h * 0.36F, 6.5F, 8.2F);
            Color iconColor = !active ? TEXT_DISABLED
                    : (primary ? TEXT_PRIMARY.lerp(sync, 0.22F)
                    : (danger ? TEXT_MUTED.lerp(DANGER, hClamped)
                    : TEXT_MUTED.lerp(sync, hClamped)));
            if (label.isEmpty()) {
                GuiIcons.drawIcon(g, iconFont, icon, x + w * 0.5F, cy, iconSize, iconColor.multiplyAlpha(alpha));
            } else {
                float textX = x + 10.0F;
                GuiIcons.drawIcon(g, iconFont, icon, textX + 4.5F, cy, iconSize, iconColor.multiplyAlpha(alpha));
                Text.of(FONT, label, textX + 15.0F, cy, fontSize)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(textColor.multiplyAlpha(alpha))
                        .render(g);
            }
        } else if (!label.isEmpty()) {
            Text.of(FONT, label, x + w * 0.5F, cy, fontSize)
                    .align(TextAlign.CENTER)
                    .verticalAlign(VerticalAlign.MIDDLE)
                    .color(textColor.multiplyAlpha(alpha))
                    .render(g);
        }
    }

    public static void drawCenteredText(GuiGraphicsExtractor g, String text, float cx, float cy,
                                        float size, Color color) {
        Text.of(FONT, text, cx, cy, size)
                .centered()
                .color(color)
                .render(g);
    }

    public static void drawLeftText(GuiGraphicsExtractor g, String text, float x, float cy,
                                    float size, Color color) {
        Text.of(FONT, text, x, cy, size)
                .align(TextAlign.LEFT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color)
                .render(g);
    }

    public static void drawRightText(GuiGraphicsExtractor g, String text, float rightX, float cy,
                                     float size, Color color) {
        Text.of(FONT, text, rightX, cy, size)
                .align(TextAlign.RIGHT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(color)
                .render(g);
    }

    public static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static float textWidth(String text, float size) {
        return FONT.width(text, size);
    }

    public static String sanitizeForMsdf(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            switch (cp) {
                case '\u00B7', '\u2022' -> sb.append('|');
                case '\u2013', '\u2014', '\u2212' -> sb.append('-');
                case '\u2026' -> sb.append("...");
                case '\u00AB', '\u00BB', '\u201C', '\u201D' -> sb.append('"');
                case '\u2018', '\u2019', '\'' -> {
                }
                case '\u00A0' -> sb.append(' ');
                default -> sb.appendCodePoint(cp);
            }
        }
        return sb.toString();
    }

    public static boolean canRenderWithMsdf(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp >= 32 && !FONT.has(cp)) {
                return false;
            }
        }
        return true;
    }

    public static String trimWithDots(String text, float size, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0.0F) {
            return "";
        }
        if (FONT.width(text, size) <= maxWidth) {
            return text;
        }
        float dotsW = FONT.width("...", size);
        String trimmed = FONT.trim(text, size, Math.max(0.0F, maxWidth - dotsW));
        return trimmed + "...";
    }
}
