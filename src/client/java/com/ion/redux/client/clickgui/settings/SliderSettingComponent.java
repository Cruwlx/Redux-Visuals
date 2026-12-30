package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class SliderSettingComponent extends SettingComponent<SliderSetting> {
    private static final float HEIGHT = 24.0F;
    private static final float TOP_ROW_Y = 7.5F;
    private static final float TRACK_CENTER_Y = 18.0F;
    private static final float TRACK_HEIGHT = 2.5F;
    private static final float BADGE_H = 11.0F;
    private static final float BADGE_PAD_X = 3.5F;
    private static final float BADGE_RADIUS = 3.5F;

    private final SettingUiHelper.ScrollState labelScroll = new SettingUiHelper.ScrollState();
    private final SettingUiHelper.ScrollState valueScroll = new SettingUiHelper.ScrollState();
    private boolean dragging;
    private float visualProgress;
    private float hoverProgress;

    public SliderSettingComponent(SliderSetting setting) {
        super(setting);
        this.visualProgress = setting.normalized();
    }

    @Override
    public float height() {
        return HEIGHT;
    }

    private float trackX(float leftX) {
        return leftX + SettingUiHelper.PAD_X;
    }

    private float trackWidth(float totalWidth) {
        return Math.max(16.0F, totalWidth - SettingUiHelper.PAD_X * 2.0F);
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;

        if (alpha <= 0.02F) {
            return;
        }

        float speed = Math.min(1.0F, dt * 18.0F);
        visualProgress += (setting.normalized() - visualProgress) * speed;
        boolean hovered = isHovered(mouseX, mouseY) || dragging;
        hoverProgress = GuiTheme.updateHover(hoverProgress, hovered, dt);

        float padX = SettingUiHelper.PAD_X;
        float textAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float barAlpha = alpha * GuiTheme.SLIDER_OPACITY;
        Color labelColor = GuiTheme.textSecondary().lerp(GuiTheme.textPrimary(), hoverProgress * 0.5F)
                .multiplyAlpha(textAlpha);
        Color valueColor = GuiTheme.textPrimary().multiplyAlpha(textAlpha);
        Color trackBg = GuiTheme.trackBg().multiplyAlpha(barAlpha);
        Color accent = GuiTheme.accentColor().multiplyAlpha(barAlpha);
        Color knobCutout = GuiTheme.panel(255).multiplyAlpha(barAlpha);

        float rowCenterY = y + TOP_ROW_Y;
        String valueText = setting.formattedValue();
        float maxBadgeW = Math.max(20.0F, width * 0.42F);
        float badgeW = Math.min(maxBadgeW, Math.max(20.0F, SettingUiHelper.textWidth(valueText) + BADGE_PAD_X * 2.0F));
        float badgeX = x + width - padX - badgeW;
        float badgeY = rowCenterY - BADGE_H * 0.5F;

        float maxLabelW = Math.max(12.0F, badgeX - (x + padX) - 4.0F);
        labelScroll.draw(
                graphics, setting.name(),
                x + padX, y, maxLabelW, 14.0F,
                rowCenterY, SettingUiHelper.TEXT_SIZE, labelColor, TextAlign.LEFT, dt
        );

        Render2DUtils.drawRoundedRect(graphics, badgeX, badgeY, badgeW, BADGE_H, BADGE_RADIUS,
                GuiTheme.surfaceControl(false).lerp(GuiTheme.surfaceControl(true), hoverProgress).multiplyAlpha(alpha));
        valueScroll.draw(
                graphics, valueText,
                badgeX + BADGE_PAD_X, badgeY, Math.max(4.0F, badgeW - BADGE_PAD_X * 2.0F), BADGE_H,
                rowCenterY, SettingUiHelper.TEXT_SIZE, valueColor, TextAlign.CENTER, dt
        );

        float tx = trackX(x);
        float tw = trackWidth(width);
        float trackCenterY = y + TRACK_CENTER_Y;
        float trackY = trackCenterY - TRACK_HEIGHT * 0.5F;
        Render2DUtils.drawRoundedRect(graphics, tx, trackY, tw, TRACK_HEIGHT, TRACK_HEIGHT * 0.5F, trackBg);

        float fillWidth = Math.max(0.0F, tw * visualProgress);
        if (fillWidth > 0.5F) {
            Render2DUtils.drawRoundedRect(graphics, tx, trackY, fillWidth, TRACK_HEIGHT, TRACK_HEIGHT * 0.5F, accent);
        }

        float knobX = tx + fillWidth;
        float outerRadius = 3.0F + hoverProgress * 0.4F;
        float innerRadius = 1.75F + hoverProgress * 0.2F;
        Render2DUtils.drawCircle(graphics, knobX, trackCenterY, outerRadius, accent);
        Render2DUtils.drawCircle(graphics, knobX, trackCenterY, innerRadius, knobCutout);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        float tx = trackX(x);
        float tw = trackWidth(width);
        if (mouseX < tx - 4.0F || mouseX > tx + tw + 4.0F || mouseY < y + 11.0F) {
            return false;
        }
        dragging = true;
        updateValue(mouseX);
        return true;
    }

    @Override
    public void mouseDragged(double mouseX, double mouseY) {
        if (dragging) {
            updateValue(mouseX);
        }
    }

    @Override
    public void mouseReleased() {
        dragging = false;
    }

    private void updateValue(double mouseX) {
        float tx = trackX(x);
        float tw = Math.max(1.0F, trackWidth(width));
        float prev = setting.normalized();
        float progress = Math.clamp((float) ((mouseX - tx) / tw), 0.0F, 1.0F);
        setting.setNormalized(progress);
        float next = setting.normalized();
        if (Math.abs(next - prev) > 0.0001F) {
            GuiSounds.sliderTick(next);
        }
    }
}
