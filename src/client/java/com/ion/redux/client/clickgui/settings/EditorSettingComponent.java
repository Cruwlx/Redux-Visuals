package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.ModuleComponent;
import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.platform.InputConstants;
import com.ion.redux.client.modules.settings.ActionSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class EditorSettingComponent extends SettingComponent<ActionSetting> {
    private float hoverProgress;

    EditorSettingComponent(ActionSetting setting) {
        super(setting);
    }

    @Override
    public float height() {
        return MenuTheme.SPACE_5;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float alpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;
        hoverProgress = GuiTheme.updateHover(hoverProgress, isHovered(mouseX, mouseY), dt);
        var fill = MenuTheme.SURFACE_CONTROL.lerp(MenuTheme.SURFACE_CONTROL_HOVER, hoverProgress);
        Render2DUtils.drawRoundedRect(graphics, x + MenuTheme.SPACE_1, y + 2, width - MenuTheme.SPACE_2,
                height() - 4, MenuTheme.RADIUS_SMALL, fill.multiplyAlpha(alpha));
        MenuTheme.drawCenteredText(graphics, setting.name(), x + width * 0.5F, y + height() * 0.5F,
                ModuleComponent.TITLE_SIZE, Color.WHITE.multiplyAlpha(alpha));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isHovered(mouseX, mouseY)) return false;
        setting.get().run();
        return true;
    }
}
