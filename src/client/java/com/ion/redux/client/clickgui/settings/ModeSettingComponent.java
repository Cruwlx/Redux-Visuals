package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.TextAlign;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ModeSettingComponent extends SettingComponent<ModeSetting> {
    private static final float HEADER_HEIGHT = 14.0F;

    private final SettingUiHelper.ScrollState labelScroll = new SettingUiHelper.ScrollState();
    private final SettingUiHelper.ChipGrid chipGrid = new SettingUiHelper.ChipGrid();

    public ModeSettingComponent(ModeSetting setting) {
        super(setting);
        chipGrid.updateLayout(103.0F, SettingUiHelper.PAD_X, setting.modes(), setting::is, 0.0F);
    }

    @Override
    public float height() {
        chipGrid.updateLayout(width > 0.0F ? width : 103.0F, SettingUiHelper.PAD_X, setting.modes(), setting::is, 0.0F);
        return HEADER_HEIGHT + chipGrid.bodyHeight();
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;
        float padX = SettingUiHelper.PAD_X;
        chipGrid.updateLayout(width, padX, setting.modes(), setting::is, dt);

        if (alpha <= 0.02F) {
            return;
        }

        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float labelY = y + HEADER_HEIGHT * 0.5F;
        Color labelColor = GuiTheme.textSecondary().multiplyAlpha(effectiveAlpha);
        labelScroll.draw(
                graphics, setting.name(),
                x + padX, y, Math.max(8.0F, width - padX * 2.0F), HEADER_HEIGHT,
                labelY, SettingUiHelper.TEXT_SIZE, labelColor, TextAlign.LEFT, dt
        );

        chipGrid.render(graphics, x, y + HEADER_HEIGHT, padX, mouseX, mouseY, effectiveAlpha, dt);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        return chipGrid.handleClick(x, y + HEADER_HEIGHT, SettingUiHelper.PAD_X, mouseX, mouseY, selected -> {
            String prev = setting.get();
            setting.set(selected);
            if (!setting.get().equals(prev)) {
                GuiSounds.modeSelect();
            }
        });
    }
}
