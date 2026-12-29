package com.ion.redux.client.clickgui;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.Glyph;
import com.ion.redux.client.render.text.font.MsdfFont;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class GuiIcons {
    public static final String EYE = "X";
    public static final String SPARKLES = "\ue00e";
    public static final String FOLDER = "G";
    public static final String KEYBOARD = "D";
    public static final String GEAR = "U";
    public static final String SLIDERS = "n";
    public static final String SEARCH = "b";
    public static final String STAR = "c";
    public static final String PLAY = "R";
    public static final String CUBE = "Z";
    public static final String PALETTE = "V";
    public static final String STACK = "d";
    public static final String MODE_CIRCLE = "\ue004";

    public static final String ICONS2_ARROW_CIRCLE = "B";
    public static final String ICONS2_REFRESH = "D";
    public static final String ICONS2_CHECK = "i";
    public static final String ICONS2_LAYERS = "G";
    public static final String ICONS2_TILES = "m";

    public static final String ICONS3_SLIDERS = "D";

    public static final String REDUX = "R";

    private GuiIcons() {
    }

    public static void drawIcon(GuiGraphicsExtractor graphics, String icon,
                                float centerX, float centerY, float boxSize, Color color) {
        drawIcon(graphics, Fonts.ICONS, icon, centerX, centerY, boxSize, color);
    }

    public static void drawIcon(GuiGraphicsExtractor graphics, MsdfFont font, String icon,
                                float centerX, float centerY, float boxSize, Color color) {
        if (icon == null || icon.isEmpty() || boxSize <= 0.0F || color.alpha() <= 0) {
            return;
        }
        int cp = icon.codePointAt(0);
        Glyph glyph = font.glyph(cp);
        if (glyph == null || !glyph.visible()) {
            Render2DUtils.text(font, icon, centerX, centerY, boxSize)
                    .centered()
                    .color(color)
                    .render(graphics);
            return;
        }

        float maxDim = Math.max(0.55F, Math.max(glyph.width(), glyph.height()));
        float fontSize = boxSize / maxDim;
        float gx = (glyph.left() + glyph.right()) * 0.5F;
        float gy = (glyph.bottom() + glyph.top()) * 0.5F;
        float offsetX = (glyph.advance() * 0.5F - gx) * fontSize;
        float offsetY = (font.metrics().lineHeight() * 0.5F - (font.metrics().ascender() - gy)) * fontSize;

        Render2DUtils.text(font, icon, centerX + offsetX, centerY + offsetY, fontSize)
                .centered()
                .color(color)
                .render(graphics);
    }

    public static String forCategory(Category category) {
        return switch (category) {
            case COMBAT -> SPARKLES;
            case PLAYER -> EYE;
            case WORLD -> CUBE;
            case INTERFACE -> STACK;
            case MISC -> GEAR;
        };
    }
}
