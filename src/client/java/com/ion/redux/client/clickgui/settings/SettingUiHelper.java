package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class SettingUiHelper {
    public static final float TEXT_SIZE = 6.5F;
    static final float PAD_X = 6.0F;

    private SettingUiHelper() {
    }

    static float textWidth(String text) {
        return MenuTheme.textWidth(MenuTheme.sanitizeForMsdf(text), TEXT_SIZE);
    }

    /** Horizontal smooth marquee for labels that overflow their box (no ellipsis). */
    public static final class ScrollState {
        private String lastText = "";
        private float timer;
        private float offset;

        public void draw(GuiGraphicsExtractor graphics, String rawText,
                         float x, float clipTop, float maxWidth, float clipH,
                         float centerY, float size, Color color, TextAlign align, float dt) {
            String text = MenuTheme.sanitizeForMsdf(rawText);
            if (text.isEmpty() || maxWidth <= 1.0F) {
                return;
            }
            if (!text.equals(lastText)) {
                lastText = text;
                timer = 0.0F;
                offset = 0.0F;
            }
            float fullWidth = MenuTheme.textWidth(text, size);
            float overflow = Math.max(0.0F, fullWidth - maxWidth);
            if (overflow <= 0.5F) {
                timer = 0.0F;
                offset = 0.0F;
                float tx = switch (align) {
                    case CENTER -> x + maxWidth * 0.5F;
                    case RIGHT -> x + maxWidth;
                    case LEFT -> x;
                };
                Render2DUtils.text(MenuTheme.FONT, text, tx, centerY, size)
                        .align(align)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(color)
                        .render(graphics);
                return;
            }

            timer += Math.max(0.0F, dt);
            float speed = 18.0F;
            float travel = Math.max(0.75F, overflow / speed);
            float pauseStart = 0.65F;
            float pauseEnd = 0.75F;
            float cycle = pauseStart + travel + pauseEnd + travel;
            float t = timer % cycle;
            float target;
            if (t <= pauseStart) {
                target = 0.0F;
            } else if (t <= pauseStart + travel) {
                target = overflow * easeInOut((t - pauseStart) / travel);
            } else if (t <= pauseStart + travel + pauseEnd) {
                target = overflow;
            } else {
                target = overflow * (1.0F - easeInOut((t - pauseStart - travel - pauseEnd) / travel));
            }
            offset += (target - offset) * Math.min(1.0F, Math.max(0.0F, dt) * 12.0F);

            int x0 = (int) Math.floor(x);
            int y0 = (int) Math.floor(clipTop);
            int x1 = (int) Math.ceil(x + maxWidth);
            int y1 = (int) Math.ceil(clipTop + clipH);
            if (x1 > x0 && y1 > y0) {
                graphics.enableScissor(x0, y0, x1, y1);
                try {
                    Render2DUtils.text(MenuTheme.FONT, text, x - offset, centerY, size)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(color)
                            .render(graphics);
                } finally {
                    graphics.disableScissor();
                }
            }
        }

        private static float easeInOut(float t) {
            float c = Math.clamp(t, 0.0F, 1.0F);
            return c * c * (3.0F - 2.0F * c);
        }
    }

    static final class ChipGrid {
        private static final float CHIP_HEIGHT = 13.0F;
        private static final float CHIP_GAP_X = 2.5F;
        private static final float CHIP_GAP_Y = 2.5F;
        private static final float CHIP_PAD_X = 4.5F;
        private static final float CHIP_RADIUS = 3.5F;
        private static final float BODY_TOP_PAD = 1.0F;
        private static final float BODY_BOTTOM_PAD = 3.5F;

        private record ChipLayout(String label, float relX, float relY, float chipW, float animProgress) {
        }

        private float cachedBodyHeight;
        private final List<ChipLayout> chips = new ArrayList<>();
        private final Map<String, Float> animStates = new HashMap<>();
        private final Map<String, Float> hoverStates = new HashMap<>();
        private final Map<String, ScrollState> scrollStates = new HashMap<>();
        private boolean initialized;

        void updateLayout(float componentWidth, float padX, List<String> options,
                          Predicate<String> isActive, float dt) {
            float w = componentWidth > 0.0F ? componentWidth : 103.0F;
            if (!initialized) {
                for (int i = 0; i < options.size(); i++) {
                    String opt = options.get(i);
                    animStates.put(opt, isActive.test(opt) ? 1.0F : 0.0F);
                }
                initialized = true;
            } else if (dt > 0.0F) {
                float speed = Math.min(1.0F, dt * 12.0F);
                for (int i = 0; i < options.size(); i++) {
                    String opt = options.get(i);
                    float target = isActive.test(opt) ? 1.0F : 0.0F;
                    float cur = animStates.getOrDefault(opt, target);
                    animStates.put(opt, cur + (target - cur) * speed);
                }
            }

            chips.clear();
            float maxInnerW = Math.max(24.0F, w - padX * 2.0F);
            float cx = 0.0F;
            float cy = BODY_TOP_PAD;
            for (int i = 0; i < options.size(); i++) {
                String option = options.get(i);
                float anim = animStates.getOrDefault(option, isActive.test(option) ? 1.0F : 0.0F);
                float chipW = Math.min(maxInnerW, textWidth(option) + CHIP_PAD_X * 2.0F);
                if (cx > 0.0F && cx + chipW > maxInnerW) {
                    cx = 0.0F;
                    cy += CHIP_HEIGHT + CHIP_GAP_Y;
                }
                chips.add(new ChipLayout(option, cx, cy, chipW, anim));
                cx += chipW + CHIP_GAP_X;
            }
            cachedBodyHeight = chips.isEmpty() ? 0.0F : cy + CHIP_HEIGHT + BODY_BOTTOM_PAD;
        }

        float bodyHeight() {
            return cachedBodyHeight;
        }

        void render(GuiGraphicsExtractor graphics, float x, float baseY, float padX,
                    float mouseX, float mouseY, float alpha, float dt) {
            float baseX = x + padX;
            Color accent = GuiTheme.accentColor();
            Color onText = GuiTheme.accentInk();
            for (int i = 0; i < chips.size(); i++) {
                ChipLayout chip = chips.get(i);
                float cx = baseX + chip.relX();
                float cy = baseY + chip.relY();
                float smooth = easeOutCubic(chip.animProgress());

                boolean hovered = mouseX >= cx && mouseX <= cx + chip.chipW()
                        && mouseY >= cy && mouseY <= cy + CHIP_HEIGHT;

                float hover = GuiTheme.updateHover(hoverStates.getOrDefault(chip.label(), 0.0F), hovered, dt);
                hoverStates.put(chip.label(), hover);
                Color offBg = GuiTheme.surfaceControl(false).lerp(GuiTheme.surfaceControl(true), hover);
                Color chipBg = offBg.lerp(accent.brighter(0.10F * hover), smooth).multiplyAlpha(alpha);
                Color offText = GuiTheme.textSecondary().lerp(GuiTheme.textPrimary(), hover * 0.5F);
                Color chipText = offText.lerp(onText, smooth).multiplyAlpha(alpha);

                Render2DUtils.drawRoundedRect(graphics, cx, cy, chip.chipW(), CHIP_HEIGHT, CHIP_RADIUS, chipBg);

                ScrollState scroll = scrollStates.computeIfAbsent(chip.label(), k -> new ScrollState());
                scroll.draw(
                        graphics, chip.label(),
                        cx + CHIP_PAD_X, cy, Math.max(4.0F, chip.chipW() - CHIP_PAD_X * 2.0F), CHIP_HEIGHT,
                        cy + CHIP_HEIGHT * 0.5F, TEXT_SIZE, chipText, TextAlign.CENTER, dt
                );
            }
        }

        boolean handleClick(float x, float baseY, float padX, double mouseX, double mouseY,
                            Consumer<String> onSelect) {
            float baseX = x + padX;
            for (int i = 0; i < chips.size(); i++) {
                ChipLayout chip = chips.get(i);
                float cx = baseX + chip.relX();
                float cy = baseY + chip.relY();
                if (mouseX >= cx && mouseX <= cx + chip.chipW()
                        && mouseY >= cy && mouseY <= cy + CHIP_HEIGHT) {
                    onSelect.accept(chip.label());
                    return true;
                }
            }
            return false;
        }

        private static float easeOutCubic(float t) {
            float c = Math.clamp(t, 0.0F, 1.0F);
            float inv = 1.0F - c;
            return 1.0F - inv * inv * inv;
        }
    }
}
