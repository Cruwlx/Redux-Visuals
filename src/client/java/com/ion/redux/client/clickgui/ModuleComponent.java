package com.ion.redux.client.clickgui;

import com.ion.redux.client.clickgui.settings.SettingComponent;
import com.ion.redux.client.clickgui.settings.SettingComponentFactory;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.Setting;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.text.VerticalAlign;
import com.ion.redux.client.render.text.font.Fonts;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ModuleComponent {
    public static final float HEADER_HEIGHT = 32.0F;
    private static final float PAD_X = 8.0F;
    private static final float RADIUS = 6.0F;
    private static final float SETTINGS_BOTTOM_PAD = 4.0F;

    private static final float SWITCH_WIDTH = 21.0F;
    private static final float SWITCH_HEIGHT = 9.0F;
    private static final float KNOB_WIDTH = 9.6F;
    private static final float KNOB_HEIGHT = 6.2F;
    private static final float DESC_ICON_SIZE = 6.8F;

    private final Module module;
    private final List<SettingComponent<?>> settingComponents = new ArrayList<>();
    private float toggleProgress;
    private float expandProgress;
    private float descScrollTimer;
    private float descScrollOffset;
    private boolean expanded;
    private float x;
    private float y;
    private float width;

    public ModuleComponent(Module module) {
        this.module = module;
        this.toggleProgress = module.isEnabled() ? 1.0F : 0.0F;
        for (Setting<?> setting : module.settings()) {
            SettingComponent<?> component = SettingComponentFactory.create(setting);
            if (component != null) {
                settingComponents.add(component);
            }
        }
    }

    public Module module() {
        return module;
    }

    public float height() {
        if (settingComponents.isEmpty() || expandProgress <= 0.001F) {
            return HEADER_HEIGHT;
        }
        return HEADER_HEIGHT + settingsTotalHeight() * expandProgress;
    }

    private float settingsTotalHeight() {
        float sum = SETTINGS_BOTTOM_PAD;
        for (int i = 0; i < settingComponents.size(); i++) {
            SettingComponent<?> component = settingComponents.get(i);
            if (!component.setting().isVisible()) {
                continue;
            }
            sum += component.height();
        }
        return sum;
    }

    public void render(GuiGraphicsExtractor graphics, float x, float y, float width,
                       float mouseX, float mouseY, float cardAlpha, float dt) {
        this.x = x;
        this.y = y;
        this.width = width;

        boolean headerHovered = isHeaderHovered(mouseX, mouseY);
        float speed = Math.min(1.0F, dt * 14.0F);
        toggleProgress += ((module.isEnabled() ? 1.0F : 0.0F) - toggleProgress) * speed;
        expandProgress += ((expanded ? 1.0F : 0.0F) - expandProgress) * speed;

        if (!headerHovered) {
            descScrollTimer = 0.0F;
        }

        if (cardAlpha <= 0.01F) {
            return;
        }

        float totalHeight = height();
        float masterAlpha = GuiTheme.MODULE_OPACITY * cardAlpha;
        Color cardOff = GuiTheme.MODULE_OFF_COLOR.multiplyAlpha(GuiTheme.MODULE_OFF_OPACITY * masterAlpha);
        Color cardOn = GuiTheme.MODULE_ON_COLOR.multiplyAlpha(GuiTheme.MODULE_ON_OPACITY * masterAlpha);
        Color bg = cardOff.lerp(cardOn, toggleProgress);

        Render2DUtils.drawRoundedRect(graphics, x, y, width, totalHeight, RADIUS, bg);

        if (expandProgress > 0.02F) {
            Render2DUtils.rect(x, y, width, HEADER_HEIGHT)
                    .radius(RADIUS, RADIUS, 0.0F, 0.0F)
                    .color(GuiTheme.MODULE_HEADER_COLOR.multiplyAlpha(expandProgress * masterAlpha * GuiTheme.MODULE_HEADER_OPACITY))
                    .render(graphics);
        }

        float topRowY = y + 10.5F;
        Color titleColor = GuiTheme.MODULE_TEXT_OFF_COLOR.lerp(GuiTheme.MODULE_TEXT_ON_COLOR, toggleProgress)
                .multiplyAlpha(masterAlpha);
        Render2DUtils.text(Fonts.MEDIUM, module.name(), x + PAD_X, topRowY, 8.0F)
                .verticalAlign(VerticalAlign.MIDDLE)
                .color(titleColor)
                .render(graphics);

        float switchX = x + width - PAD_X - SWITCH_WIDTH;
        float switchY = y + (HEADER_HEIGHT - SWITCH_HEIGHT) * 0.5F;
        float swAlpha = GuiTheme.SWITCH_OPACITY * masterAlpha;
        Color switchTrack = GuiTheme.SWITCH_OFF_COLOR.lerp(GuiTheme.switchOnColor(), toggleProgress).multiplyAlpha(swAlpha);
        Render2DUtils.drawRoundedRect(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT,
                SWITCH_HEIGHT * 0.5F, switchTrack);

        float knobMargin = (SWITCH_HEIGHT - KNOB_HEIGHT) * 0.5F;
        float knobTravel = SWITCH_WIDTH - knobMargin * 2.0F - KNOB_WIDTH;
        float knobX = switchX + knobMargin + knobTravel * toggleProgress;
        float knobY = switchY + knobMargin;
        float kbAlpha = GuiTheme.KNOB_OPACITY * masterAlpha;
        Color knobColor = GuiTheme.KNOB_OFF_COLOR.lerp(GuiTheme.KNOB_ON_COLOR, toggleProgress).multiplyAlpha(kbAlpha);
        Render2DUtils.drawRoundedRect(graphics, knobX, knobY, KNOB_WIDTH, KNOB_HEIGHT, KNOB_HEIGHT * 0.5F, knobColor);

        float descRowY = y + 22.5F;
        float dAlpha = GuiTheme.DESCRIPTION_OPACITY * masterAlpha;
        Color descColor = GuiTheme.DESCRIPTION_COLOR.multiplyAlpha(dAlpha);

        float descIconX = x + PAD_X + DESC_ICON_SIZE * 0.5F;
        GuiIcons.drawIcon(graphics, GuiIcons.PLAY, descIconX, descRowY, DESC_ICON_SIZE, descColor);

        float descTextX = x + PAD_X + DESC_ICON_SIZE + 4.0F;
        float descClipRight = switchX - 6.0F;
        float availableDescWidth = Math.max(10.0F, descClipRight - descTextX);
        float fullDescWidth = Fonts.MEDIUM.width(module.description(), 6.8F);
        float overflow = Math.max(0.0F, fullDescWidth - availableDescWidth);

        float targetScroll = 0.0F;
        if (headerHovered && overflow > 1.0F) {
            descScrollTimer += dt;
            float travelTime = Math.max(0.65F, overflow / 24.0F);
            float pauseStart = 0.35F;
            float pauseEnd = 0.55F;
            float cycle = pauseStart + travelTime + pauseEnd + travelTime;
            float t = descScrollTimer % cycle;
            if (t <= pauseStart) {
                targetScroll = 0.0F;
            } else if (t <= pauseStart + travelTime) {
                float p = (t - pauseStart) / travelTime;
                targetScroll = overflow * smoothStep(p);
            } else if (t <= pauseStart + travelTime + pauseEnd) {
                targetScroll = overflow;
            } else {
                float p = (t - pauseStart - travelTime - pauseEnd) / travelTime;
                targetScroll = overflow * (1.0F - smoothStep(p));
            }
        }
        descScrollOffset += (targetScroll - descScrollOffset) * Math.min(1.0F, dt * 12.0F);
        if (!headerHovered && descScrollOffset < 0.05F) {
            descScrollOffset = 0.0F;
        }

        int dx0 = (int) Math.floor(descTextX);
        int dy0 = (int) Math.floor(y + 15.0F);
        int dx1 = (int) Math.ceil(descClipRight);
        int dy1 = (int) Math.ceil(y + HEADER_HEIGHT);
        if (dx1 > dx0 && dy1 > dy0) {
            graphics.enableScissor(dx0, dy0, dx1, dy1);
            try {
                Render2DUtils.text(Fonts.MEDIUM, module.description(), descTextX - descScrollOffset, descRowY, 6.8F)
                        .verticalAlign(VerticalAlign.MIDDLE)
                        .color(descColor)
                        .render(graphics);
            } finally {
                graphics.disableScissor();
            }
        }

        if (!settingComponents.isEmpty() && expandProgress > 0.2F) {
            float settingsAlpha = Math.clamp((expandProgress - 0.2F) / 0.8F, 0.0F, 1.0F)
                    * Math.max(0.35F, masterAlpha);

            float sy = y + HEADER_HEIGHT + 2.0F;
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> component = settingComponents.get(i);
                if (!component.setting().isVisible()) {
                    continue;
                }
                if (sy + component.height() <= y + totalHeight + 1.0F) {
                    component.render(graphics, x, sy, width, mouseX, mouseY, settingsAlpha, dt);
                }
                sy += component.height();
            }
        }
    }

    private static float smoothStep(float t) {
        float x = Math.clamp(t, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isHeaderHovered(mouseX, mouseY)) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                module.toggle();
                return true;
            }
            if (button == InputConstants.MOUSE_BUTTON_RIGHT && !settingComponents.isEmpty()) {
                expanded = !expanded;
                return true;
            }
            return false;
        }
        if (expanded && isInsideBody(mouseX, mouseY)) {
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> component = settingComponents.get(i);
                if (component.setting().isVisible() && component.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void mouseDragged(double mouseX, double mouseY) {
        if (expanded) {
            for (int i = 0; i < settingComponents.size(); i++) {
                SettingComponent<?> component = settingComponents.get(i);
                if (component.setting().isVisible()) {
                    component.mouseDragged(mouseX, mouseY);
                }
            }
        }
    }

    public void mouseReleased() {
        for (int i = 0; i < settingComponents.size(); i++) {
            settingComponents.get(i).mouseReleased();
        }
    }

    public boolean isHovered(double mouseX, double mouseY) {
        return isHeaderHovered(mouseX, mouseY) || (expanded && isInsideBody(mouseX, mouseY));
    }

    private boolean isHeaderHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + HEADER_HEIGHT;
    }

    private boolean isInsideBody(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y + HEADER_HEIGHT && mouseY <= y + height();
    }
}
