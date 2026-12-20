package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class SliderSettingComponent extends SettingComponent<SliderSetting> {
    private static final float HEIGHT = 18.0F;
    private static final float PAD_X = 8.0F;
    private static final float TRACK_HEIGHT = 3.2F;
    private static final Color KNOB_CUTOUT = Color.rgb(16, 17, 22);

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

    private float trackWidth(float totalWidth) {
        return Math.clamp(totalWidth * 0.34F, 50.0F, 72.0F);
    }

    private float trackX(float leftX, float totalWidth) {
        return leftX + totalWidth - PAD_X - trackWidth(totalWidth);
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
        hoverProgress += ((hovered ? 1.0F : 0.0F) - hoverProgress) * speed;

        float textAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float barAlpha = alpha * GuiTheme.SLIDER_OPACITY;
        Color labelColor = GuiTheme.SETTING_TEXT_COLOR.multiplyAlpha(textAlpha);
        Color valueColor = GuiTheme.SETTING_TEXT_COLOR.brighter(0.25F).multiplyAlpha(textAlpha);
        Color trackBg = GuiTheme.SLIDER_TRACK_COLOR.multiplyAlpha(barAlpha);
        Color baseAccent = GuiTheme.accentColor();
        Color accent = baseAccent.multiplyAlpha(barAlpha);

        float centerY = y + HEIGHT * 0.5F;
        SettingUiHelper.renderHeaderLabel(
                graphics, Fonts.ICONS3, GuiIcons.ICONS3_SLIDERS,
                x + PAD_X, centerY, SettingUiHelper.SETTING_ICON_SIZE, baseAccent.multiplyAlpha(textAlpha),
                setting.name(), 7.1F, labelColor
        );

        float trackW = trackWidth(width);
        float trackX = trackX(x, width);
        float trackY = centerY - TRACK_HEIGHT * 0.5F;

        Render2DUtils.text(Fonts.MEDIUM, setting.formattedValue(), trackX - 6.0F, centerY, 6.8F)
                .align(TextAlign.RIGHT)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(valueColor)
                .render(graphics);

        Render2DUtils.drawRoundedRect(graphics, trackX, trackY, trackW, TRACK_HEIGHT, TRACK_HEIGHT * 0.5F, trackBg);

        float fillWidth = Math.max(0.0F, trackW * visualProgress);
        if (fillWidth > 0.5F) {
            Render2DUtils.drawRoundedRect(graphics, trackX, trackY, fillWidth, TRACK_HEIGHT, TRACK_HEIGHT * 0.5F, accent);
        }

        float knobX = trackX + fillWidth;
        float outerRadius = 4.0F + hoverProgress * 0.45F;
        float innerDarkRadius = 2.45F + hoverProgress * 0.25F;
        float centerDotRadius = 1.25F + hoverProgress * 0.15F;

        Render2DUtils.drawCircle(graphics, knobX, centerY, outerRadius, accent);
        Render2DUtils.drawCircle(graphics, knobX, centerY, innerDarkRadius, KNOB_CUTOUT.multiplyAlpha(barAlpha));
        Render2DUtils.drawCircle(graphics, knobX, centerY, centerDotRadius, baseAccent.brighter(0.25F).multiplyAlpha(barAlpha));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        float tx = trackX(x, width);
        float tw = trackWidth(width);
        if (mouseX < tx - 6.0F || mouseX > tx + tw + 6.0F) {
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
        float tx = trackX(x, width);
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
