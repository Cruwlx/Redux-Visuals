package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.ion.redux.client.render.text.font.MsdfFont;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class SettingUiHelper {
    static final float SETTING_ICON_SIZE = 8.4F;
    private static final float ICON_TEXT_GAP = 4.5F;

    private SettingUiHelper() {
    }

    static void renderHeaderLabel(GuiGraphicsExtractor graphics, String icon,
                                  float leftX, float centerY, float iconBoxSize, Color iconColor,
                                  String label, float textSize, Color textColor) {
        renderHeaderLabel(graphics, Fonts.ICONS, icon, leftX, centerY, iconBoxSize, iconColor, label, textSize, textColor);
    }

    static void renderHeaderLabel(GuiGraphicsExtractor graphics, MsdfFont iconFont, String icon,
                                  float leftX, float centerY, float iconBoxSize, Color iconColor,
                                  String label, float textSize, Color textColor) {
        GuiIcons.drawIcon(graphics, iconFont, icon, leftX + iconBoxSize * 0.5F, centerY, iconBoxSize, iconColor);
        Render2DUtils.text(Fonts.MEDIUM, label, leftX + iconBoxSize + ICON_TEXT_GAP, centerY, textSize)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(textColor)
                .render(graphics);
    }

    static final class ChipGrid {
        private static final float CHIP_HEIGHT = 13.0F;
        private static final float CHIP_GAP_X = 2.5F;
        private static final float CHIP_GAP_Y = 2.5F;
        private static final float CHIP_TEXT_SIZE = 6.3F;
        private static final float CHIP_PAD_X = 5.5F;
        private static final float CHECK_ICON_SIZE = 6.8F;
        private static final float CHECK_GAP = 2.6F;
        private static final float BODY_TOP_PAD = 0.5F;
        private static final float BODY_BOTTOM_PAD = 3.0F;

        private record ChipLayout(String label, float relX, float relY, float chipW, float animProgress) {
        }

        private float cachedBodyHeight;
        private final List<ChipLayout> chips = new ArrayList<>();
        private final Map<String, Float> animStates = new HashMap<>();
        private boolean initialized;

        void updateLayout(float componentWidth, float padX, List<String> options,
                          Predicate<String> isActive, float dt) {
            float w = componentWidth > 0.0F ? componentWidth : 194.0F;
            if (!initialized) {
                for (int i = 0; i < options.size(); i++) {
                    String opt = options.get(i);
                    animStates.put(opt, isActive.test(opt) ? 1.0F : 0.0F);
                }
                initialized = true;
            } else if (dt > 0.0F) {
                for (int i = 0; i < options.size(); i++) {
                    String opt = options.get(i);
                    boolean active = isActive.test(opt);
                    float cur = animStates.getOrDefault(opt, active ? 1.0F : 0.0F);
                    float next = active
                            ? Math.min(1.0F, cur + dt * 5.2F)
                            : Math.max(0.0F, cur - dt * 5.6F);
                    animStates.put(opt, next);
                }
            }

            chips.clear();
            float maxInnerW = Math.max(40.0F, w - padX * 2.0F);
            float cx = 0.0F;
            float cy = BODY_TOP_PAD;
            for (int i = 0; i < options.size(); i++) {
                String option = options.get(i);
                boolean active = isActive.test(option);
                float anim = animStates.getOrDefault(option, active ? 1.0F : 0.0F);
                float smooth = easeOutCubic(anim);
                float checkExtra = (CHECK_ICON_SIZE + CHECK_GAP) * smooth;
                float chipW = Math.min(maxInnerW,
                        Fonts.MEDIUM.width(option, CHIP_TEXT_SIZE) + CHIP_PAD_X * 2.0F + checkExtra);
                if (cx > 0.0F && cx + chipW > maxInnerW) {
                    cx = 0.0F;
                    cy += CHIP_HEIGHT + CHIP_GAP_Y;
                }
                chips.add(new ChipLayout(option, cx, cy, chipW, anim));
                cx += chipW + CHIP_GAP_X;
            }
            cachedBodyHeight = chips.isEmpty()
                    ? 0.0F
                    : cy + CHIP_HEIGHT + BODY_BOTTOM_PAD;
        }

        float bodyHeight() {
            return cachedBodyHeight;
        }

        void render(GuiGraphicsExtractor graphics, float x, float baseY, float padX,
                    float mouseX, float mouseY, float alpha) {
            float baseX = x + padX;
            Color accent = GuiTheme.accentColor();
            for (int i = 0; i < chips.size(); i++) {
                ChipLayout chip = chips.get(i);
                float cx = baseX + chip.relX();
                float cy = baseY + chip.relY();
                float anim = chip.animProgress();
                float smooth = easeOutCubic(anim);
                float bounce = easeOutBack(anim);

                boolean hovered = mouseX >= cx && mouseX <= cx + chip.chipW()
                        && mouseY >= cy && mouseY <= cy + CHIP_HEIGHT;

                Color offBg = Color.rgba(255, 255, 255, hovered ? 26 : 16);
                Color onBg = accent.multiplyAlpha(0.92F);
                Color chipBg = offBg.lerp(onBg, smooth).multiplyAlpha(alpha);
                Color chipText = GuiTheme.SETTING_TEXT_COLOR.brighter(0.1F)
                        .lerp(Color.WHITE, smooth)
                        .multiplyAlpha(alpha);

                float chipScale = 1.0F + 0.045F * Math.max(0.0F, bounce - 1.0F) * 2.2F;
                float anchorX = cx + chip.chipW() * 0.5F;
                float anchorY = cy + CHIP_HEIGHT * 0.5F;

                graphics.pose().pushMatrix();
                try {
                    if (Math.abs(chipScale - 1.0F) > 0.001F) {
                        graphics.pose().translate(anchorX, anchorY);
                        graphics.pose().scale(chipScale);
                        graphics.pose().translate(-anchorX, -anchorY);
                    }

                    Render2DUtils.drawRoundedRect(graphics, cx, cy, chip.chipW(), CHIP_HEIGHT, 3.8F, chipBg);

                    float textW = Fonts.MEDIUM.width(chip.label(), CHIP_TEXT_SIZE);
                    float iconBlock = (CHECK_ICON_SIZE + CHECK_GAP) * smooth;
                    float contentW = iconBlock + textW;
                    float startX = cx + (chip.chipW() - contentW) * 0.5F;

                    if (anim > 0.02F) {
                        float iconAlpha = Math.clamp(anim * 1.45F, 0.0F, 1.0F) * alpha;
                        float iconScale = Math.max(0.01F, bounce);
                        float iconCenterX = startX + CHECK_ICON_SIZE * 0.5F;

                        graphics.pose().pushMatrix();
                        try {
                            graphics.pose().translate(iconCenterX, anchorY);
                            graphics.pose().scale(iconScale);
                            graphics.pose().translate(-iconCenterX, -anchorY);

                            GuiIcons.drawIcon(graphics, Fonts.ICONS2, GuiIcons.ICONS2_ARROW_CIRCLE,
                                    iconCenterX, anchorY, CHECK_ICON_SIZE, Color.WHITE.multiplyAlpha(iconAlpha));
                        } finally {
                            graphics.pose().popMatrix();
                        }
                    }

                    Render2DUtils.text(Fonts.MEDIUM, chip.label(), startX + iconBlock, anchorY, CHIP_TEXT_SIZE)
                            .align(TextAlign.LEFT)
                            .verticalAlign(VerticalAlign.MIDDLE)
                            .color(chipText)
                            .render(graphics);
                } finally {
                    graphics.pose().popMatrix();
                }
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
            float x = Math.clamp(t, 0.0F, 1.0F);
            float inv = 1.0F - x;
            return 1.0F - inv * inv * inv;
        }

        private static float easeOutBack(float t) {
            float x = Math.clamp(t, 0.0F, 1.0F);
            float c1 = 1.70158F;
            float c3 = c1 + 1.0F;
            float shifted = x - 1.0F;
            return 1.0F + c3 * shifted * shifted * shifted + c1 * shifted * shifted;
        }
    }
}
