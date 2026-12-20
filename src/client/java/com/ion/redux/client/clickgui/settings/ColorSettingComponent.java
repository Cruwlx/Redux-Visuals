package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ColorSettingComponent extends SettingComponent<ColorSetting> {
    private static final float HEADER_HEIGHT = 18.0F;
    private static final float FULL_PICKER_HEIGHT = 79.0F;
    private static final float ALPHA_ONLY_PICKER_HEIGHT = 14.0F;
    private static final float PAD_X = 8.0F;
    private static final float SQUARE_SIZE = 10.0F;

    private static final float SV_BOX_TOP = 2.0F;
    private static final float SV_BOX_HEIGHT = 48.0F;
    private static final float BAR_HEIGHT = 6.5F;
    private static final float HUE_TOP = SV_BOX_TOP + SV_BOX_HEIGHT + 6.0F;
    private static final float ALPHA_TOP = HUE_TOP + BAR_HEIGHT + 5.5F;
    private static final float ALPHA_ONLY_TOP = 3.0F;
    private static final int HUE_SEGMENTS = 6;

    private static final float OPEN_DURATION = 0.28F;
    private static final float CLOSE_DURATION = 0.22F;

    private static final Color LABEL_COLOR = Color.rgb(195, 202, 214);
    private static final Color LABEL_ACTIVE = Color.rgb(240, 244, 252);
    private static final Color CHECKER_DARK = Color.rgb(34, 38, 48);
    private static final Color CHECKER_LIGHT = Color.rgb(66, 72, 86);
    private static final Color KNOB_SHADOW = Color.rgba(0, 0, 0, 145);

    private enum DragTarget {
        NONE,
        SV_BOX,
        HUE_BAR,
        ALPHA_BAR
    }

    private boolean pickerOpen;
    private float pickerProgress;
    private float hoverProgress;
    private DragTarget dragTarget = DragTarget.NONE;

    public ColorSettingComponent(ColorSetting setting) {
        super(setting);
    }

    private float currentPickerHeight() {
        return setting.isUseThemeColor() ? ALPHA_ONLY_PICKER_HEIGHT : FULL_PICKER_HEIGHT;
    }

    @Override
    public float height() {
        if (pickerProgress <= 0.001F) {
            return HEADER_HEIGHT;
        }
        float bounce = pickerOpen ? easeOutBack(pickerProgress) : easeInBackReverse(pickerProgress);
        return HEADER_HEIGHT + currentPickerHeight() * Math.max(0.0F, bounce);
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;

        if (pickerOpen) {
            pickerProgress = Math.min(1.0F, pickerProgress + dt / OPEN_DURATION);
        } else {
            pickerProgress = Math.max(0.0F, pickerProgress - dt / CLOSE_DURATION);
        }

        boolean headerHovered = isHeaderHovered(mouseX, mouseY);
        hoverProgress += ((headerHovered || pickerOpen ? 1.0F : 0.0F) - hoverProgress) * Math.min(1.0F, dt * 14.0F);

        if (alpha <= 0.02F) {
            return;
        }

        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float labelY = y + HEADER_HEIGHT * 0.5F;
        Color textColor = GuiTheme.SETTING_TEXT_COLOR.lerp(LABEL_ACTIVE, hoverProgress).multiplyAlpha(effectiveAlpha);
        SettingUiHelper.renderHeaderLabel(
                graphics, GuiIcons.PALETTE,
                x + PAD_X, labelY, SettingUiHelper.SETTING_ICON_SIZE, GuiTheme.accentColor().multiplyAlpha(effectiveAlpha),
                setting.name(), 7.3F, textColor
        );

        float squareX = x + width - PAD_X - SQUARE_SIZE;
        float squareY = y + (HEADER_HEIGHT - SQUARE_SIZE) * 0.5F;
        renderPreviewSquare(graphics, squareX, squareY, effectiveAlpha);

        if (setting.isThemeModeAllowed()) {
            renderModePills(graphics, squareX, labelY, mouseX, mouseY, effectiveAlpha);
        }

        if (pickerProgress > 0.01F) {
            float bounce = pickerOpen ? easeOutBack(pickerProgress) : easeInBackReverse(pickerProgress);
            float scaleY = Math.max(0.01F, bounce);
            float scaleX = Math.max(0.01F, 0.90F + 0.10F * bounce);
            float pickerAlpha = effectiveAlpha * Math.clamp(pickerProgress * 1.35F, 0.0F, 1.0F);

            float anchorX = x + width * 0.5F;
            float anchorY = y + HEADER_HEIGHT;

            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(anchorX, anchorY);
                graphics.pose().scale(scaleX, scaleY);

                float innerWidth = width - PAD_X * 2.0F;
                float boxX = -innerWidth * 0.5F;
                renderPickerControls(graphics, boxX, innerWidth, pickerAlpha);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    private void renderModePills(GuiGraphicsExtractor graphics, float squareX, float centerY,
                                 float mouseX, float mouseY, float alpha) {
        float pillH = 11.5F;
        float pillY = y + (HEADER_HEIGHT - pillH) * 0.5F;
        float customW = Fonts.MEDIUM.width("Свой", 5.8F) + 8.0F;
        float themeW = Fonts.MEDIUM.width("Тема", 5.8F) + 8.0F;
        float customX = squareX - 4.0F - customW;
        float themeX = customX - 2.5F - themeW;

        boolean useTheme = setting.isUseThemeColor();
        drawModePill(graphics, themeX, pillY, themeW, pillH, centerY, "Тема", useTheme, mouseX, mouseY, alpha);
        drawModePill(graphics, customX, pillY, customW, pillH, centerY, "Свой", !useTheme, mouseX, mouseY, alpha);
    }

    private void drawModePill(GuiGraphicsExtractor graphics, float px, float py, float pw, float ph,
                              float centerY, String text, boolean active, float mouseX, float mouseY, float alpha) {
        boolean hovered = mouseX >= px && mouseX <= px + pw && mouseY >= py && mouseY <= py + ph;
        Color bg = active
                ? GuiTheme.accentColor().multiplyAlpha(0.90F * alpha)
                : Color.rgba(255, 255, 255, hovered ? 24 : 14).multiplyAlpha(alpha);
        Color fg = (active ? Color.WHITE : GuiTheme.SETTING_TEXT_COLOR).multiplyAlpha(alpha);
        Render2DUtils.drawRoundedRect(graphics, px, py, pw, ph, 3.2F, bg);
        Render2DUtils.text(Fonts.MEDIUM, text, px + pw * 0.5F, centerY, 5.8F)
                .align(TextAlign.CENTER)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(fg)
                .render(graphics);
    }

    private void renderPreviewSquare(GuiGraphicsExtractor graphics, float sx, float sy, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE, 2.8F,
                CHECKER_DARK.multiplyAlpha(alpha));
        float half = (SQUARE_SIZE - 2.0F) * 0.5F;
        Render2DUtils.drawRect(graphics, sx + 1.0F + half, sy + 1.0F, half, half, CHECKER_LIGHT.multiplyAlpha(alpha));
        Render2DUtils.drawRect(graphics, sx + 1.0F, sy + 1.0F + half, half, half, CHECKER_LIGHT.multiplyAlpha(alpha));

        Render2DUtils.drawRoundedRect(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE, 2.8F,
                setting.get().multiplyAlpha(alpha));
    }

    private void renderPickerControls(GuiGraphicsExtractor graphics, float boxX, float innerWidth, float alpha) {
        if (setting.isUseThemeColor()) {
            Color themeOpaque = GuiTheme.accentColor().withAlpha(255);
            renderAlphaSlider(graphics, boxX, ALPHA_ONLY_TOP, innerWidth, themeOpaque, alpha);
            return;
        }

        Color pureHue = Color.hsb(setting.hue(), 1.0F, 1.0F).withAlpha(alpha);
        Render2DUtils.rect(boxX, SV_BOX_TOP, innerWidth, SV_BOX_HEIGHT)
                .radius(4.0F)
                .horizontalGradient(Color.WHITE.withAlpha(alpha), pureHue)
                .render(graphics);
        Render2DUtils.rect(boxX, SV_BOX_TOP, innerWidth, SV_BOX_HEIGHT)
                .radius(4.0F)
                .verticalGradient(Color.rgba(0, 0, 0, 0), Color.rgba(0, 0, 0, Math.round(255 * alpha)))
                .render(graphics);

        float dotX = boxX + setting.saturation() * innerWidth;
        float dotY = SV_BOX_TOP + (1.0F - setting.brightness()) * SV_BOX_HEIGHT;
        Render2DUtils.drawCircle(graphics, dotX, dotY, 3.8F, KNOB_SHADOW.multiplyAlpha(alpha));
        Render2DUtils.drawCircle(graphics, dotX, dotY, 3.0F, Color.WHITE.multiplyAlpha(alpha));
        Render2DUtils.drawCircle(graphics, dotX, dotY, 1.9F, setting.opaqueColor().multiplyAlpha(alpha));

        float segWidth = innerWidth / HUE_SEGMENTS;
        for (int i = 0; i < HUE_SEGMENTS; i++) {
            float h0 = i / (float) HUE_SEGMENTS;
            float h1 = (i + 1) / (float) HUE_SEGMENTS;
            Color c0 = Color.hsb(h0, 1.0F, 1.0F).withAlpha(alpha);
            Color c1 = Color.hsb(h1, 1.0F, 1.0F).withAlpha(alpha);
            float sx = boxX + i * segWidth;
            float leftR = i == 0 ? BAR_HEIGHT * 0.5F : 0.0F;
            float rightR = i == HUE_SEGMENTS - 1 ? BAR_HEIGHT * 0.5F : 0.0F;
            Render2DUtils.rect(sx, HUE_TOP, segWidth + (i < HUE_SEGMENTS - 1 ? 0.5F : 0.0F), BAR_HEIGHT)
                    .radius(leftR, rightR, rightR, leftR)
                    .corners(c0, c1, c1, c0)
                    .render(graphics);
        }

        float hueKnobX = boxX + setting.hue() * innerWidth;
        float hueKnobY = HUE_TOP + BAR_HEIGHT * 0.5F;
        Render2DUtils.drawCircle(graphics, hueKnobX, hueKnobY, 3.8F, KNOB_SHADOW.multiplyAlpha(alpha));
        Render2DUtils.drawCircle(graphics, hueKnobX, hueKnobY, 2.9F, Color.WHITE.multiplyAlpha(alpha));
        Render2DUtils.drawCircle(graphics, hueKnobX, hueKnobY, 1.7F,
                Color.hsb(setting.hue(), 1.0F, 1.0F).multiplyAlpha(alpha));

        renderAlphaSlider(graphics, boxX, ALPHA_TOP, innerWidth, setting.opaqueColor(), alpha);
    }

    private void renderAlphaSlider(GuiGraphicsExtractor graphics, float boxX, float barY,
                                   float innerWidth, Color opaque, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, boxX, barY, innerWidth, BAR_HEIGHT, BAR_HEIGHT * 0.5F,
                CHECKER_DARK.multiplyAlpha(alpha));

        float cellSize = 2.6F;
        float checkStart = boxX + 2.5F;
        float checkEnd = boxX + innerWidth - 2.5F;
        int cols = (int) ((checkEnd - checkStart) / cellSize);
        for (int col = 0; col < cols; col++) {
            float cx = checkStart + col * cellSize;
            float cy = barY + (col % 2 == 0 ? 0.65F : BAR_HEIGHT * 0.5F);
            Render2DUtils.drawRect(graphics, cx, cy, cellSize, (BAR_HEIGHT - 1.3F) * 0.5F,
                    CHECKER_LIGHT.multiplyAlpha(alpha));
        }

        Render2DUtils.rect(boxX, barY, innerWidth, BAR_HEIGHT)
                .radius(BAR_HEIGHT * 0.5F)
                .horizontalGradient(opaque.withAlpha(0), opaque.withAlpha(alpha))
                .render(graphics);

        float alphaKnobX = boxX + setting.alpha() * innerWidth;
        float alphaKnobY = barY + BAR_HEIGHT * 0.5F;
        Render2DUtils.drawCircle(graphics, alphaKnobX, alphaKnobY, 3.8F, KNOB_SHADOW.multiplyAlpha(alpha));
        Render2DUtils.drawCircle(graphics, alphaKnobX, alphaKnobY, 2.9F, Color.WHITE.multiplyAlpha(alpha));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }

        if (isHeaderHovered(mouseX, mouseY)) {
            if (setting.isThemeModeAllowed()) {
                float squareX = x + width - PAD_X - SQUARE_SIZE;
                float pillH = 11.5F;
                float pillY = y + (HEADER_HEIGHT - pillH) * 0.5F;
                float customW = Fonts.MEDIUM.width("Свой", 5.8F) + 8.0F;
                float themeW = Fonts.MEDIUM.width("Тема", 5.8F) + 8.0F;
                float customX = squareX - 4.0F - customW;
                float themeX = customX - 2.5F - themeW;

                if (mouseX >= themeX && mouseX <= themeX + themeW && mouseY >= pillY && mouseY <= pillY + pillH) {
                    if (!setting.isUseThemeColor()) {
                        setting.setUseThemeColor(true);
                        GuiSounds.modeSelect();
                    } else {
                        pickerOpen = !pickerOpen;
                        GuiSounds.pickerToggle(pickerOpen);
                    }
                    return true;
                }
                if (mouseX >= customX && mouseX <= customX + customW && mouseY >= pillY && mouseY <= pillY + pillH) {
                    if (setting.isUseThemeColor()) {
                        setting.setUseThemeColor(false);
                        pickerOpen = true;
                        GuiSounds.modeSelect();
                    } else {
                        pickerOpen = !pickerOpen;
                        GuiSounds.pickerToggle(pickerOpen);
                    }
                    return true;
                }
            }
            pickerOpen = !pickerOpen;
            GuiSounds.pickerToggle(pickerOpen);
            return true;
        }

        if (pickerOpen && pickerProgress > 0.45F) {
            float innerX = x + PAD_X;
            float innerWidth = width - PAD_X * 2.0F;
            float pickerOriginY = y + HEADER_HEIGHT;

            if (setting.isUseThemeColor()) {
                float alphaTop = pickerOriginY + ALPHA_ONLY_TOP;
                if (mouseX >= innerX - 2.0F && mouseX <= innerX + innerWidth + 2.0F
                        && mouseY >= alphaTop - 3.0F && mouseY <= alphaTop + BAR_HEIGHT + 3.0F) {
                    dragTarget = DragTarget.ALPHA_BAR;
                    updateAlpha(mouseX);
                    return true;
                }
                return false;
            }

            float svTop = pickerOriginY + SV_BOX_TOP;
            if (mouseX >= innerX - 2.0F && mouseX <= innerX + innerWidth + 2.0F
                    && mouseY >= svTop - 2.0F && mouseY <= svTop + SV_BOX_HEIGHT + 2.0F) {
                dragTarget = DragTarget.SV_BOX;
                updateSv(mouseX, mouseY);
                return true;
            }

            float hueTop = pickerOriginY + HUE_TOP;
            if (mouseX >= innerX - 2.0F && mouseX <= innerX + innerWidth + 2.0F
                    && mouseY >= hueTop - 3.0F && mouseY <= hueTop + BAR_HEIGHT + 3.0F) {
                dragTarget = DragTarget.HUE_BAR;
                updateHue(mouseX);
                return true;
            }

            float alphaTop = pickerOriginY + ALPHA_TOP;
            if (mouseX >= innerX - 2.0F && mouseX <= innerX + innerWidth + 2.0F
                    && mouseY >= alphaTop - 3.0F && mouseY <= alphaTop + BAR_HEIGHT + 3.0F) {
                dragTarget = DragTarget.ALPHA_BAR;
                updateAlpha(mouseX);
                return true;
            }
        }

        return false;
    }

    @Override
    public void mouseDragged(double mouseX, double mouseY) {
        switch (dragTarget) {
            case SV_BOX -> updateSv(mouseX, mouseY);
            case HUE_BAR -> updateHue(mouseX);
            case ALPHA_BAR -> updateAlpha(mouseX);
            case NONE -> {
            }
        }
    }

    @Override
    public void mouseReleased() {
        dragTarget = DragTarget.NONE;
    }

    private void updateSv(double mouseX, double mouseY) {
        float innerX = x + PAD_X;
        float innerWidth = Math.max(1.0F, width - PAD_X * 2.0F);
        float svTop = y + HEADER_HEIGHT + SV_BOX_TOP;
        float saturation = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        float brightness = 1.0F - Math.clamp((float) ((mouseY - svTop) / SV_BOX_HEIGHT), 0.0F, 1.0F);
        setting.setHsb(setting.hue(), saturation, brightness);
    }

    private void updateHue(double mouseX) {
        float innerX = x + PAD_X;
        float innerWidth = Math.max(1.0F, width - PAD_X * 2.0F);
        float prev = setting.hue();
        float hue = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        setting.setHue(hue);
        if (Math.abs(setting.hue() - prev) > 0.005F) {
            GuiSounds.sliderTick(setting.hue());
        }
    }

    private void updateAlpha(double mouseX) {
        float innerX = x + PAD_X;
        float innerWidth = Math.max(1.0F, width - PAD_X * 2.0F);
        float prev = setting.alpha();
        float alpha = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        setting.setAlpha(alpha);
        if (Math.abs(setting.alpha() - prev) > 0.005F) {
            GuiSounds.sliderTick(setting.alpha());
        }
    }

    private boolean isHeaderHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + HEADER_HEIGHT;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.45F;
        float c3 = c1 + 1.0F;
        float x = t - 1.0F;
        return 1.0F + c3 * x * x * x + c1 * x * x;
    }

    private static float easeInBackReverse(float t) {
        float progress = 1.0F - t;
        float c1 = 1.25F;
        float c3 = c1 + 1.0F;
        float eased = c3 * progress * progress * progress - c1 * progress * progress;
        return 1.0F - eased;
    }
}
