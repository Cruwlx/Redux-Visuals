package com.ion.redux.client.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ScriptRender2D {
    private ScriptRender2D() {
    }

    public static void execute(GuiGraphicsExtractor graphics, JsonArray commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        int scissorDepth = 0;
        try {
            for (int i = 0; i < commands.size(); i++) {
                JsonElement el = commands.get(i);
                if (!el.isJsonArray()) {
                    continue;
                }
                JsonArray cmd = el.getAsJsonArray();
                if (cmd.isEmpty()) {
                    continue;
                }
                String op = cmd.get(0).getAsString();
                switch (op) {
                    case "r" -> {
                        if (cmd.size() >= 6) {
                            Render2DUtils.drawRect(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), iv(cmd, 5));
                        }
                    }
                    case "rr" -> {
                        if (cmd.size() >= 7) {
                            Render2DUtils.drawRoundedRect(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), f(cmd, 5), iv(cmd, 6));
                        }
                    }
                    case "rrc" -> {
                        if (cmd.size() >= 10) {
                            Render2DUtils.drawRoundedRect(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4),
                                    f(cmd, 5), f(cmd, 6), f(cmd, 7), f(cmd, 8), iv(cmd, 9));
                        }
                    }
                    case "gr" -> {
                        if (cmd.size() >= 9) {
                            float x = f(cmd, 1), y = f(cmd, 2), w = f(cmd, 3), h = f(cmd, 4), r = f(cmd, 5);
                            int c1 = iv(cmd, 6), c2 = iv(cmd, 7);
                            boolean horiz = iv(cmd, 8) != 0;
                            if (horiz) {
                                Render2DUtils.drawRoundedRectHorizontal(graphics, x, y, w, h, r, c1, c2);
                            } else {
                                Render2DUtils.drawRoundedRectVertical(graphics, x, y, w, h, r, c1, c2);
                            }
                        }
                    }
                    case "gr4" -> {
                        if (cmd.size() >= 10) {
                            Render2DUtils.drawRoundedRectGradient(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4),
                                    f(cmd, 5), iv(cmd, 6), iv(cmd, 7), iv(cmd, 8), iv(cmd, 9));
                        }
                    }
                    case "o" -> {
                        if (cmd.size() >= 7) {
                            Render2DUtils.drawOutline(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), f(cmd, 5), iv(cmd, 6));
                        }
                    }
                    case "ro" -> {
                        if (cmd.size() >= 8) {
                            Render2DUtils.drawRoundedOutline(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4),
                                    f(cmd, 5), f(cmd, 6), iv(cmd, 7));
                        }
                    }
                    case "c" -> {
                        if (cmd.size() >= 5) {
                            Render2DUtils.drawCircle(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), iv(cmd, 4));
                        }
                    }
                    case "co" -> {
                        if (cmd.size() >= 6) {
                            Render2DUtils.drawCircleOutline(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), iv(cmd, 5));
                        }
                    }
                    case "a" -> {
                        if (cmd.size() >= 7) {
                            Render2DUtils.drawArc(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), f(cmd, 5), iv(cmd, 6));
                        }
                    }
                    case "l" -> {
                        if (cmd.size() >= 7) {
                            drawLine(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4), f(cmd, 5), iv(cmd, 6));
                        }
                    }
                    case "b" -> {
                        if (cmd.size() >= 8) {
                            Render2DUtils.blur(f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4))
                                    .radius(f(cmd, 5))
                                    .type(BlurType.KAWASE)
                                    .strength(Math.clamp(iv(cmd, 6), 1, 8))
                                    .tint(Color.of(iv(cmd, 7)))
                                    .render(graphics);
                        }
                    }
                    case "gl" -> {
                        if (cmd.size() >= 7) {
                            LiquidGlass.of(f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4))
                                    .radius(f(cmd, 5))
                                    .style(LiquidGlass.Style.CARD)
                                    .alpha(Math.clamp(f(cmd, 6), 0.0F, 1.0F))
                                    .render(graphics);
                        }
                    }
                    case "sh" -> {
                        if (cmd.size() >= 11) {
                            Render2DUtils.drawShadow(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4),
                                    f(cmd, 5), f(cmd, 6), f(cmd, 8), f(cmd, 9), f(cmd, 10), iv(cmd, 7));
                        }
                    }
                    case "t" -> {
                        if (cmd.size() >= 10) {
                            String txt = s(cmd, 1);
                            float x = f(cmd, 2), y = f(cmd, 3), size = f(cmd, 4);
                            int color = iv(cmd, 5);
                            MsdfFont font = resolveFont(s(cmd, 6));
                            TextAlign align = resolveAlign(s(cmd, 7));
                            VerticalAlign vAlign = resolveVAlign(s(cmd, 8));
                            float alpha = Math.clamp(f(cmd, 9), 0.0F, 1.0F);
                            if (size > 0.1F && alpha > 0.005F && !txt.isEmpty()) {
                                Text.of(font, txt, x, y, size)
                                        .color(color)
                                        .align(align)
                                        .verticalAlign(vAlign)
                                        .alpha(alpha)
                                        .render(graphics);
                            }
                        }
                    }
                    case "tg" -> {
                        if (cmd.size() >= 11) {
                            String txt = s(cmd, 1);
                            float x = f(cmd, 2), y = f(cmd, 3), size = f(cmd, 4);
                            int c1 = iv(cmd, 5), c2 = iv(cmd, 6);
                            boolean horiz = iv(cmd, 7) != 0;
                            MsdfFont font = resolveFont(s(cmd, 8));
                            TextAlign align = resolveAlign(s(cmd, 9));
                            VerticalAlign vAlign = resolveVAlign(s(cmd, 10));
                            if (size > 0.1F && !txt.isEmpty()) {
                                Text t = Text.of(font, txt, x, y, size).align(align).verticalAlign(vAlign);
                                if (horiz) {
                                    t.horizontalGradient(c1, c2);
                                } else {
                                    t.verticalGradient(c1, c2);
                                }
                                t.render(graphics);
                            }
                        }
                    }
                    case "hd" -> {
                        if (cmd.size() >= 5) {
                            Render2DUtils.drawRoundedHead(graphics, f(cmd, 1), f(cmd, 2), f(cmd, 3), f(cmd, 4));
                        }
                    }
                    case "sc" -> {
                        if (cmd.size() >= 5) {
                            int x0 = (int) Math.floor(f(cmd, 1));
                            int y0 = (int) Math.floor(f(cmd, 2));
                            int x1 = (int) Math.ceil(f(cmd, 1) + f(cmd, 3));
                            int y1 = (int) Math.ceil(f(cmd, 2) + f(cmd, 4));
                            graphics.enableScissor(x0, y0, Math.max(x0, x1), Math.max(y0, y1));
                            scissorDepth++;
                        }
                    }
                    case "scp" -> {
                        if (scissorDepth > 0) {
                            graphics.disableScissor();
                            scissorDepth--;
                        }
                    }
                    default -> {
                    }
                }
            }
        } finally {
            while (scissorDepth > 0) {
                graphics.disableScissor();
                scissorDepth--;
            }
        }
    }

    private static void drawLine(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2,
                                 float thickness, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01F || thickness <= 0.01F) {
            return;
        }
        float angle = (float) Math.atan2(dy, dx);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x1, y1);
            graphics.pose().rotate(angle);
            Render2DUtils.drawRoundedRect(graphics, 0.0F, -thickness * 0.5F, len, thickness, thickness * 0.5F, color);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private static MsdfFont resolveFont(String name) {
        if (name == null || name.isBlank()) {
            return Fonts.MEDIUM;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if ("manrope".equals(lower) || "manrope-medium".equals(lower)) {
            return Fonts.MANROPE_MEDIUM;
        }
        if (Fonts.has(lower)) {
            return Fonts.get(lower);
        }
        return Fonts.MEDIUM;
    }

    private static TextAlign resolveAlign(String align) {
        if (align == null) {
            return TextAlign.LEFT;
        }
        return switch (align.toLowerCase(Locale.ROOT)) {
            case "center", "middle", "c" -> TextAlign.CENTER;
            case "right", "r" -> TextAlign.RIGHT;
            default -> TextAlign.LEFT;
        };
    }

    private static VerticalAlign resolveVAlign(String valign) {
        if (valign == null) {
            return VerticalAlign.TOP;
        }
        return switch (valign.toLowerCase(Locale.ROOT)) {
            case "middle", "center", "m" -> VerticalAlign.MIDDLE;
            case "bottom", "b" -> VerticalAlign.BOTTOM;
            case "baseline" -> VerticalAlign.BASELINE;
            default -> VerticalAlign.TOP;
        };
    }

    private static float f(JsonArray arr, int idx) {
        return arr.get(idx).getAsFloat();
    }

    private static int iv(JsonArray arr, int idx) {
        return arr.get(idx).getAsInt();
    }

    private static String s(JsonArray arr, int idx) {
        return arr.get(idx).getAsString();
    }
}
