package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.modules.settings.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public abstract class SettingComponent<T extends Setting<?>> {
    protected final T setting;
    protected float x;
    protected float y;
    protected float width;

    protected SettingComponent(T setting) {
        this.setting = setting;
    }

    public T setting() {
        return setting;
    }

    public abstract float height();

    public abstract void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                                float mouseX, float mouseY, float alpha, float dt);

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    public void mouseDragged(double mouseX, double mouseY) {
    }

    public void mouseReleased() {
    }

    public boolean isHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height();
    }
}
