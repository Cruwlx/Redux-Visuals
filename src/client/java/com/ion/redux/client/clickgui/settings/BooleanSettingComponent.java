package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class BooleanSettingComponent extends SettingComponent<BooleanSetting> {
    private static final float HEIGHT = 18.0F;
    private static final float SWITCH_WIDTH = 16.0F;
    private static final float SWITCH_HEIGHT = 10.0F;
    private static final float KNOB_SIZE = 6.0F;
    private static final float KNOB_INSET = 2.0F;

    private final SettingUiHelper.ScrollState labelScroll = new SettingUiHelper.ScrollState();
    private float toggleProgress;
    private float hoverProgress;
    private float trackHover;

    public BooleanSettingComponent(BooleanSetting setting) {
        super(setting);
        this.toggleProgress = setting.isEnabled() ? 1.0F : 0.0F;
    }

    @Override
    public float height() {
        return HEIGHT;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;

        boolean enabled = setting.isEnabled();
        float speed = Math.min(1.0F, dt * 14.0F);
        toggleProgress += ((enabled ? 1.0F : 0.0F) - toggleProgress) * speed;

        boolean hovered = isHovered(mouseX, mouseY);
        hoverProgress = GuiTheme.updateHover(hoverProgress, hovered || enabled, dt);
        trackHover = GuiTheme.updateHover(trackHover, hovered, dt);

        if (alpha <= 0.02F) {
            return;
        }

        float padX = SettingUiHelper.PAD_X;
        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float labelY = y + HEIGHT * 0.5F;
        Color labelColor = GuiTheme.textSecondary().lerp(GuiTheme.textPrimary(), hoverProgress * 0.85F)
                .multiplyAlpha(effectiveAlpha);
        float maxLabelW = Math.max(8.0F, width - padX * 2.0F - SWITCH_WIDTH - 5.0F);
        labelScroll.draw(
                graphics, setting.name(),
                x + padX, y, maxLabelW, HEIGHT,
                labelY, SettingUiHelper.TEXT_SIZE, labelColor, TextAlign.LEFT, dt
        );

        float switchX = x + width - padX - SWITCH_WIDTH;
        float switchY = y + (HEIGHT - SWITCH_HEIGHT) * 0.5F;
        boolean light = GuiTheme.isLight();
        Color offTrack = GuiTheme.panel(255).lerp(GuiTheme.textSecondary(), 0.22F + 0.10F * trackHover);
        Color onTrack = GuiTheme.accentColor().withAlpha(255);
        Render2DUtils.drawRoundedRect(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT,
                SWITCH_HEIGHT * 0.5F, offTrack.lerp(onTrack, toggleProgress).multiplyAlpha(effectiveAlpha));

        float knobX = switchX + KNOB_INSET + (SWITCH_WIDTH - KNOB_SIZE - 2.0F * KNOB_INSET) * toggleProgress;
        Color knobOff = light ? GuiTheme.textSecondary() : GuiTheme.KNOB_OFF_COLOR;
        Color knobOn = light ? GuiTheme.accentInk() : Color.WHITE;
        Color knob = knobOff.lerp(knobOn, toggleProgress).multiplyAlpha(effectiveAlpha);
        Render2DUtils.drawRoundedRect(graphics, knobX, switchY + KNOB_INSET, KNOB_SIZE, KNOB_SIZE,
                KNOB_SIZE * 0.5F, knob);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        setting.toggle();
        GuiSounds.checkbox(setting.isEnabled());
        return true;
    }
}
