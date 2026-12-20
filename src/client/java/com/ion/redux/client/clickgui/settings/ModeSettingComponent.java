package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiIcons;
import com.ion.redux.client.clickgui.GuiSounds;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ModeSettingComponent extends SettingComponent<ModeSetting> {
    private static final float HEADER_HEIGHT = 14.5F;
    private static final float PAD_X = 8.0F;

    private final SettingUiHelper.ChipGrid chipGrid = new SettingUiHelper.ChipGrid();

    public ModeSettingComponent(ModeSetting setting) {
        super(setting);
        chipGrid.updateLayout(194.0F, PAD_X, setting.modes(), setting::is, 0.0F);
    }

    @Override
    public float height() {
        chipGrid.updateLayout(width > 0.0F ? width : 194.0F, PAD_X, setting.modes(), setting::is, 0.0F);
        return HEADER_HEIGHT + chipGrid.bodyHeight();
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;
        chipGrid.updateLayout(width, PAD_X, setting.modes(), setting::is, dt);

        if (alpha <= 0.02F) {
            return;
        }

        float effectiveAlpha = alpha * GuiTheme.SETTING_OPACITY;
        float labelY = y + HEADER_HEIGHT * 0.5F;
        Color iconColor = GuiTheme.accentColor().multiplyAlpha(effectiveAlpha);
        Color labelColor = GuiTheme.SETTING_TEXT_COLOR.multiplyAlpha(effectiveAlpha);
        SettingUiHelper.renderHeaderLabel(
                graphics, Fonts.ICONS2, GuiIcons.ICONS2_ARROW_CIRCLE,
                x + PAD_X, labelY, SettingUiHelper.SETTING_ICON_SIZE, iconColor,
                setting.name(), 7.1F, labelColor
        );

        chipGrid.render(graphics, x, y + HEADER_HEIGHT, PAD_X, mouseX, mouseY, effectiveAlpha);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) {
            return false;
        }
        return chipGrid.handleClick(x, y + HEADER_HEIGHT, PAD_X, mouseX, mouseY, selected -> {
            String prev = setting.get();
            setting.set(selected);
            if (!setting.get().equals(prev)) {
                GuiSounds.modeSelect();
            }
        });
    }
}
