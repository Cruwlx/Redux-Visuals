package com.ion.redux.client.clickgui.settings;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.settings.Setting;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public abstract class SettingComponent<T extends Setting<?>> {
    protected final T setting;
    protected float x;
    protected float y;
    protected float width;
    private boolean visibilityTarget;
    private float visibilityProgress;
    private float visibilityStart;
    private float visibilityTime = GuiTheme.SETTING_TRANSITION_SECONDS;

    protected SettingComponent(T setting) {
        this.setting = setting;
        visibilityTarget = setting.isVisible();
        visibilityProgress = visibilityTarget ? 1.0F : 0.0F;
    }

    public T setting() {
        return setting;
    }

    public final void updateVisibility(float dt, boolean animate) {
        boolean visible = setting.isVisible();
        if (visible != visibilityTarget) {
            visibilityTarget = visible;
            visibilityStart = visibilityProgress;
            visibilityTime = 0.0F;
            if (!visible) mouseReleased();
        }

        float target = visible ? 1.0F : 0.0F;
        if (!animate) {
            visibilityProgress = target;
            visibilityTime = GuiTheme.SETTING_TRANSITION_SECONDS;
        } else if (visibilityTime < GuiTheme.SETTING_TRANSITION_SECONDS) {
            visibilityTime = Math.min(visibilityTime + dt, GuiTheme.SETTING_TRANSITION_SECONDS);
            float progress = GuiTheme.easeOut(visibilityTime / GuiTheme.SETTING_TRANSITION_SECONDS);
            visibilityProgress = visibilityStart + (target - visibilityStart) * progress;
        }
    }

    public final float layoutHeight() {
        return visibilityProgress > 0.0F ? height() * visibilityProgress : 0.0F;
    }

    public final boolean acceptsInput() {
        return visibilityProgress >= 1.0F && setting.isVisible();
    }

    public final void renderInLayout(GuiGraphicsExtractor graphics, float x, float y, float width,
                                     float mouseX, float mouseY, float alpha, float dt, float offsetY) {
        if (visibilityProgress <= 0.0F) return;
        if (visibilityProgress >= 1.0F && setting.isVisible()) {
            render(graphics, x, y + offsetY, width, mouseX, mouseY, alpha, dt);
            return;
        }

        int top = (int) Math.floor(y);
        int bottom = (int) Math.floor(y + layoutHeight());
        if (bottom <= top) return;
        graphics.enableScissor((int) Math.floor(x), top, (int) Math.ceil(x + width), bottom);
        try {
            float slide = MenuTheme.SPACE_2 * (1.0F - visibilityProgress);
            render(graphics, x, y + offsetY + slide, width, -1000, -1000, alpha * visibilityProgress, dt);
        } finally {
            graphics.disableScissor();
        }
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
