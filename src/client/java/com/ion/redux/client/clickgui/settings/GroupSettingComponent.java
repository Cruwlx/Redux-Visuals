package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.render.text.TextAlign;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class GroupSettingComponent extends SettingComponent<GroupSetting> {
    private static final float HEIGHT = 15.0F;

    private final SettingUiHelper.ScrollState labelScroll = new SettingUiHelper.ScrollState();

    public GroupSettingComponent(GroupSetting setting) {
        super(setting);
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

        if (alpha <= 0.02F) {
            return;
        }

        float padX = SettingUiHelper.PAD_X;
        labelScroll.draw(
                graphics, setting.name(),
                x + padX, y, Math.max(8.0F, width - padX * 2.0F), HEIGHT,
                y + HEIGHT * 0.56F, SettingUiHelper.TEXT_SIZE,
                GuiTheme.textMuted().multiplyAlpha(alpha), TextAlign.LEFT, dt
        );
    }
}
