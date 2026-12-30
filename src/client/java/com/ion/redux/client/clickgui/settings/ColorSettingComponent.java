package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ColorSettingComponent extends SettingComponent<ColorSetting> {
    private static final float FULL_PICKER_HEIGHT = 79.0F;
    private static final float ALPHA_ONLY_PICKER_HEIGHT = 14.0F;
    private static final float SQUARE_SIZE = 10.0F;
    private static final float PILL_HEIGHT = 13.0F;
    private static final float PILL_PAD_X = 4.5F;
    private static final float PILL_RADIUS = 3.5F;

    private static final float SV_BOX_TOP = 2.0F;
    private static final float SV_BOX_HEIGHT = 48.0F;
    private static final float BAR_HEIGHT = 6.5F;
    private static final float HUE_TOP = SV_BOX_TOP + SV_BOX_HEIGHT + 6.0F;
    private static final float ALPHA_TOP = HUE_TOP + BAR_HEIGHT + 5.5F;
    private static final float ALPHA_ONLY_TOP = 3.0F;
    private static final int HUE_SEGMENTS = 6;

    private static final float OPEN_DURATION = 0.22F;
    private static final float CLOSE_DURATION = 0.18F;

    private static final Color CHECKER_DARK = Color.rgb(34, 38, 48);
    private static final Color CHECKER_LIGHT = Color.rgb(66, 72, 86);
    private static final Color CHECKER_DARK_LIGHT_THEME = Color.rgb(198, 202, 210);
    private static final Color CHECKER_LIGHT_LIGHT_THEME = Color.rgb(232, 235, 240);
    private static final Color KNOB_SHADOW = Color.rgba(0, 0, 0, 120);

    private enum DragTarget {
        NONE,
        SV_BOX,
        HUE_BAR,
        ALPHA_BAR
    }

    private final SettingUiHelper.ScrollState labelScroll = new SettingUiHelper.ScrollState();
    private final boolean allowAlpha;
    private boolean pickerOpen;
    private float pickerProgress;
    private float hoverProgress;
    private float themeHover;
    private float customHover;
    private DragTarget dragTarget = DragTarget.NONE;

    public ColorSettingComponent(ColorSetting setting) {
        this(setting, true);
    }

    public ColorSettingComponent(ColorSetting setting, boolean allowAlpha) {
        super(setting);
        this.allowAlpha = allowAlpha;
    }

    private float headerHeight() {
        return setting.isThemeModeAllowed() ? 30.0F : 18.0F;
    }

    private float currentPickerHeight() {
        if (!allowAlpha) return HUE_TOP + BAR_HEIGHT + MenuTheme.SPACE_1;
        return setting.isUseThemeColor() ? ALPHA_ONLY_PICKER_HEIGHT : FULL_PICKER_HEIGHT;
    }

    private static float pillWidth(String text) {
        return SettingUiHelper.textWidth(text) + PILL_PAD_X * 2.0F;
    }

    private static Color checkerDark() {
        return GuiTheme.isLight() ? CHECKER_DARK_LIGHT_THEME : CHECKER_DARK;
    }

    private static Color checkerLight() {
        return GuiTheme.isLight() ? CHECKER_LIGHT_LIGHT_THEME : CHECKER_LIGHT;
    }

    @Override
    public float height() {
        float headerH = headerHeight();
        if (pickerProgress <= 0.001F) {
            return headerH;
        }
        return headerH + currentPickerHeight() * easeOutCubic(pickerProgress);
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
        hoverProgress = GuiTheme.updateHover(hoverProgress, headerHovered || pickerOpen, dt);

        if (alpha <= 0.02F) {
            return;
        }

        float padX = SettingUiHelper.PAD_X;
        float headerH = headerHeight();
        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        boolean themeAllowed = setting.isThemeModeAllowed();
        float labelH = themeAllowed ? 14.0F : headerH;
        float labelY = y + labelH * 0.5F;
        float maxLabelW = Math.max(10.0F, width - padX * 2.0F - (themeAllowed ? 0.0F : SQUARE_SIZE + 4.0F));
        Color textColor = GuiTheme.textSecondary().lerp(GuiTheme.textPrimary(), hoverProgress).multiplyAlpha(effectiveAlpha);
        labelScroll.draw(
                graphics, setting.name(),
                x + padX, y, maxLabelW, labelH,
                labelY, SettingUiHelper.TEXT_SIZE, textColor, TextAlign.LEFT, dt
        );

        float squareX = x + width - padX - SQUARE_SIZE;
        float controlsCenterY = themeAllowed ? y + 20.5F : y + headerH * 0.5F;
        float squareY = controlsCenterY - SQUARE_SIZE * 0.5F;
        renderPreviewSquare(graphics, squareX, squareY, effectiveAlpha);

        if (themeAllowed) {
            renderModePills(graphics, x + padX, controlsCenterY, mouseX, mouseY, effectiveAlpha, dt);
        }

        if (pickerProgress > 0.01F) {
            float eased = easeOutCubic(pickerProgress);
            float scaleY = Math.max(0.01F, eased);
            float scaleX = Math.max(0.01F, 0.94F + 0.06F * eased);
            float pickerAlpha = effectiveAlpha * Math.clamp(pickerProgress * 1.35F, 0.0F, 1.0F);

            float anchorX = x + width * 0.5F;
            float anchorY = y + headerH;

            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(anchorX, anchorY);
                graphics.pose().scale(scaleX, scaleY);

                float innerWidth = width - padX * 2.0F;
                float boxX = -innerWidth * 0.5F;
                renderPickerControls(graphics, boxX, innerWidth, pickerAlpha);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    private void renderModePills(GuiGraphicsExtractor graphics, float leftX, float centerY,
                                 float mouseX, float mouseY, float alpha, float dt) {
        float pillY = centerY - PILL_HEIGHT * 0.5F;
        float themeW = pillWidth("Тема");
        float customW = pillWidth("Свой");
        float customX = leftX + themeW + 2.5F;

        boolean useTheme = setting.isUseThemeColor();
        themeHover = GuiTheme.updateHover(themeHover,
                MenuTheme.hit(mouseX, mouseY, leftX, pillY, themeW, PILL_HEIGHT), dt);
        customHover = GuiTheme.updateHover(customHover,
                MenuTheme.hit(mouseX, mouseY, customX, pillY, customW, PILL_HEIGHT), dt);
        drawModePill(graphics, leftX, pillY, themeW, PILL_HEIGHT, centerY, "Тема", useTheme, themeHover, alpha);
        drawModePill(graphics, customX, pillY, customW, PILL_HEIGHT, centerY, "Свой", !useTheme, customHover, alpha);
    }

    private void drawModePill(GuiGraphicsExtractor graphics, float px, float py, float pw, float ph,
                              float centerY, String text, boolean active, float hover, float alpha) {
        Color fill = active ? GuiTheme.accentColor().brighter(0.10F * hover)
                : GuiTheme.surfaceControl(false).lerp(GuiTheme.surfaceControl(true), hover);
        Color bg = fill.multiplyAlpha(alpha);
        Color fg = (active ? GuiTheme.accentInk() : GuiTheme.textSecondary()).multiplyAlpha(alpha);
        Render2DUtils.drawRoundedRect(graphics, px, py, pw, ph, PILL_RADIUS, bg);
        Render2DUtils.text(MenuTheme.FONT, text, px + pw * 0.5F, centerY, SettingUiHelper.TEXT_SIZE)
                .align(TextAlign.CENTER)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(fg)
                .render(graphics);
    }

    private void renderPreviewSquare(GuiGraphicsExtractor graphics, float sx, float sy, float alpha) {
        if (!allowAlpha) {
            Render2DUtils.drawRoundedRect(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE,
                    MenuTheme.SPACE_1, setting.opaqueColor().multiplyAlpha(alpha));
            return;
        }
        Render2DUtils.drawRoundedRect(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE, 2.8F,
                checkerDark().multiplyAlpha(alpha));
        float half = (SQUARE_SIZE - 2.0F) * 0.5F;
        Render2DUtils.drawRect(graphics, sx + 1.0F + half, sy + 1.0F, half, half, checkerLight().multiplyAlpha(alpha));
        Render2DUtils.drawRect(graphics, sx + 1.0F, sy + 1.0F + half, half, half, checkerLight().multiplyAlpha(alpha));

        Render2DUtils.drawRoundedRect(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE, 2.8F,
                setting.get().multiplyAlpha(alpha));
        Render2DUtils.drawRoundedOutline(graphics, sx, sy, SQUARE_SIZE, SQUARE_SIZE, 2.8F, 0.5F,
                GuiTheme.hairline().multiplyAlpha(alpha));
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

        if (allowAlpha) {
            renderAlphaSlider(graphics, boxX, ALPHA_TOP, innerWidth, setting.opaqueColor(), alpha);
        }
    }

    private void renderAlphaSlider(GuiGraphicsExtractor graphics, float boxX, float barY,
                                   float innerWidth, Color opaque, float alpha) {
        Render2DUtils.drawRoundedRect(graphics, boxX, barY, innerWidth, BAR_HEIGHT, BAR_HEIGHT * 0.5F,
                checkerDark().multiplyAlpha(alpha));

        float cellSize = 2.6F;
        float checkStart = boxX + 2.5F;
        float checkEnd = boxX + innerWidth - 2.5F;
        int cols = (int) ((checkEnd - checkStart) / cellSize);
        for (int col = 0; col < cols; col++) {
            float cx = checkStart + col * cellSize;
            float cy = barY + (col % 2 == 0 ? 0.65F : BAR_HEIGHT * 0.5F);
            Render2DUtils.drawRect(graphics, cx, cy, cellSize, (BAR_HEIGHT - 1.3F) * 0.5F,
                    checkerLight().multiplyAlpha(alpha));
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

        float padX = SettingUiHelper.PAD_X;
        if (isHeaderHovered(mouseX, mouseY)) {
            if (setting.isThemeModeAllowed()) {
                float controlsCenterY = y + 20.5F;
                float pillY = controlsCenterY - PILL_HEIGHT * 0.5F;
                float themeX = x + padX;
                float themeW = pillWidth("Тема");
                float customX = themeX + themeW + 2.5F;
                float customW = pillWidth("Свой");

                if (mouseX >= themeX && mouseX <= themeX + themeW && mouseY >= pillY && mouseY <= pillY + PILL_HEIGHT) {
                    if (!setting.isUseThemeColor()) {
                        setting.setUseThemeColor(true);
                        GuiSounds.modeSelect();
                    } else {
                        pickerOpen = !pickerOpen;
                        GuiSounds.pickerToggle(pickerOpen);
                    }
                    return true;
                }
                if (mouseX >= customX && mouseX <= customX + customW && mouseY >= pillY && mouseY <= pillY + PILL_HEIGHT) {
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
            float innerX = x + padX;
            float innerWidth = width - padX * 2.0F;
            float pickerOriginY = y + headerHeight();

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
            if (allowAlpha && mouseX >= innerX - 2.0F && mouseX <= innerX + innerWidth + 2.0F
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
        float padX = SettingUiHelper.PAD_X;
        float innerX = x + padX;
        float innerWidth = Math.max(1.0F, width - padX * 2.0F);
        float svTop = y + headerHeight() + SV_BOX_TOP;
        float saturation = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        float brightness = 1.0F - Math.clamp((float) ((mouseY - svTop) / SV_BOX_HEIGHT), 0.0F, 1.0F);
        setting.setHsb(setting.hue(), saturation, brightness);
    }

    private void updateHue(double mouseX) {
        float padX = SettingUiHelper.PAD_X;
        float innerX = x + padX;
        float innerWidth = Math.max(1.0F, width - padX * 2.0F);
        float prev = setting.hue();
        float hue = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        setting.setHue(hue);
        if (Math.abs(setting.hue() - prev) > 0.005F) {
            GuiSounds.sliderTick(setting.hue());
        }
    }

    private void updateAlpha(double mouseX) {
        float padX = SettingUiHelper.PAD_X;
        float innerX = x + padX;
        float innerWidth = Math.max(1.0F, width - padX * 2.0F);
        float prev = setting.alpha();
        float alpha = Math.clamp((float) ((mouseX - innerX) / innerWidth), 0.0F, 1.0F);
        setting.setAlpha(alpha);
        if (Math.abs(setting.alpha() - prev) > 0.005F) {
            GuiSounds.sliderTick(setting.alpha());
        }
    }

    private boolean isHeaderHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + headerHeight();
    }

    private static float easeOutCubic(float t) {
        float c = Math.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - c;
        return 1.0F - inv * inv * inv;
    }
}
