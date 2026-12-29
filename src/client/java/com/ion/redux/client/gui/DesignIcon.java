package com.ion.redux.client.gui;

import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** MTSDF icon glyphs backed by {@code assets/redux/fonts/design_icons.{json,png}}. */
public enum DesignIcon {
    COMBAT("f"),
    MOVEMENT("m"),
    VISUALS("x"),
    PLAYER("n"),
    MISC("l"),
    SEARCH("p"),
    EXIT("g"),
    CHECK("d"),
    CLOSE("z"),
    ARROW("a"),
    WING("y"),
    SERVER("q"),
    FOOD("i"),
    TEAM("u"),
    TIMER("v"),
    USER("w"),
    CLOCK("e"),
    SCREEN("o"),
    SIGNAL("s"),
    STACK("t"),
    KEYBOARD("k"),
    BLADE("b"),
    BOLT("c"),
    SHIELD("r"),
    FLASK("h"),
    HEART("j");

    private static final String ARROW_UP = "A";

    private final String glyph;

    DesignIcon(String glyph) {
        this.glyph = glyph;
    }

    public void draw(GuiGraphicsExtractor g, float cx, float cy, float size, Color tint) {
        draw(g, cx, cy, size, tint, false);
    }

    public void draw(GuiGraphicsExtractor g, float cx, float cy, float size, Color tint, boolean flip) {
        if (size <= 0.0F || tint.alpha() <= 0) {
            return;
        }
        String text = flip && this == ARROW ? ARROW_UP : glyph;
        Render2DUtils.text(Fonts.DESIGN_ICONS, text, cx, cy, size)
                .centered()
                .color(tint)
                .render(g);
    }
}
