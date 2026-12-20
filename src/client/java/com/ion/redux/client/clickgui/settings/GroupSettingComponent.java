package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class GroupSettingComponent extends SettingComponent<GroupSetting> {
    private static final float HEIGHT = 15.0F;
    private static final float PAD_X = 8.0F;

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

        Render2DUtils.text(Fonts.MEDIUM, setting.name(), x + PAD_X, y + HEIGHT * 0.58F, 6.5F)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(GuiTheme.SIDEBAR_SECTION_COLOR.multiplyAlpha(alpha))
                .render(graphics);
    }
}
