package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.display.AppleGlass;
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

    public static final Color SURFACE_CONTROL = Color.rgba(255, 255, 255, 14);
    public static final Color SURFACE_CONTROL_HOVER = Color.rgba(255, 255, 255, 26);
    public static final Color SURFACE_CONTROL_ACTIVE = Color.rgba(255, 255, 255, 32);
    public static final Color SURFACE_CONTROL_DISABLED = Color.rgba(255, 255, 255, 7);
    public static final Color SURFACE_INPUT = Color.rgba(255, 255, 255, 14);
    public static final Color SURFACE_INPUT_FOCUS = Color.rgba(255, 255, 255, 24);
    public static final Color SURFACE_LIST = Color.rgba(0, 0, 0, 48);

    private static final Color MENU_GLASS_TINT = Color.rgba(0, 0, 0, 92);

    public static final Color PRIMARY_BG = Color.rgb(237, 237, 237);
    public static final Color PRIMARY_BG_HOVER = Color.rgb(255, 255, 255);
    public static final Color PRIMARY_TEXT = Color.rgb(20, 20, 21);

    public static final Color BORDER_SUBTLE = Color.rgba(237, 237, 237, 18);
    public static final Color BORDER_HOVER = Color.rgba(237, 237, 237, 26);
    public static final Color BORDER_DISABLED = Color.rgba(237, 237, 237, 10);

    public static final Color TEXT_PRIMARY = Color.rgb(237, 237, 237);
    public static final Color TEXT_SECONDARY = Color.rgb(161, 161, 166);
    public static final Color TEXT_MUTED = Color.rgb(133, 133, 139);
    public static final Color TEXT_DISABLED = Color.rgb(104, 104, 110);

    public static final Color DANGER = Color.rgb(229, 72, 77);
    public static final Color SUCCESS = Color.rgb(76, 195, 138);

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
        Render2DUtils.drawShadow(g, x, y, w, h, radius, 14.0F, 0.0F, 0.0F, 4.0F,
                GuiTheme.SHADOW_COLOR.multiplyAlpha(alpha * GuiTheme.SHADOW_OPACITY));
        boolean inWorld = net.minecraft.client.Minecraft.getInstance().level != null;
        Color tint = inWorld ? GuiTheme.WINDOW_COLOR : MENU_GLASS_TINT;
        Render2DUtils.blur(x, y, w, h)
                .radius(radius)
                .type(BlurType.KAWASE)
                .strength(strongFrost ? 4 : 3)
                .tint(tint)
                .alpha(alpha)
                .render(g);
    }

    public static void drawGlassPill(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                     float radius, float alpha, boolean strongFrost) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        drawGlassCard(g, x, y, w, h, radius, alpha, strongFrost);
    }

    public static void drawSurfacePanel(GuiGraphicsExtractor g, float x, float y, float w, float h,
                                        float radius, Color fill, Color border) {
        if (w <= 0.0F || h <= 0.0F || fill.alpha() <= 0) {
            return;
        }
        Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill);
    }

    public static void drawPrimaryButton(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                         String label, float activeProgress, float hover, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        float aClamped = Math.clamp(activeProgress, 0.0F, 1.0F);
        float hClamped = Math.clamp(hover, 0.0F, 1.0F);
        Color sync = GuiTheme.accentColor().withAlpha(255);
        Color activeFill = sync.lerp(sync.brighter(0.14F), hClamped * aClamped);
        Color fill = SURFACE_CONTROL_DISABLED.lerp(activeFill, aClamped);
        Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));

        if (!label.isEmpty()) {
            Color onPrimary = onAccentText(activeFill);
            Color textColor = TEXT_DISABLED.lerp(onPrimary, aClamped);
            Text.of(FONT, label, x + w * 0.5F, y + h * 0.5F, 7.0F)
                    .align(TextAlign.CENTER)
                    .verticalAlign(VerticalAlign.MIDDLE)
                    .color(textColor.multiplyAlpha(alpha))
                    .render(g);
        }
    }

    public static void drawButton(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                  String label, @Nullable MsdfFont iconFont, @Nullable String icon,
                                  float hover, boolean primary, boolean danger, boolean active, float alpha) {
        drawButton(g, x, y, w, h, radius, label, iconFont, icon, hover, primary, danger, active, false, alpha);
    }

    public static void drawButton(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius,
                                  String label, @Nullable MsdfFont iconFont, @Nullable String icon,
                                  float hover, boolean primary, boolean danger, boolean active,
                                  boolean centerContent, float alpha) {
        if (w <= 0.0F || h <= 0.0F || alpha <= 0.01F) {
            return;
        }
        float hClamped = Math.clamp(hover, 0.0F, 1.0F);
        Color sync = GuiTheme.accentColor().withAlpha(255);
        Color primaryFill = sync.lerp(sync.brighter(0.14F), hClamped);
        Color onPrimary = onAccentText(primaryFill);

        if (primary) {
            Color fill = active ? primaryFill : SURFACE_CONTROL_DISABLED;
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));
        } else if (danger) {
            Color fill = SURFACE_CONTROL.lerp(DANGER.withAlpha(38), hClamped);
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));
        } else {
            Color fill = active
                    ? SURFACE_CONTROL.lerp(SURFACE_CONTROL_HOVER, hClamped)
                    : SURFACE_CONTROL_DISABLED;
            Render2DUtils.drawRoundedRect(g, x, y, w, h, radius, fill.multiplyAlpha(alpha));
        }

        float cy = y + h * 0.5F;
        float fontSize = 7.0F;
        Color textColor;
        if (!active) {
            textColor = TEXT_DISABLED;
        } else if (primary) {
            textColor = onPrimary;
        } else if (danger) {
            textColor = TEXT_SECONDARY.lerp(Color.rgb(245, 168, 172), hClamped);
        } else {
            textColor = TEXT_SECONDARY.lerp(TEXT_PRIMARY, hClamped);
        }

        boolean hasIcon = iconFont != null && icon != null && !icon.isEmpty();
        if (hasIcon) {
            float iconSize = 8.0F;
            Color iconColor = !active ? TEXT_DISABLED
                    : (primary ? onPrimary
                    : (danger ? TEXT_MUTED.lerp(DANGER, hClamped)
                    : TEXT_MUTED.lerp(TEXT_PRIMARY, hClamped)));
            if (label.isEmpty()) {
                GuiIcons.drawIcon(g, iconFont, icon, x + w * 0.5F, cy, iconSize, iconColor.multiplyAlpha(alpha));
            } else if (centerContent) {
                float gap = 5.0F;
                float textW = textWidth(label, fontSize);
                float totalW = iconSize + gap + textW;
                float startX = x + (w - totalW) * 0.5F;
                GuiIcons.drawIcon(g, iconFont, icon, startX + iconSize * 0.5F, cy, iconSize,
                        iconColor.multiplyAlpha(alpha));
                Text.of(FONT, label, startX + iconSize + gap, cy, fontSize)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(textColor.multiplyAlpha(alpha))
                        .render(g);
            } else {
                GuiIcons.drawIcon(g, iconFont, icon, x + 12.0F, cy, iconSize, iconColor.multiplyAlpha(alpha));
                Text.of(FONT, label, x + 24.0F, cy, fontSize)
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

    private static Color onAccentText(Color bg) {
        float lum = 0.2126F * toLinear(bg.red())
                + 0.7152F * toLinear(bg.green())
                + 0.0722F * toLinear(bg.blue());
        float contrastDark = (lum + 0.05F) / (0.007F + 0.05F);
        float contrastLight = (0.84F + 0.05F) / (lum + 0.05F);
        return contrastDark >= contrastLight ? PRIMARY_TEXT : TEXT_PRIMARY;
    }

    private static float toLinear(int channel) {
        float c = channel / 255.0F;
        return c <= 0.03928F ? c / 12.92F : (float) Math.pow((c + 0.055F) / 1.055F, 2.4F);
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
